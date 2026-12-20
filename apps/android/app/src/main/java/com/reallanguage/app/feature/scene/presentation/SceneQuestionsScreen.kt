package com.reallanguage.app.feature.scene.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.*
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.learning.presentation.TutorCue
import com.reallanguage.app.feature.learning.presentation.TutorPose

@Composable
fun SceneQuestionsScreen(state: SceneQuestionsUiState, onAction: (SceneQuestionsAction) -> Unit) {
    val back = { onAction(SceneQuestionsAction.BackRequested) }
    BackHandler(onBack = back)
    val question = state.currentQuestion ?: state.history.lastOrNull()?.question.takeIf { state.loading }
    val options = question?.options.orEmpty().map(String::trim)
        .filter { it.isNotBlank() && !customAnswerOption.matches(it) }.distinct()
    var custom by rememberSaveable(question?.questionId) {
        mutableStateOf(options.isEmpty() || (state.answerText.isNotBlank() && state.answerText !in options))
    }
    var customDraft by rememberSaveable(question?.questionId) {
        mutableStateOf(state.answerText.takeIf { it !in options }.orEmpty())
    }
    val customAnswer = remember(question?.questionId) { BringIntoViewRequester() }
    LaunchedEffect(custom, question?.questionId, state.loading, state.error) {
        if (custom && options.isNotEmpty() && !state.loading && state.error == null) {
            withFrameNanos { }
            customAnswer.bringIntoView()
        }
    }
    val selected = if (state.loading && state.currentQuestion == null)
        state.history.lastOrNull()?.answer?.answerZh.orEmpty() else state.answerText
    val error = state.error ?: SceneQuestionsError.REQUEST_FAILED.takeIf { !state.loading && question == null }
    val insufficient = error == SceneQuestionsError.INSUFFICIENT_INFORMATION
    val canGoPrevious = state.history.isNotEmpty() || !state.confirmedAnswers.lastOrNull()?.questionZh.isNullOrBlank()
    val questionNumber = (state.confirmedAnswers.size + if (state.loading && state.history.isNotEmpty()) 0 else 1)
        .coerceIn(1, 10)

    when {
        state.loading -> TutorCue(if (question == null) "让我想想先问什么。" else "我看看还缺哪些细节。", TutorPose.Rest, quiet = true)
        insufficient -> TutorCue("再补充一点，我们就能接着练了。", TutorPose.Encourage, quiet = true)
        error != null -> TutorCue("这次没能继续，点重试。", TutorPose.Encourage)
        options.isEmpty() -> TutorCue("写下你的回答就好。", TutorPose.Listen, quiet = true)
    }
    SceneEditorialFrame(stringResource(R.string.scene_questions_title), back, footer = {
        SheetAction("退出", { onAction(SceneQuestionsAction.ExitRequested) },
            Modifier.testTag("scene-questions-exit"), enabled = true, primary = false)
        if (!insufficient) {
            SheetAction("上一问", { onAction(SceneQuestionsAction.PreviousRequested) },
                Modifier.testTag("scene-questions-previous"),
                enabled = !state.loading && canGoPrevious, primary = false)
        }
        if (state.canGenerateWithAnswers) {
            SheetAction("按已有信息生成", { onAction(SceneQuestionsAction.GenerateWithAnswers) },
                Modifier.testTag("scene-questions-generate-now"), enabled = true, primary = false)
        }
        val label = when {
            state.loading -> "正在准备…"
            insufficient -> stringResource(R.string.scene_questions_return_edit)
            error != null -> stringResource(R.string.diary_retry)
            else -> "确认回答"
        }
        SheetAction(label, {
            onAction(when {
                insufficient && !canGoPrevious -> SceneQuestionsAction.BackRequested
                insufficient -> SceneQuestionsAction.PreviousRequested
                error != null -> SceneQuestionsAction.RetryRequested
                else -> SceneQuestionsAction.AnswerSubmitted
            })
        }, Modifier.testTag("scene-questions-submit"),
            enabled = !state.loading && (error != null || state.answerText.isNotBlank()), primary = true)
    }) {
        key(question?.questionId) {
            SceneScroll {
                SceneTopic("第${questionNumber}问 / 最多10问", state.start.displayTopic(),
                    labelModifier = Modifier.testTag("scene-questions-progress"))
                when {
                    error != null -> Text(stringResource(when (error) {
                        SceneQuestionsError.INVALID_RESPONSE -> R.string.scene_questions_invalid
                        SceneQuestionsError.INSUFFICIENT_INFORMATION -> R.string.scene_questions_insufficient
                        SceneQuestionsError.REQUEST_FAILED -> R.string.scene_questions_failed
                    }), Modifier.testTag("scene-questions-error"), color = RlColor.Error)
                    question != null -> {
                        Text(question.questionZh, Modifier.fillMaxWidth().testTag("scene-questions-prompt"),
                            color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 18.sp,
                            lineHeight = 25.sp, fontWeight = FontWeight.Bold)
                        SceneAnswerOptions(options, selected, custom, !state.loading,
                            onPreset = {
                                custom = false
                                onAction(SceneQuestionsAction.AnswerChanged(it))
                            },
                            onCustom = {
                                custom = true
                                onAction(SceneQuestionsAction.AnswerChanged(customDraft))
                            })
                        if (custom) {
                            RlKeyboardAwareOutlinedTextField(
                                value = customDraft,
                                readOnly = state.loading,
                                onValueChange = {
                                    customDraft = it
                                    onAction(SceneQuestionsAction.AnswerChanged(it))
                                },
                                label = { Text("我的回答") },
                                modifier = Modifier.fillMaxWidth().bringIntoViewRequester(customAnswer)
                                    .testTag("scene-questions-answer"),
                            )
                        }
                    }
                    state.loading -> Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                        Text("正在准备问题…", fontFamily = EditorialFont.Serif)
                    }
                }
            }
        }
        if (state.loading && question != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter),
                color = RlColor.Secondary)
        }
    }
}

private val customAnswerOption = Regex("^(?:其他|其它|自己填写|自行填写|自定义(?:回答)?|自行回答)(?:[（(](?:请)?(?:说明|填写|补充|自填)[）)])?[：:]?$")

@Composable
private fun SceneAnswerOptions(options: List<String>, selected: String, custom: Boolean, enabled: Boolean,
    onPreset: (String) -> Unit, onCustom: () -> Unit) {
    if (options.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup().testTag("scene-questions-options")) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val style = MaterialTheme.typography.bodyLarge.copy(fontFamily = EditorialFont.Serif, fontSize = 15.sp, lineHeight = 21.sp)
        val maximumHalfWidth = with(density) { ((maxWidth - 8.dp) / 2 - 56.dp).roundToPx() }
        val rows = buildList {
            var pending: String? = null
            for (option in options) {
                val fullWidth = maximumHalfWidth <= 0 ||
                    measurer.measure(option, style, maxLines = 1).size.width > maximumHalfWidth
                if (fullWidth) {
                    pending?.let { add(listOf(it)) }
                    pending = null
                    add(listOf(option))
                } else if (pending == null) {
                    pending = option
                } else {
                    add(listOf(pending, option))
                    pending = null
                }
            }
            pending?.let { add(listOf(it)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { option ->
                        AnswerPaper(option, !custom && selected == option, enabled, Modifier.weight(1f)
                            .testTag("scene-option-$option")) { onPreset(option) }
                    }
                }
            }
            AnswerPaper("自己填写", custom, enabled, Modifier.fillMaxWidth().testTag("scene-questions-custom-answer"), onCustom)
        }
    }
}

@Composable
private fun AnswerPaper(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(7.dp)
    Row(modifier.heightIn(min = 44.dp).clip(shape)
        .background(RlColor.Secondary.copy(alpha = if (selected) .13f else .035f))
        .border(1.dp, if (selected) RlColor.Secondary else RlColor.Border, shape)
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Icon(if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null,
            Modifier.size(20.dp), tint = if (selected) RlColor.Secondary else RlColor.BorderStrong)
        Text(text, Modifier.weight(1f), fontFamily = EditorialFont.Serif, fontSize = 15.sp, lineHeight = 21.sp, color = RlColor.Ink)
    }
}
