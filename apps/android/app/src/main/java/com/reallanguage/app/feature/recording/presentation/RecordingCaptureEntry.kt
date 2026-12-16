package com.reallanguage.app.feature.recording.presentation

import com.reallanguage.app.core.designsystem.RlAlertDialog
import androidx.activity.compose.BackHandler
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.reallanguage.app.feature.recording.domain.*
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun RecordingCaptureEntry(
    viewModel: ActiveRecordingViewModel,
    preview: RecordingConfirmationRepository,
    discard: RecordingDeletionRepository,
    onBack: () -> Unit,
    transcribe: suspend (recordingId: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val currentBack by rememberUpdatedState(onBack)
    val currentTranscribe by rememberUpdatedState(transcribe)
    var savedId by rememberSaveable { mutableStateOf<String?>(null) }
    var saveAndReturn by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var discarding by rememberSaveable { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val playback = preview.playbackState?.collectAsState()?.value
    val scope = rememberCoroutineScope()
    DisposableEffect(preview) { onDispose { preview.stopPlayback() } }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is ActiveRecordingEffect.OpenCompletion) savedId = effect.recordingId
        }
    }
    LaunchedEffect(savedId, discarding, saveAndReturn, state.recording, state.stopping, state.error) {
        val id = savedId
        when {
            id != null && discarding -> {
                if (discard.delete(id, UUID.randomUUID().toString()) != RecordingDeletionResult.Failed) currentBack()
                else {
                    discarding = false
                    failure = "录音未能删除，请在本机录音中重试"
                }
            }
            id != null && saveAndReturn -> currentBack()
            id == null && (saveAndReturn || discarding) && state.error != null -> {
                if (state.recording) {
                    saveAndReturn = false
                    discarding = false
                } else currentBack()
            }
            id == null && (saveAndReturn || discarding) && state.recording && !state.stopping ->
                viewModel.onAction(ActiveRecordingAction.StopRequested)
        }
    }
    val goBack: () -> Unit = {
        if (!processing && !discarding && !saveAndReturn) {
            preview.stopPlayback()
            if (savedId != null || (state.error != null && !state.recording)) currentBack()
            else saveAndReturn = true
        }
    }
    BackHandler(onBack = goBack)
    if (confirmDiscard) RlAlertDialog(onDismissRequest = { confirmDiscard = false },
        title = { Text("放弃这次录音？") }, text = { Text("这段录音将被删除。") },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("取消") } },
        confirmButton = { TextButton(onClick = {
            confirmDiscard = false
            discarding = true
        }) { Text("放弃录音") } })
    RecordingCapturePage(
        state = if (savedId == null) state else state.copy(stopping = false, recording = false, paused = false),
        onAction = viewModel::onAction, onBack = goBack, transcribing = processing,
        completed = savedId != null, playing = playback == RecordingPlaybackResult.Playing,
        transcriptionFailure = failure ?: if (playback == RecordingPlaybackResult.Failed) "暂时无法播放" else null,
        onDiscard = { confirmDiscard = true },
        onListen = {
            savedId?.let { id -> scope.launch { preview.togglePlayback(id) } }
        },
        onRetryTranscription = {
            val id = savedId
            if (id != null && !processing) {
                processing = true
                failure = null
                preview.stopPlayback()
                scope.launch {
                    try {
                        currentTranscribe(id)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        failure = "转写未完成，录音已保存在本机"
                    } finally {
                        processing = false
                    }
                }
            }
        },
    )
}
