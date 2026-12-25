package com.reallanguage.app.feature.learning.presentation

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import kotlin.math.exp
import kotlinx.coroutines.withContext
import kotlin.random.Random

internal enum class TutorPose { Wave, SceneChoice, Point, Listen, Encourage, Praise, Rest, Talk }

private fun pulse(t: Long, start: Long, duration: Long): Float {
    val phase = ((t - start).toFloat() / duration).coerceIn(0f, 1f)
    val s = sin(PI * phase).toFloat()
    return s * s
}

// The eyes and lips have independent tracks, so blinking never interrupts a syllable.
@Composable
internal fun XiaohePortrait(pose: TutorPose, modifier: Modifier, replay: Int, voice: TutorVoice?) {
    val assets = LocalContext.current.assets
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val art by produceState<Map<String, androidx.compose.ui.graphics.ImageBitmap>>(emptyMap(), assets) {
        value = withContext(Dispatchers.IO) {
            listOf("listen_eyes", "listen_lips", "praise_eyes", "praise_lips", "side_eyes", "side_lips", "front", "blink", "closed", "open", "round", "point", "listen", "praise").associateWith {
                assets.open("tutor/b_$it.png").use { stream -> BitmapFactory.decodeStream(stream).asImageBitmap() }
            }
        }
    }
    if (art.isEmpty()) return
    val gesture = when (pose) {
        TutorPose.SceneChoice, TutorPose.Point, TutorPose.Wave -> "point"
        TutorPose.Listen -> "listen"
        TutorPose.Praise, TutorPose.Encourage -> "praise"
        else -> "front"
    }
    val currentVoice by rememberUpdatedState(voice)
    val playing by rememberUpdatedState(voice?.playing == true)
    val replayCount by rememberUpdatedState(replay)
    val currentGesture by rememberUpdatedState(gesture)
    var blink by remember { mutableFloatStateOf(0f) }
    var jaw by remember { mutableFloatStateOf(0f) }
    var rounded by remember { mutableStateOf(false) }
    var dip by remember { mutableFloatStateOf(0f) }
    var breath by remember { mutableFloatStateOf(0f) }
    var tilt by remember { mutableFloatStateOf(0f) }
    var wrist by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val animate = ValueAnimator.areAnimatorsEnabled()
            blink = 0f
            jaw = 0f
            dip = 0f
            tilt = 0f
            wrist = 0f
            breath = 0f
            if (!animate) return@repeatOnLifecycle
            val start = SystemClock.uptimeMillis()
            var gestureStart = start
            var seenReplay = replayCount
            var nextBlink = start + Random.nextLong(2300, 4100)
            var cycleStart = start
            var cycleMs = Random.nextLong(3100, 4800)
            var side = 1f
            var last = 0
            var picture = currentGesture
            var previousFrame = start
            while (true) {
                kotlinx.coroutines.delay(16L)
                val now = SystemClock.uptimeMillis()
                val dt = (now - previousFrame).coerceIn(1L, 64L).toFloat()
                previousFrame = now
                fun follow(value: Float, target: Float, time: Float) =
                    value + (target - value) * (1f - exp(-dt / time))
                val speaking = playing
                if (seenReplay != replayCount || picture != currentGesture) {
                    picture = currentGesture
                    seenReplay = replayCount
                    gestureStart = now
                }
                val elapsed = now - gestureStart
                if (now - cycleStart >= cycleMs) {
                    cycleStart = now
                    side = if (Random.nextBoolean()) -1f else 1f
                    cycleMs = Random.nextLong(3100, 4800)
                }
                breath = 2.4f * (1f - kotlin.math.cos(6.283185f * (now - cycleStart) / cycleMs))
                val idle = pulse(now - cycleStart, 120, cycleMs - 360)
                val beat = pulse(elapsed, 0, 2800)
                val echo = pulse(elapsed, 3100, 3100)
                val targetTilt = when (picture) {
                    "point" -> 3.5f * beat + side * idle * 2.5f
                    "listen" -> 5f * beat + 3f * echo + side * idle * 2f
                    "praise" -> 4f * beat + side * idle * 2f
                    else -> side * idle * (if (speaking) 3f else 4f)
                }
                fun ease(from: Long, duration: Long): Float {
                    val t = ((elapsed - from).toFloat() / duration).coerceIn(0f, 1f)
                    return t * t * (3f - 2f * t)
                }
                val offer = ease(0, 950) - ease(5200, 1700)
                wrist = follow(wrist, 9f - 12f * offer + 2f * idle, 185f)
                tilt = follow(tilt, targetTilt, 165f)
                val level = if (speaking) currentVoice?.jaw() ?: 0 else 0
                if (level > 0 && last == 0) rounded = Random.nextInt(4) == 0
                last = level
                jaw = follow(jaw, level.toFloat(), 39f)
                val nod = when (picture) {
                    "praise" -> 15f * pulse(elapsed, 120, 530) + 11f * pulse(elapsed, 680, 490)
                    "listen" -> 8f * echo + 4f * idle + jaw
                    "point" -> 7f * pulse(elapsed, 0, 1900) + jaw + 4f * idle
                    else -> if (speaking) jaw * 1.6f else 9f * pulse(now - cycleStart, 600, 980)
                }
                dip = follow(dip, nod, 85f)
                val since = now - nextBlink
                blink = when {
                    since < 0 -> 0f
                    since < 55 -> since / 55f
                    since < 115 -> 1f
                    else -> (1f - (since - 115) / 95f).coerceAtLeast(0f)
                }
                if (since > 220) nextBlink = now + Random.nextLong(2200, 5300)

            }
        }
    }
    Crossfade(gesture, modifier, animationSpec = tween(260), label = "Tutor gesture") { picture ->
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFFFBF0E3))
            val base = art.getValue(picture)
            val front = picture == "front"
            val scale = minOf(size.height / (if (front) 722f else 616f), size.width / base.width)
            val left = (size.width - base.width * scale) / 2
            withTransform({
                translate(left, size.height - (base.height - breath) * scale)
                scale(scale, scale, androidx.compose.ui.geometry.Offset.Zero)
            }) {
                // Keep the shoulders fixed. The neck joint sits inside the overlap
                // between the collar and chin, and the pointing hand pivots at its cuff.
                val neck = when (picture) {
                    "point" -> Offset(218f, 329f)
                    "listen" -> Offset(228f, 347f)
                    "praise" -> Offset(232f, 331f)
                    else -> Offset(240f, 501f)
                }
                val pointing = picture == "point"
                val right = if (pointing) 350f else base.width.toFloat()
                clipRect(0f, neck.y - 4f, right, base.height.toFloat()) { drawImage(base) }
                if (pointing) {
                    // Keep the jacket behind the palm and place the overlap inside the cuff.
                    clipRect(348f, 340f, 365f, 616f) { drawImage(base) }
                    clipRect(363f, 451f, 536f, 616f) { drawImage(base) }
                    rotate(wrist, Offset(395f, 453f)) {
                        clipRect(364f, 275f, 536f, 458f) { drawImage(base) }
                    }
                }
                withTransform({
                    translate(0f, dip)
                    rotate(tilt, neck)
                }) {
                    clipRect(0f, 0f, right, neck.y + 4f) { drawImage(base) }
                    if (pointing) {
                        scale(536f / 1170f, 616f / 1345f, Offset.Zero) {
                            if (blink > .01f) drawImage(art.getValue("side_eyes"), Offset(371f, 343f), blink)
                            drawImage(art.getValue("side_lips"), Offset(463f, 539f), (1f - jaw / 4f).coerceIn(0f, 1f))
                        }
                    }
                    if (picture == "listen" || picture == "praise") {
                        val listen = picture == "listen"
                        scale(if (listen) .58f else .55f, .565f, Offset.Zero) {
                            val eyes = if (listen) Offset(231f, 334f) else Offset(240f, 280f)
                            if (blink > .01f) drawImage(art.getValue("${picture}_eyes"), eyes, blink)
                            val lips = if (listen) Offset(336f, 480f) else Offset(346f, 428f)
                            if (jaw > .05f) drawImage(art.getValue("${picture}_lips"), lips, (jaw / 5f).coerceAtMost(1f))
                        }
                    }
                    if (front) {
                        fun layer(name: String, x: Float, y: Float, alpha: Float) {
                            if (alpha > .01f) drawImage(art.getValue(name), androidx.compose.ui.geometry.Offset(x,y), alpha.coerceAtMost(1f))
                        }
                        layer("blink", 130f, 292f, blink)
                        layer("closed", 186f, 401f, 1f - jaw / 1.5f)
                        if (rounded) layer("round", 186f, 401f, minOf(jaw / 2, (5 - jaw) / 2))
                        layer("open", 186f, 401f, (jaw - 2) / 3)
                    }
                }
            }
        }
    }
}
