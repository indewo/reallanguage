package com.reallanguage.app.feature.knowledge.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind

@Composable
internal fun PersonalVocabularyAddDialog(state: VocabularyBookUiState, onAction: (VocabularyBookAction) -> Unit) {
    var english by rememberSaveable { mutableStateOf("") }
    var meaning by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(VocabularyKind.WORD) }
    AlertDialog(
        onDismissRequest = { onAction(VocabularyBookAction.CancelAddRequested) },
        title = { Text("添加词条") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(english, { english = it.take(150) }, label = { Text("英文") }, singleLine = true)
                OutlinedTextField(meaning, { meaning = it.take(200) }, label = { Text("中文释义") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VocabularyKind.entries.forEach { option ->
                        FilterChip(kind == option, { kind = option },
                            { Text(if (option == VocabularyKind.WORD) "单词" else "固定搭配") })
                    }
                }
                if (state.mutationFailed) Text("保存失败，请检查词条和释义")
            }
        },
        confirmButton = {
            TextButton(
                { onAction(VocabularyBookAction.SaveRequested(english, meaning, kind)) },
                enabled = !state.saving && english.isNotBlank() && meaning.isNotBlank(),
            ) { Text("加入词汇本") }
        },
        dismissButton = {
            TextButton({ onAction(VocabularyBookAction.CancelAddRequested) }, enabled = !state.saving) { Text("取消") }
        },
    )
}
