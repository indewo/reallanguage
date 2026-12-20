package com.reallanguage.app.core.app

import com.reallanguage.app.core.designsystem.RlDialog
import com.reallanguage.app.core.designsystem.RlAlertDialog
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import com.reallanguage.app.feature.formation.presentation.PreparationWaitScreen
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException

@Composable
internal fun CapturePreparationEntry(key: Any, showSheet: Boolean, generate: suspend () -> HomeDiaryRoute.Bilingual,
    onReady: (HomeDiaryRoute.Bilingual) -> Unit, onBlocked: (String) -> Unit, onReturn: () -> Unit) {
    var attempt by remember(key) { mutableIntStateOf(0) }
    var failure by remember(key) { mutableStateOf<String?>(null) }
    val currentReady by rememberUpdatedState(onReady)
    val currentBlocked by rememberUpdatedState(onBlocked)
    val currentGenerate by rememberUpdatedState(generate)
    LaunchedEffect(key, attempt) {
        try { currentReady(currentGenerate()) }
        catch (cancel: CancellationException) { throw cancel }
        catch (blocked: CaptureContentBlocked) { currentBlocked(blocked.caseId) }
        catch (e: Exception) { failure = e.localizedMessage ?: "中英对照生成失败，请重试。" }
    }
    if (showSheet) {
        BackHandler { if (failure != null) onReturn() }
        PreparationWaitScreen(
            title = if (failure != null) "中英对照整理失败" else "正在整理中英对照",
            cue = "我把中文和英文放在一起，方便你挑句子。",
            error = failure,
            backLabel = "返回修改场景",
            onBack = onReturn,
            onRetry = { failure = null; attempt++ },
        )
    } else if (failure != null) RlAlertDialog(onDismissRequest = onReturn, text = { Text(failure.orEmpty()) },
        dismissButton = { TextButton(onClick = onReturn) { Text("返回") } },
        confirmButton = { TextButton(onClick = { failure = null; attempt++ }) { Text("重试") } })
    else RlDialog(onDismissRequest = {}, dismissible = false) {
        Surface(shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
            Text("正在整理中英对照", Modifier.padding(start = 12.dp))
        }
        }
    }
}
