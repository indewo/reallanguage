package com.reallanguage.app.feature.learning.presentation

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random

// The eyes and lips have independent tracks, so blinking never interrupts a syllable.
@Composable
internal fun XiaohePortrait(pose: TutorPose, modifier: Modifier, replay: Int, voice: TutorVoice?) {
    val assets = LocalContext.current.assets
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val art by produceState<Map<String, androidx.compose.ui.graphics.ImageBitmap>>(emptyMap(), assets) {
        value = withContext(Dispatchers.IO) {
            listOf("front", "blink", "closed", "open", "round", "point", "listen", "praise").associateWith {
                assets.open("tutor/b_$it.png").use { stream -> BitmapFactory.decodeStream(stream).asImageBitmap() }
            }
        }
    }
    if (art.isEmpty()) return
    val gesture = when (pose) {
        TutorPose.Point, TutorPose.Wave -> "point"
        TutorPose.Listen -> "listen"
        TutorPose.Praise, TutorPose.Encourage -> "praise"
        else -> "front"
    }
    val speaking = voice?.playing == true
    var picture by remember { mutableStateOf(gesture) }
    var blink by remember { mutableFloatStateOf(0f) }
    var jaw by remember { mutableFloatStateOf(0f) }
    var rounded by remember { mutableStateOf(false) }
    var dip by remember { mutableFloatStateOf(0f) }
    var breath by remember { mutableFloatStateOf(0f) }
    var shown by remember(pose, replay) { mutableStateOf(false) }
    LaunchedEffect(lifecycle, pose, replay, speaking, voice) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val animate = ValueAnimator.areAnimatorsEnabled()
            picture = if (speaking || shown && animate) "front" else gesture
            shown = true
            blink = 0f
            jaw = 0f
            dip = 0f
            breath = 0f
            if (!animate) return@repeatOnLifecycle
            val start = SystemClock.uptimeMillis()
            var nextBlink = start + Random.nextLong(2300, 4100)
            var cycleStart = start
            var cycleMs = Random.nextLong(3100, 4800)
            var last = 0
            while (true) {
                val now = SystemClock.uptimeMillis()
                val elapsed = now - start
                if (now - cycleStart >= cycleMs) {
                    cycleStart = now
                    cycleMs = Random.nextLong(3100, 4800)
                }
                breath = 2.4f * (1f - kotlin.math.cos(6.283185f * (now - cycleStart) / cycleMs))
                if (elapsed >= 2100) picture = "front"
                val level = if (speaking) voice.jaw() else 0
                if (level > 0 && last == 0) rounded = Random.nextInt(4) == 0
                last = level
                jaw += (level - jaw) * .65f
                dip += ((if (elapsed < 550) 11f * kotlin.math.sin(elapsed * .00571f) else jaw) - dip) * .36f
                val since = now - nextBlink
                blink = when {
                    since < 0 -> 0f
                    since < 55 -> since / 55f
                    since < 115 -> 1f
                    else -> (1f - (since - 115) / 95f).coerceAtLeast(0f)
                }
                if (since > 220) nextBlink = now + Random.nextLong(2200, 5300)
                delay(if (speaking || elapsed < 800 || since >= -100) 40L else 100L)
            }
        }
    }
    Canvas(modifier) {
        drawRect(Color(0xFFFBF0E3))
        val base = art.getValue(picture)
        val front = picture == "front"
        val scale = minOf(size.height / (if (front) 722f else 616f), size.width / base.width)
        val left = (size.width - base.width * scale) / 2
        withTransform({
            translate(left, size.height - (base.height - dip - breath) * scale)
            scale(scale, scale, androidx.compose.ui.geometry.Offset.Zero)
        }) {
            drawImage(base)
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
