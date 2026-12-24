package com.reallanguage.app.feature.learning.presentation

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlPaperBackground

internal class TutorSession(private val fallback: ExerciseHint, context: Context) {
    private val prefs = context.getSharedPreferences("guide_appearance", Context.MODE_PRIVATE)
    var bun by mutableStateOf(prefs.getBoolean("xiaohe_b", true))
        private set
    var detail by mutableStateOf<ExerciseHint?>(null)
    val hint get() = detail ?: fallback
    fun changeLook() {
        bun = !bun
        prefs.edit().putBoolean("xiaohe_b", bun).apply()
    }
}

// Leave enough room to point, with a readable two-thirds of the paper for practice.
internal const val TutorFraction = .335f
internal val LocalTutor = compositionLocalOf<TutorSession?> { null }
private val LocalCovered = compositionLocalOf { false }

@Composable
internal fun TutorCue(text: String, pose: TutorPose = TutorPose.Point, quiet: Boolean = false) {
    val session = LocalTutor.current ?: return
    DisposableEffect(session, text, pose, quiet) {
        val cue = ExerciseHint(text, pose, quiet)
        session.detail = cue
        onDispose { if (session.detail === cue) session.detail = null }
    }
}

/** Exercise sheets share a header and footer. Other routes have the coach beside the entire page. */
@Composable
internal fun TutorHost(
    destination: Any,
    fallback: ExerciseHint?,
    covered: Boolean = false,
    integrated: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val session = remember(destination, fallback) { fallback?.let { TutorSession(it, context) } }
    CompositionLocalProvider(LocalTutor provides session, LocalCovered provides covered) {
        if (session == null || integrated) {
            Box(Modifier.fillMaxSize(), content = content)
        } else {
            RlPaperBackground(showCornerCollage = false) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    TutorPane(Modifier.fillMaxHeight().fillMaxWidth(.275f).familiarDivider()
                        .padding(horizontal = 10.dp, vertical = 12.dp))
                    Box(Modifier.fillMaxHeight().weight(1f), content = content)
                }
            }
        }
    }
}

/** The character, current prompt and controls share a column. No content is covered. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TutorPane(
    modifier: Modifier,
    label: String? = null,
    count: String? = null,
    labelModifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
) {
    val session = LocalTutor.current ?: return
    val cue = session.hint
    val active = !LocalCovered.current && !WindowInsets.isImeVisible
    val voice = if (active && !cue.quiet) key(session, cue) { rememberTutorVoice() } else null
    val busy = voice?.let { it.playing || it.loading } == true
    var replay by remember(session, cue) { mutableIntStateOf(0) }
    BoxWithConstraints(modifier.testTag("tutor-pane"), contentAlignment = Alignment.Center) {
        val h = maxHeight
        val w = maxWidth
        val scale = LocalDensity.current.fontScale
        val compact = h < 174.dp || w < 160.dp
        val gap = if (compact) 4.dp else 7.dp
        val font = if (compact) 12.sp else if (w < 200.dp) 13.sp else 14.sp
        val info = listOfNotNull(label, count).joinToString(" · ")
        val caption = if (voice?.unavailable == true) cue.text + "（手机无法朗读中文）" else cue.text
        val strip = if (info.isEmpty()) 0.dp else 20.dp * scale
        val captionSpace = with(LocalDensity.current) { (font * 2.86f).toDp() }
        val height = minOf(w / 1.31f, (h - gap - captionSpace - 1.dp).coerceAtLeast(86.dp), 235.dp)
        val dock = height - strip >= 110.dp && w >= 166.dp
        val button = if (dock && height - strip >= 134.dp) 42.dp else 35.dp
        val controls: @Composable () -> Unit = {
            if (voice != null) TutorAction("tutor-voice", if (busy) "停止" else "听提示",
                if (busy) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp, button) {
                if (busy) voice.stop() else voice.play(cue.text)
            } else if (dock) Spacer(Modifier.size(button))
            if (active) {
                TutorAction("tutor-replay", "重播动作", Icons.Outlined.Replay, button) { replay++ }
                TutorAction("tutor-look", "切换造型", Icons.Outlined.Face, button) { session.changeLook() }
            }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
            Box(Modifier.width(minOf(w, height * 1.54f)).height(height)
                .testTag("tutor-portrait").semantics { contentDescription = "小禾" }
                .clip(RoundedCornerShape(10.dp)).background(RlColor.SecondaryContainer)) {
                TutorMotion(cue.pose, session.bun, Modifier.matchParentSize().then(imageModifier), replay, voice)
                if (dock) Column(Modifier.align(Alignment.CenterStart).padding(start = 2.dp, bottom = strip)) {
                    controls()
                }
                if (info.isNotEmpty()) {
                    FlowRow(labelModifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Color(0xE63A594C)).padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
                        listOfNotNull(label, count).forEach { value ->
                            Text(value, fontFamily = EditorialFont.Serif, fontSize = if (info.length > 9) 11.sp else 12.sp,
                                lineHeight = 15.sp, textAlign = TextAlign.Center, color = Color.White)
                        }
                    }
                }
            }
            if (!dock) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                controls()
            }
            Box(Modifier.fillMaxWidth().heightIn(min = captionSpace), contentAlignment = Alignment.Center) {
                Text(caption, Modifier.fillMaxWidth().testTag("tutor-message"),
                    fontFamily = EditorialFont.Serif, fontSize = font, lineHeight = font * 1.43f,
                    color = RlColor.Ink, textAlign = TextAlign.Center, style = TextStyle(lineBreak = LineBreak.Heading))
            }
        }
    }
}

@Composable
private fun TutorAction(tag: String, label: String, symbol: androidx.compose.ui.graphics.vector.ImageVector,
    size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center) {
        Icon(symbol, label, Modifier.size(29.dp).background(Color(0xEBFCFAF6), CircleShape).padding(6.dp),
            tint = if (tag == "tutor-voice") RlColor.ActionVividPressed else RlColor.Ink)
    }
}
