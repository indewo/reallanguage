package com.reallanguage.app.feature.settings.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.feature.settings.domain.BasicVocabulary

internal val LocalSettingsEditorialPaper = staticCompositionLocalOf { false }
private val StylePen = firstStepsIcon("Pen", "M15 5 5 15l-1 5 5-1L20 8q2-2 0-4t-4 0Zm-1 1 4 4")

@Composable
fun InitialSettingsScreen(
    state: InitialSettingsUiState,
    onAction: (InitialSettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val voice = state.step == InitialSettingsStep.VOICE_SETTINGS
    val preferences = state.step == InitialSettingsStep.USAGE_PREFERENCES
    val focus = LocalFocusManager.current
    FirstStepsPaper(
        title = stringResource(when (state.step) {
            InitialSettingsStep.EXPRESSION_BASICS -> R.string.settings_expression_basics
            InitialSettingsStep.VOICE_SETTINGS -> R.string.settings_voice
            InitialSettingsStep.USAGE_PREFERENCES -> R.string.settings_usage_preferences
        }),
        art = if (voice) R.drawable.rl_voice_reel_unit else R.drawable.rl_v73_auth_collage,
        modifier = modifier,
        caption = AnnotatedString(if (voice) "选择喜欢的声音，\n让英语更自然地进入生活。"
            else "告诉我们，\n你希望英语听起来是什么样子。"),
        artModifier = Modifier.testTag(when {
            voice -> "settings-voice-editorial-intro"
            preferences -> "settings-preferences-editorial-intro"
            else -> "settings-editorial-intro"
        }),
        fieldsModifier = Modifier.testTag(if (voice) "settings-voice-paper-sheet" else "settings-expression-paper-sheet"),
        step = if (voice) 2 else 1,
        footer = { u ->
            if (voice || preferences) {
                FirstStepsAction(stringResource(R.string.settings_back), u, {
                    focus.clearFocus()
                    onAction(InitialSettingsAction.BackRequested)
                }, enabled = !state.submitting, back = true)
            }
            Spacer(Modifier.weight(1f))
            if (state.error != null) {
                Text(stringResource(R.string.settings_save_failed), color = FirstStepsInk.Rust,
                    fontSize = 14.sp, lineHeight = 19.sp)
            }
            FirstStepsAction(stringResource(if (voice) R.string.settings_complete else R.string.settings_continue),
                u, {
                    focus.clearFocus()
                    onAction(if (voice) InitialSettingsAction.CompleteRequested else InitialSettingsAction.ContinueRequested)
                }, Modifier.testTag("settings-continue-action"), enabled = state.continueEnabled && !state.submitting, arrow = true)
        },
    ) { u ->
        val draft = state.draft
        val edit = !state.submitting
        if (voice) {
            ChoiceLine(u, stringResource(R.string.settings_voice_enabled), draft.voiceEnabled, edit,
                "settings-voice-toggle") { onAction(InitialSettingsAction.VoiceChanged(it)) }
            SettingsRule()
            ChoiceLine(u, stringResource(R.string.settings_auto_play), draft.autoPlayEnabled,
                edit && draft.voiceEnabled == true, "settings-autoplay-toggle") {
                onAction(InitialSettingsAction.AutoPlayChanged(it))
            }
            SettingsRule()
            SettingLine(u, stringResource(R.string.settings_speech_speed)) {
                LevelChoices(u, "settings-speech-speed", "更慢", "更快", draft.speechSpeedLevel, edit) {
                    onAction(InitialSettingsAction.SpeechSpeedChanged(it))
                }
            }
        } else {
            if (preferences) {
                // Retained for the separate legacy preview. The production draft has two steps.
                draft.basicVocabulary?.let {
                    SettingLine(u, "当前学习单词池") {
                        Text(it.label(), Modifier.testTag("settings-selected-vocabulary-pool"), fontSize = 16.sp)
                    }
                }
            } else {
                SettingLine(u, stringResource(R.string.settings_formality)) {
                    LevelChoices(u, "settings-formality-scale", "更正式", "更随意", draft.formalityLevel, edit) {
                        onAction(InitialSettingsAction.FormalityChanged(it))
                    }
                }
                SettingsRule()
                ChoiceLine(u, stringResource(R.string.settings_slang), draft.slangEnabled, edit,
                    "settings-slang-enabled", "不使用", "适量使用", "settings-slang-disabled",
                    Modifier.testTag("settings-slang-sheet")) { onAction(InitialSettingsAction.SlangChanged(it)) }
            }
            SettingsRule()
            SettingLine(u, "表达风格", hint = "AI 角色参考") {
                StyleReference(u, draft.styleReference, edit) {
                    onAction(InitialSettingsAction.StyleReferenceChanged(it))
                }
            }
        }
    }
}

@Composable
private fun SettingsRule() {
    HorizontalDivider(thickness = .8.dp, color = FirstStepsInk.Rule)
}

@Composable
private fun SettingLine(
    u: Dp, label: String, hint: String? = null, enabled: Boolean = true, content: @Composable () -> Unit,
) {
    val size = (u.value * 2).coerceAtLeast(15f).sp
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = u * 7.8f)
        .padding(horizontal = u * .3f, vertical = u * if (u < 7.5.dp) .32f else .6f),
        contentAlignment = Alignment.CenterStart) {
        val stack = maxWidth < 345.dp || LocalDensity.current.fontScale > 1.45f
        val heading: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier) {
                Text(label, color = if (enabled) FirstStepsInk.Navy else Color(0xFF827F75),
                    fontSize = size, lineHeight = size * 1.45f, fontWeight = FontWeight.SemiBold)
                if (hint != null) Text(hint, color = FirstStepsInk.Soft, fontSize = size * .85f, lineHeight = size * 1.23f)
            }
        }
        if (stack) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                heading(Modifier)
                content()
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                heading(Modifier.fillMaxWidth(.3f))
                Box(Modifier.weight(1f)) { content() }
            }
        }
    }
}

@Composable
private fun LevelChoices(
    u: Dp, tag: String, left: String, right: String, selected: Int?, enabled: Boolean, choose: (Int) -> Unit,
) {
    val number = (u.value * 2).coerceAtLeast(15f).sp
    val endpoint = (u.value * 1.46f).coerceAtLeast(12f).sp
    Column(Modifier.fillMaxWidth().testTag(tag)) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val diameter = minOf(maxWidth * .17f, with(LocalDensity.current) { number.toDp() } * 1.86f)
            Spacer(Modifier.fillMaxWidth(.8f).height(1.dp).background(Color(0xFFBBAE94)))
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                for (level in 1..5) {
                    val active = level == selected
                    Box(Modifier.weight(1f).height(maxOf(48.dp, u * 5.45f, diameter * 1.3f))
                        .testTag("$tag-$level")
                        .selectable(active, enabled = enabled, role = Role.RadioButton) { choose(level) },
                        contentAlignment = Alignment.Center) {
                        if (active) Spacer(Modifier.size(diameter * 1.18f).background(Color(0xFFFFFBF2), CircleShape)
                            .border(.8.dp, Color(0xAB506B7E), CircleShape))
                        Box(Modifier.size(diameter)
                            .background(if (active) FirstStepsInk.Blue else Color(0xFFFFFAF1), CircleShape)
                            .border(1.dp, if (active) Color(0xFF344F67) else Color(0xFFAC9F89), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text("$level", fontSize = number, lineHeight = number * 1.3f,
                                color = if (active) Color.White else FirstStepsInk.Navy,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(left, Modifier.weight(1f), color = FirstStepsInk.Soft, textAlign = TextAlign.Center,
                fontSize = endpoint, lineHeight = endpoint * 1.4f)
            Spacer(Modifier.weight(3f))
            Text(right, Modifier.weight(1f), color = FirstStepsInk.Soft, textAlign = TextAlign.Center,
                fontSize = endpoint, lineHeight = endpoint * 1.4f)
        }
    }
}

@Composable
private fun ChoiceLine(
    u: Dp, label: String, selected: Boolean?, enabled: Boolean, onTag: String,
    offLabel: String = stringResource(R.string.settings_disabled),
    onLabel: String = stringResource(R.string.settings_enabled),
    offTag: String = "$onTag-off", modifier: Modifier = Modifier, choose: (Boolean) -> Unit,
) {
    val em = (u * 1.84f).coerceAtLeast(14.dp)
    val shape = RoundedCornerShape(em * .42f)
    SettingLine(u, label, enabled = enabled) {
        Row(modifier.fillMaxWidth().selectableGroup().alpha(if (enabled) 1f else .62f),
            horizontalArrangement = Arrangement.spacedBy(u * 1.2f)) {
            for (value in listOf(false, true)) {
                val active = value == selected && enabled
                val color = if (active) FirstStepsInk.Olive else Color(0xFF918670)
                val fill = when {
                    !enabled -> Color(0xFFF6F1E8)
                    active -> Color(0x83E7EDE2)
                    else -> Color(0xC4FFFCF5)
                }
                Box(Modifier.weight(1f).heightIn(min = maxOf(48.dp, u * 5.45f)).clip(shape)
                    .testTag(if (value) onTag else offTag)
                    .selectable(active, enabled = enabled, role = Role.RadioButton) { choose(value) },
                    contentAlignment = Alignment.Center) {
                    Row(Modifier.fillMaxWidth().heightIn(min = em * 2.47f).background(fill, shape)
                        .border(1.dp, if (active) Color(0xFF75876B) else Color(0xFFC3B59F), shape)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(em * .54f, Alignment.CenterHorizontally)) {
                        Box(Modifier.size(em).background(Color(0xFFFFFDF6), CircleShape)
                            .border(1.dp, color, CircleShape), contentAlignment = Alignment.Center) {
                            if (active) Spacer(Modifier.size(em * .55f).background(color, CircleShape))
                        }
                        Text(if (value) onLabel else offLabel, color = when {
                            !enabled -> Color(0xFF827F75)
                            active -> Color(0xFF394E34)
                            else -> FirstStepsInk.Navy
                        }, fontSize = em.value.sp, lineHeight = em.value.sp * 1.4f,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleReference(u: Dp, value: String, enabled: Boolean, update: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val size = (u.value * 1.85f).coerceAtLeast(16f).sp
    val description = stringResource(R.string.settings_style_reference)
    Column(Modifier.fillMaxWidth()) {
        BasicTextField(value, update, Modifier.fillMaxWidth().testTag("settings-style-reference-input")
            .semantics { contentDescription = description }, singleLine = true, enabled = enabled,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            textStyle = TextStyle(fontFamily = EditorialFont.Serif, fontSize = size, color = FirstStepsInk.Navy),
            cursorBrush = SolidColor(FirstStepsInk.Blue),
            decorationBox = { input ->
                Row(Modifier.heightIn(min = maxOf(42.dp, u * 4.8f)).padding(horizontal = u * .4f),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * .6f)) {
                    Icon(StylePen, null, Modifier.size(u * 1.86f), tint = FirstStepsInk.Blue)
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text("选填", color = Color(0xFF726D5E), fontSize = size)
                        input()
                    }
                }
            })
        HorizontalDivider(thickness = 1.dp, color = Color(0xFF8E8069))
    }
}

@Composable
internal fun BasicVocabulary.label(): String = stringResource(
    when (this) {
        BasicVocabulary.PRIMARY_SCHOOL -> R.string.settings_retired_vocabulary_pool
        BasicVocabulary.JUNIOR_HIGH -> R.string.settings_junior_high
        BasicVocabulary.SENIOR_HIGH -> R.string.settings_senior_high
        BasicVocabulary.CET_4 -> R.string.settings_cet_4
        BasicVocabulary.CET_6 -> R.string.settings_cet_6
        BasicVocabulary.POSTGRADUATE -> R.string.settings_postgraduate
        BasicVocabulary.TOEFL -> R.string.settings_toefl
        BasicVocabulary.IELTS -> R.string.settings_ielts
        BasicVocabulary.GRE -> R.string.settings_gre
        BasicVocabulary.TEM_8 -> R.string.settings_retired_vocabulary_pool
    },
)
