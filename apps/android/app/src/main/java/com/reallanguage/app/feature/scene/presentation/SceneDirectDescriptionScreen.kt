package com.reallanguage.app.feature.scene.presentation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.*
import com.reallanguage.app.feature.formation.presentation.EditorialSheet
import com.reallanguage.app.feature.learning.presentation.LearningRibbon
import com.reallanguage.app.feature.learning.presentation.SheetAction

@Composable
fun SceneDirectDescriptionScreen(
    state: SceneDirectDescriptionUiState,
    onAction: (SceneDirectDescriptionAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    SceneEditorialFrame("描述场景", { onAction(SceneDirectDescriptionAction.BackRequested) }, modifier,
        footer = {
            SheetAction("继续", { onAction(SceneDirectDescriptionAction.ContinueRequested) },
                Modifier.testTag("scene-description-continue"), enabled = state.continueEnabled, primary = true)
        }) {
        Column(Modifier.fillMaxSize().testTag("scene-description-notebook"),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            LearningRibbon("我想练习")
            SceneDescriptionInput(state, onAction, Modifier.fillMaxWidth().weight(1f)
                .border(1.dp, RlColor.BorderStrong, RlShape.Input))
        }
    }
    if (state.showDiscardConfirmation) SceneDescriptionDiscardDialog(onAction)
}

@Composable
private fun SceneDescriptionDiscardDialog(onAction: (SceneDirectDescriptionAction) -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { onAction(SceneDirectDescriptionAction.ContinueEditingRequested) },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        RlImmersiveDialogWindow(dimAmount = .57f)
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.Center) {
            val stackedActions = maxWidth < 420.dp || LocalDensity.current.fontScale > 1.35f
            EditorialSheet(Modifier.widthIn(max = 500.dp).fillMaxWidth(), contentPadding = 24.dp,
                contentModifier = Modifier.verticalScroll(rememberScrollState()), contentSpacing = 14.dp) {
                Text("放弃当前场景描述？", color = RlColor.ActionVivid,
                    fontFamily = EditorialFont.Serif,
                    fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp)
                Text("已输入的内容尚未进入下一步。放弃后不会保留当前描述。", color = RlColor.Ink,
                    fontFamily = EditorialFont.Serif,
                    fontSize = 16.sp, lineHeight = 25.sp)
                val cancel: @Composable (Modifier) -> Unit = { buttonModifier ->
                    RlSecondaryButton("继续编辑", onClick = {
                        onAction(SceneDirectDescriptionAction.ContinueEditingRequested)
                    }, modifier = buttonModifier.heightIn(min = 48.dp).testTag("scene-description-discard-cancel"))
                }
                val confirm: @Composable (Modifier) -> Unit = { buttonModifier ->
                    RlPrimaryButton("放弃返回", true, {
                        onAction(SceneDirectDescriptionAction.DiscardConfirmed)
                    }, modifier = buttonModifier.heightIn(min = 48.dp).testTag("scene-description-discard-confirm"), containerColor = RlColor.ActionVivid)
                }
                if (stackedActions) {
                    cancel(Modifier.fillMaxWidth())
                    confirm(Modifier.fillMaxWidth())
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    cancel(Modifier.weight(1f))
                    confirm(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SceneDescriptionInput(
    state: SceneDirectDescriptionUiState,
    onAction: (SceneDirectDescriptionAction) -> Unit,
    modifier: Modifier,
) {
    val style = TextStyle(
        color = RlColor.TextPrimary, fontFamily = EditorialFont.Serif,
        fontSize = 16.sp, lineHeight = 26.sp,
    )
    var value by remember {
        mutableStateOf(TextFieldValue(
            state.text,
            TextRange(state.selectionStart.coerceIn(0, state.text.length), state.selectionEnd.coerceIn(0, state.text.length)),
        ))
    }
    LaunchedEffect(state.text, state.selectionStart, state.selectionEnd) {
        value = reconcileImeTextFieldValue(value, state.text, state.selectionStart, state.selectionEnd)
    }
    val update: (TextFieldValue) -> Unit = { incoming ->
        value = incoming
        if (incoming.text != state.text || incoming.selection.start != state.selectionStart ||
            incoming.selection.end != state.selectionEnd) {
            onAction(SceneDirectDescriptionAction.TextChanged(
                incoming.text,
                incoming.selection.start,
                incoming.selection.end,
            ))
        }
    }
    BasicTextField(
        value = value,
        onValueChange = update,
        modifier = modifier.rlKeyboardEditingSource(value, update = update)
            .testTag("scene-description-input"),
        textStyle = style,
        cursorBrush = SolidColor(RlColor.ActionVivid),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
                if (state.text.isEmpty()) Text(
                    "例如，第一次和国外同事吃午饭，想聊聊周末的计划。",
                    color = RlColor.TextMuted.copy(alpha = .72f), style = style,
                )
                inner()
            }
        },
    )
}
