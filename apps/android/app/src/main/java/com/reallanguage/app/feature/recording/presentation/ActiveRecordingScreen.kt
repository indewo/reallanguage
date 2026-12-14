package com.reallanguage.app.feature.recording.presentation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.TextStyle
import com.reallanguage.app.core.designsystem.EditorialPageHeader
import com.reallanguage.app.core.designsystem.RlPaperBackground
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.home.presentation.HomeAction
import com.reallanguage.app.feature.home.presentation.HomeUiState

@Suppress("UNUSED_PARAMETER")
@Composable
fun ActiveRecordingScreen(
    state: ActiveRecordingUiState,
    onAction: (ActiveRecordingAction) -> Unit,
    homeState: HomeUiState = HomeUiState(),
    onHomeAction: (HomeAction) -> Unit = {},
    onBack: (() -> Unit)? = null,
    transcribing: Boolean = false,
) {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    RecordingCapturePage(state, onAction, onBack ?: { dispatcher?.onBackPressed(); Unit }, transcribing)
}

/** Both capture and transcription occupy the same layout, including the frozen timer and waveform. */
@Composable
fun RecordingCapturePage(
    state: ActiveRecordingUiState,
    onAction: (ActiveRecordingAction) -> Unit,
    onBack: () -> Unit,
    transcribing: Boolean = false,
    transcriptionFailure: String? = null,
    onRetryTranscription: () -> Unit = {},
    completed: Boolean = false,
    playing: Boolean = false,
    onListen: () -> Unit = {},
    onDiscard: () -> Unit = {},
) {
    val busy = transcribing || state.stopping
    val enabled = state.recording && !busy
    val retry = state.error != null && !busy
    val status = when {
        transcribing -> "正在转写"
        completed -> "录音完成"
        state.stopping -> "正在保存"
        retry -> "录音遇到问题"
        state.paused -> "已暂停"
        state.recording -> "正在录音"
        else -> "准备录音"
    }
    RlPaperBackground(showCornerCollage = false) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val margin = maxWidth * .031f
            val timerSize = (maxHeight.value * .125f).coerceIn(30f, 64f)
            val large = LocalDensity.current.fontScale > 1.45f
            val showArt = maxWidth >= 520.dp && !large
            Column(Modifier.fillMaxSize().padding(horizontal = margin)) {
                EditorialPageHeader(status, onBack, backEnabled = !busy)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Image(painterResource(R.drawable.rl_practice_paper), null,
                        Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                    Row(Modifier.fillMaxSize().padding(horizontal = margin, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (showArt) Box(Modifier.weight(.87f).fillMaxHeight(.80f), contentAlignment = Alignment.Center) {
                            Box(Modifier.aspectRatio(.93f).rotate(-4f)) {
                                Image(painterResource(R.drawable.rl_practice_paper), null, Modifier.matchParentSize(),
                                    contentScale = ContentScale.FillBounds)
                                Image(painterResource(R.drawable.rl_home_record_plain_20261123), null,
                                    Modifier.fillMaxSize().padding(6.dp))
                                Image(painterResource(R.drawable.rl_home_scene_paperclip), null,
                                    Modifier.align(Alignment.TopEnd).offset((-10).dp, (-2).dp).fillMaxHeight(.23f).aspectRatio(1f))
                            }
                        }
                        Column(Modifier.weight(1.13f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Box(Modifier.size(10.dp).background(if (enabled && !state.paused) RlColor.ActionVivid
                                    else Color(0xff5b6749), CircleShape))
                                Spacer(Modifier.width(9.dp))
                                BasicText(formatRecordingTime(state.elapsedSeconds), Modifier.testTag("active-recording-timer"),
                                    maxLines = 1, autoSize = TextAutoSize.StepBased(14.sp, timerSize.sp),
                                    style = TextStyle(color = RlColor.Ink, fontWeight = FontWeight.SemiBold, fontFamily = EditorialFont.Serif))
                            }
                            if (!large) RecordingSignalStrip(state.levels, Modifier.fillMaxWidth(.66f).height((timerSize * 1.3f).dp))
                            if (transcriptionFailure != null) Text(transcriptionFailure, color = MaterialTheme.colorScheme.error)
                            Row(Modifier.fillMaxWidth(if (large) 1f else .88f), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                                OutlinedButton(
                                    onClick = { if (completed) onListen() else onAction(ActiveRecordingAction.TogglePauseRequested) },
                                    enabled = enabled || completed && !busy, modifier = Modifier.weight(.87f).heightIn(min = 48.dp)
                                        .testTag(if (completed) "recording-listen" else "active-recording-pause"),
                                    border = BorderStroke(1.dp, RlColor.Border), shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(4.dp)) {
                                    Text(when {
                                        completed -> if (playing) "停止试听" else "试听"
                                        state.paused -> "继续录音"
                                        else -> "暂停"
                                    }, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 16.sp)
                                }
                                Button(onClick = {
                                    when {
                                        completed -> onRetryTranscription()
                                        retry -> onAction(ActiveRecordingAction.RetryRequested)
                                        else -> onAction(ActiveRecordingAction.StopRequested)
                                    }
                                }, enabled = enabled || retry || completed && !busy,
                                    modifier = Modifier.weight(1.13f).heightIn(min = 48.dp)
                                        .testTag(if (retry) "active-recording-retry" else "active-recording-stop"),
                                    shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(4.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xffad5239), contentColor = Color.White)) {
                                    if (busy) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(when {
                                        busy -> status
                                        completed -> "转写并学习"
                                        retry -> "重试"
                                        else -> "结束录音"
                                    }, Modifier.testTag("active-recording-stop-label"), fontFamily = EditorialFont.Serif, fontSize = 16.sp)
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = if (completed) onBack else onDiscard,
                    enabled = !busy && (completed || state.recording), modifier = Modifier.align(Alignment.End)) {
                    Text(if (completed) "只保存录音" else "放弃录音", color = RlColor.Ink, fontFamily = EditorialFont.Serif)
                }
            }
        }
    }
}

@Composable
private fun RecordingSignalStrip(levels: List<Float>, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth(.92f).fillMaxHeight(.74f)) {
            val capacity = 64
            val step = size.width / capacity
            val mid = size.height / 2
            val start = capacity - levels.size
            for (index in 0 until capacity) {
                val level = levels.getOrNull(index - start) ?: 0f
                val half = (level * mid * .90f).coerceAtLeast(.44.dp.toPx())
                val x = (index + .5f) * step
                drawLine(Color(0xFF5B6749), Offset(x, mid-half), Offset(x, mid+half),
                    strokeWidth = (step * .44f).coerceAtMost(2.2.dp.toPx()), cap = StrokeCap.Round)
            }
        }
    }
}

internal fun formatRecordingTime(totalSeconds: Int): String =
    com.reallanguage.app.core.designsystem.formatAudioCaptureTime(totalSeconds)
