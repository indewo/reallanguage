package com.reallanguage.app.feature.knowledge.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlShape
import com.reallanguage.app.core.designsystem.RlSheetDialog
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind

@Composable
internal fun PersonalVocabularyAddDialog(state: VocabularyBookUiState, onAction: (VocabularyBookAction) -> Unit) {
    var english by rememberSaveable { mutableStateOf("") }
    var meaning by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(VocabularyKind.WORD) }
    val cancel = { onAction(VocabularyBookAction.CancelAddRequested) }
    RlSheetDialog(onDismissRequest = cancel, maxWidth = 400.dp, dismissible = !state.saving) {
        Surface(shape = RlShape.Small, color = RlColor.PaperWarm) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("添加词条", style = MaterialTheme.typography.titleLarge, fontFamily = EditorialFont.Serif, color = RlColor.Ink)
                OutlinedTextField(english, { english = it.take(150) },
                    modifier = Modifier.fillMaxWidth().testTag("add-word-english"), enabled = !state.saving,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    label = { Text("英文") }, singleLine = true)
                OutlinedTextField(meaning, { meaning = it.take(200) },
                    modifier = Modifier.fillMaxWidth().testTag("add-word-meaning"), enabled = !state.saving,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    label = { Text("中文释义") }, maxLines = 3)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VocabularyKind.entries.forEach { option ->
                        FilterChip(kind == option, { kind = option },
                            { Text(if (option == VocabularyKind.WORD) "单词" else "固定搭配") },
                            enabled = !state.saving)
                    }
                }
                if (state.mutationFailed) Text("保存失败，请检查词条和释义", color = RlColor.Error)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(cancel, enabled = !state.saving) { Text("取消") }
                    TextButton(
                        { onAction(VocabularyBookAction.SaveRequested(english, meaning, kind)) },
                        enabled = !state.saving && english.isNotBlank() && meaning.isNotBlank(),
                    ) { Text("加入词汇本") }
                }
            }
        }
    }
}
