package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import kotlin.math.roundToInt

/** Share the chapter cards' deckled paper. Draw the ruling separately so the holes stay round. */
@Composable
internal fun RetellPaper(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier) {
        Image(
            painterResource(R.drawable.rl_practice_paper), null,
            Modifier.matchParentSize().graphicsLayer { scaleX = 1.035f; scaleY = 1.07f },
            contentScale = ContentScale.FillBounds,
        )
        Canvas(Modifier.matchParentSize().testTag("learning-round-hole-strip")) {
            // The approved layout spans 92.7 design units, including the 2.38-unit binding.
            val unit = (size.width / 92.7f).coerceIn(6.dp.toPx(), 14.dp.toPx())
            val binding = 2.38f * unit
            val stroke = (unit * .065f).coerceAtLeast(1f)
            val lines = (size.height / (3 * unit)).toInt()
            repeat(lines) { index ->
                val y = (index + 1) * 3 * unit
                drawLine(Color(0x19AA9678), Offset(binding, y), Offset(size.width - unit * .4f, y), stroke)
            }
            drawLine(Color(0x48BF7860), Offset(binding, 0f), Offset(binding, size.height), stroke)
            val holes = (size.height / (unit * 2.53f)).roundToInt()
            repeat(holes) { index ->
                val center = Offset(binding / 2, (index + .5f) * size.height / holes)
                drawCircle(Color(0xFFE1D4BF), unit * .37f, center)
                drawCircle(Color(0xFFD5C6B0), unit * .29f, center)
            }
        }
        content()
    }
}

@Composable
internal fun StudyIllustration(
    art: Int, label: String, modifier: Modifier = Modifier, count: String? = null,
    labelModifier: Modifier = Modifier, imageModifier: Modifier = Modifier,
) {
    if (LocalTutor.current != null) {
        Box(modifier) {
            TutorPane(Modifier.fillMaxSize().padding(horizontal = 6.dp), label, count, labelModifier, imageModifier)
        }
        return
    }
    val round = count
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val preferred = if (art == R.drawable.rl_practice_mic && label.length <= 4)
            (maxWidth.value * .079f).coerceIn(16f, 22f).sp else 15.sp
        // Four full-width glyphs, tracking and both tape margins must fit even at 2× text size.
        val em = minOf(with(density) { preferred.toDp() }, maxWidth / maxOf(6.15f, label.length + 2.3f))
        val fontSize = with(density) { em.toSp() }
        val stacked = round != null && maxWidth < em * 9.6f
        val bounded = constraints.hasBoundedHeight
        val labelText: @Composable () -> Unit = {
            Text(label, color = Color(0xFFFFFDF6), fontFamily = EditorialFont.Serif,
                fontWeight = FontWeight.Bold, fontSize = fontSize, lineHeight = fontSize * 1.38f,
                letterSpacing = fontSize * .045f)
        }
        val drawCount: @Composable () -> Unit = {
            if (round != null) Text(round, color = Color(0xFFFFFDF6), fontFamily = EditorialFont.Serif,
                fontSize = fontSize * .86f, lineHeight = fontSize * 1.1f)
        }
        val artWidth = maxWidth
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            // Reserve the label's measured height before fitting the illustration.
            Image(
                painterResource(art), null,
                (if (bounded) Modifier.weight(1f, fill = false) else Modifier)
                    .then(imageModifier).width(artWidth * .95f).height(artWidth * if (art == R.drawable.rl_practice_mic) .504f else .69f),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.height(em * .9f))
            StudyTape(labelModifier) {
                if (stacked) {
                    Column(Modifier.padding(horizontal = em * .62f, vertical = em * .32f),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        labelText()
                        drawCount()
                    }
                } else {
                    Row(Modifier.padding(horizontal = em * .9f, vertical = em * .34f),
                        horizontalArrangement = Arrangement.spacedBy(em * .46f),
                        verticalAlignment = Alignment.CenterVertically) {
                        labelText()
                        if (round != null) {
                            Spacer(Modifier.width(1.dp).height(em * .86f).background(Color(0x88FFFFFF)))
                            drawCount()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudyLabel(label: String, modifier: Modifier = Modifier) {
    StudyTape(modifier) {
        Text(label, Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            fontFamily = EditorialFont.Serif, color = Color(0xFFFFFDF6),
            fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StudyTape(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Image(
            painterResource(R.drawable.rl_torn_blue), null,
            Modifier.matchParentSize().graphicsLayer { scaleX = 1.06f; scaleY = 1.25f },
            contentScale = ContentScale.FillBounds,
        )
        content()
    }
}
