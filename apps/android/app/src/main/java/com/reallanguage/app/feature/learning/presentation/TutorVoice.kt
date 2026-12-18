package com.reallanguage.app.feature.learning.presentation

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale

internal data class TutorClip(val id: String, val levels: String) {
    fun jawAt(ms: Int): Int = if (ms < 0) 0 else levels.getOrNull(ms / 40)?.digitToIntOrNull()?.coerceIn(0, 6) ?: 0
}

private object TutorRecordings {
    @Volatile private var index: Map<String, TutorClip>? = null

    fun find(context: Context, text: String): TutorClip? {
        val clips = index ?: context.assets.open("tutor/voice/index.tsv").bufferedReader().useLines { lines ->
            lines.associate { line ->
                val (id, caption, levels) = line.split('\t')
                caption to TutorClip(id, levels)
            }
        }.also { index = it }
        return clips[text]
    }
}

/** Only fixed instructional copy is spoken. Never read answers or microphone transcripts aloud. */
internal class TutorVoice(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var speaker: TextToSpeech? = null
    private var player: MediaPlayer? = null
    private var clip: TutorClip? = null
    private var startedAt = 0L
    private var request = 0
    var playing by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var unavailable by mutableStateOf(false)
        private set

    fun stop() {
        request++
        main.removeCallbacksAndMessages(null)
        speaker?.stop()
        speaker?.shutdown()
        speaker = null
        player?.release()
        player = null
        clip = null
        playing = false
        loading = false
    }

    /** Use the audio position, so a slow frame or delayed audio start cannot advance the lips. */
    fun jaw(): Int {
        val active = player ?: return 0
        val ms = try { active.currentPosition } catch (_: IllegalStateException) {
            (SystemClock.uptimeMillis() - startedAt).toInt()
        }
        return clip?.jawAt(ms) ?: 0
    }

    fun play(text: String) {
        stop()
        unavailable = false
        loading = true
        val token = request
        fun finish(failed: Boolean) {
            if (token != request) return
            stop()
            unavailable = failed
        }
        main.postDelayed({ finish(true) }, 8000)
        // First choice is a complete, locally stored utterance. No synthesis request on the phone.
        try {
            val recording = TutorRecordings.find(context, text)
            if (recording != null) {
                val audio = MediaPlayer()
                player = audio
                clip = recording
                audio.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                context.assets.openFd("tutor/voice/${recording.id}.ogg").use {
                    audio.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
                audio.setOnCompletionListener { finish(false) }
                audio.setOnErrorListener { _, _, _ -> finish(true); true }
                audio.setOnPreparedListener {
                    if (token == request && player === it) {
                        main.removeCallbacksAndMessages(null)
                        startedAt = SystemClock.uptimeMillis()
                        it.start()
                        loading = false
                        playing = true
                        main.postDelayed({ finish(true) }, 30000)
                    }
                }
                audio.prepareAsync()
                return
            }
        } catch (_: java.io.IOException) {
            // A device may not expose an uncompressed file descriptor. Retain system speech.
            player?.release()
            player = null
            clip = null
        }
        speaker = TextToSpeech(context) { status ->
            main.post {
                if (token != request) return@post
                val engine = speaker
                if (status != TextToSpeech.SUCCESS || engine == null || engine.setLanguage(Locale.CHINA) < 0) {
                    finish(true)
                    return@post
                }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String) {
                        main.post {
                            if (token == request) {
                                main.removeCallbacksAndMessages(null)
                                loading = false
                                playing = true
                                main.postDelayed({ finish(true) }, 30000)
                            }
                        }
                    }
                    override fun onDone(id: String) { main.post { finish(false) } }
                    override fun onError(id: String) { main.post { finish(true) } }
                })
                if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "guide-$token") == TextToSpeech.ERROR)
                    finish(true)
            }
        }
    }
}

@Composable
internal fun rememberTutorVoice(): TutorVoice {
    val context = LocalContext.current.applicationContext
    val voice = remember(context) { TutorVoice(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(voice, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) voice.stop()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            voice.stop()
        }
    }
    return voice
}
