package com.reallanguage.app.feature.formation.presentation

import androidx.compose.runtime.Composable

@Composable
fun EnglishGenerationScreen(state: EnglishGenerationUiState, onAction: (EnglishGenerationAction) -> Unit) {
    PreparationWaitScreen(
        title = if (state.failed) "英语表达生成失败" else "正在生成英语表达",
        cue = "我来看看这几句用英语怎么说。",
        error = if (state.failed) "暂时没能生成英语表达，请重试。" else null,
        backLabel = "返回重点句选择",
        onRetry = { onAction(EnglishGenerationAction.RetryRequested) },
        onBack = { onAction(EnglishGenerationAction.ReturnToSelectionRequested) },
    )
}
