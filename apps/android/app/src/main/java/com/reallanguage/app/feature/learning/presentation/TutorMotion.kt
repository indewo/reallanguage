package com.reallanguage.app.feature.learning.presentation

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.random.Random

internal enum class TutorPose { Wave, Point, Listen, Encourage, Praise, Rest, Talk }

private const val Columns = 7
private const val Rows = 6
private const val Frames = Columns * Rows
private const val Fps = 16

/** A single sheet at a time. Keep the last frame on screen while the next gesture decodes. */
@Composable
internal fun TutorMotion(pose: TutorPose, bun: Boolean, modifier: Modifier, replay: Int, voice: TutorVoice?) {
    if (bun) return XiaohePortrait(pose, modifier, replay, voice)
    val assets = LocalContext.current.assets
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var sheet by remember { mutableStateOf<ImageBitmap?>(null) }
    val frame = remember { mutableIntStateOf(0) }
    val speaking = voice?.playing == true
    // Releasing the voice or returning from the background must not repeat the pointing gesture.
    var seen by remember(bun, pose, replay) { mutableStateOf(false) }
    LaunchedEffect(lifecycle, bun, pose, replay, speaking) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var action = when {
                speaking -> TutorPose.Talk
                seen -> TutorPose.Rest
                else -> pose
            }
            seen = true
            while (true) {
                val look = "bob"
                val decoded = withContext(Dispatchers.IO) {
                    assets.open("tutor/${look}_${action.name.lowercase()}.webp").use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                            inPreferredConfig = Bitmap.Config.RGB_565
                        })?.asImageBitmap()
                    }
                } ?: break
                sheet = decoded
                frame.intValue = 0
                if (!ValueAnimator.areAnimatorsEnabled()) {
                    if (action != TutorPose.Rest && action != TutorPose.Talk) frame.intValue = 12
                    break
                }
                if (action == TutorPose.Rest) idleMotion(replay > 0) { frame.intValue = it }
                if (action == TutorPose.Talk) speechMotion(requireNotNull(voice)) { frame.intValue = it }
                val start = SystemClock.uptimeMillis()
                do {
                    val tick = (SystemClock.uptimeMillis() - start) * Fps / 1000
                    if (tick >= Frames) break
                    frame.intValue = tick.toInt()
                    delay((start + (tick + 1) * 1000 / Fps - SystemClock.uptimeMillis()).coerceAtLeast(1L))
                } while (true)
                action = TutorPose.Rest
            }
        }
    }
    Canvas(modifier) {
        val image = sheet ?: return@Canvas
        val w = image.width / Columns
        val h = image.height / Rows
        val scale = maxOf(size.width / w, size.height / h)
        val dest = IntSize((w * scale).roundToInt(), (h * scale).roundToInt())
        val index = frame.intValue
        drawImage(image, IntOffset(index % Columns * w, index / Columns * h), IntSize(w, h),
            IntOffset((size.width - dest.width).roundToInt() / 2, (size.height - dest.height).roundToInt() / 2),
            dest, filterQuality = FilterQuality.Low)
    }
}

// Each path departs from and returns to the same neutral pose. Eyes close faster than
// they open. Choose the next event only after the previous one has settled.
private suspend fun idleMotion(replay: Boolean, draw: (Int) -> Unit): Nothing {
    var last = if (replay) 0 else -1
    var blinkAt = SystemClock.uptimeMillis() + Random.nextLong(1100, 4100)
    while (true) {
        if (SystemClock.uptimeMillis() >= blinkAt) {
            for (i in intArrayOf(12, 14, 13, 11, 0)) {
                draw(i)
                delay(37)
            }
            blinkAt = SystemClock.uptimeMillis() + Random.nextLong(2200, 5700)
        }
        val event = if (last != 0) 0 else Random.nextInt(1, 4)
        last = event
        val start = intArrayOf(0, 14, 24, 32)[event]
        val length = when (event) {
            0 -> Random.nextInt(6, 11)
            1 -> Random.nextInt(6, 11)
            2 -> Random.nextInt(4, 9)
            else -> Random.nextInt(5, 10)
        }
        val speed = when (event) {
            0 -> Random.nextLong(102, 162)
            2 -> Random.nextLong(30, 47)
            else -> Random.nextLong(44, 65)
        }
        for (i in 1..length) {
            draw(start + i)
            delay(speed)
        }
        if (event == 1 || event == 3) delay(Random.nextLong(280, 900))
        for (i in length - 1 downTo 1) {
            draw(start + i)
            delay(speed + 9)
        }
        draw(0)
        delay(Random.nextLong(110, 480))
    }
}

private suspend fun speechMotion(voice: TutorVoice, draw: (Int) -> Unit): Nothing {
    var blinkAt = SystemClock.uptimeMillis() + Random.nextLong(1050, 3700)
    var nod = 0
    while (true) {
        val now = SystemClock.uptimeMillis()
        val jaw = voice.jaw()
        val sinceBlink = now - blinkAt
        if (sinceBlink >= 160) blinkAt = now + Random.nextLong(2500, 4900)
        // A small head dip follows a stressed syllable. Silence returns to neutral.
        nod = (jaw / 2).coerceIn(nod - 1, nod + 1)
        val row = when (sinceBlink) {
            in 42..92 -> 5
            in 0..159 -> 4
            else -> nod
        }
        draw(row * Columns + jaw)
        delay(40)
    }
}
