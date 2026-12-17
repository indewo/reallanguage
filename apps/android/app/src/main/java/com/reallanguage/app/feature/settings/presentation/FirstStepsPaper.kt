package com.reallanguage.app.feature.settings.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.feature.learning.presentation.RetellPaper

internal object FirstStepsInk {
    val Navy = Color(0xFF071A33)
    val Blue = Color(0xFF435F77)
    val Rust = Color(0xFFAC5037)
    val Olive = Color(0xFF50664A)
    val Soft = Color(0xFF52616A)
    val Rule = Color(0xBACCBCA3)
}

/** Stroke and viewport of the vector drawings in first-steps.html. */
internal fun firstStepsIcon(name: String, path: String, line: Float = 1.8f): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(path).toNodes(), stroke = SolidColor(Color.Black),
            strokeLineWidth = line, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .build()

/** The first-steps designs use a 100 × 45 grid. Only the right page scrolls on short screens. */
@Composable
internal fun FirstStepsPaper(
    title: String,
    art: Int,
    modifier: Modifier = Modifier,
    caption: AnnotatedString? = null,
    artModifier: Modifier = Modifier,
    fieldsModifier: Modifier = Modifier,
    step: Int? = null,
    total: Int = 2,
    footer: (@Composable RowScope.(Dp) -> Unit)? = null,
    content: @Composable ColumnScope.(Dp) -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.rl_paper_background), null,
            Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            val short = maxHeight < 290.dp
            val narrow = maxWidth <= 740.dp
            val u = minOf(maxWidth / 100, if (short) 8.dp else maxHeight / 45).coerceIn(5.5.dp, 14.dp)
            val showArt = !short && maxWidth >= 560.dp && LocalDensity.current.fontScale <= 1.35f
            val portrait = maxWidth <= maxHeight
            val margin = u * if (narrow) 2.7f else 3.6f
            ProvideTextStyle(TextStyle(color = FirstStepsInk.Navy, fontFamily = EditorialFont.Serif,
                fontWeight = FontWeight.Medium, letterSpacing = 0.sp)) {
                Column(Modifier.widthIn(max = u * 104).heightIn(max = if (portrait) maxHeight else u * 54)
                    .fillMaxSize().padding(horizontal = margin)) {
                    if (!short) {
                        FirstStepsHeading(title, u, step, total, showBrand = caption != null)
                        Spacer(Modifier.height(u * .4f))
                    }
                    RetellPaper(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                        Row(Modifier.fillMaxSize()
                            .padding(start = u * 2.45f, end = u * if (narrow) 2.6f else 3.8f),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (showArt) {
                                FirstStepsArt(art, caption, u, narrow, artModifier
                                    .fillMaxWidth(if (narrow) .31f else .32f).fillMaxHeight())
                                VerticalDivider(Modifier.fillMaxHeight(.76f), thickness = .8.dp, color = Color(0x90C3AF91))
                            }
                            key(title) {
                                Column(fieldsModifier.weight(1f).fillMaxHeight()
                                    .padding(start = u * if (narrow || !showArt) 2.8f else 3.8f)
                                    .verticalScroll(rememberScrollState()).padding(top = u * 1.25f, bottom = u * 1.4f),
                                    verticalArrangement = Arrangement.Center) {
                                    if (!showArt && portrait && !short) {
                                        FirstStepsArt(art, caption, u, narrow, artModifier.fillMaxWidth().height(u * 35))
                                    }
                                    content(u)
                                }
                            }
                        }
                    }
                    if (footer != null) {
                        Row(Modifier.fillMaxWidth().padding(top = u * .4f)
                            .heightIn(min = if (short) 48.dp else u * 8.8f),
                            horizontalArrangement = Arrangement.spacedBy(u * 1.22f, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically) { footer(u) }
                    } else Spacer(Modifier.height(u * 3.15f))
                }
            }
        }
    }
}

@Composable
private fun FirstStepsArt(
    art: Int, caption: AnnotatedString?, u: Dp, narrow: Boolean, modifier: Modifier,
) {
    Column(modifier.padding(horizontal = u * .45f, vertical = u * 1.9f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(painterResource(art), null, Modifier.weight(1f, fill = false)
            .fillMaxWidth(.88f).height(u * if (caption == null) 21f else 15.9f), contentScale = ContentScale.Fit)
        if (caption != null) {
            Spacer(Modifier.height(u * 1.35f))
            val size = if (narrow) 13.sp else (u.value * 1.78f).coerceAtLeast(14f).sp
            BoxWithConstraints {
                // Preserve the approved break when it fits the safe width, otherwise balance the whole sentence.
                val longest = caption.text.lineSequence().maxOf { it.length }
                val canKeepBreak = with(LocalDensity.current) { size.toDp() } * longest <= maxWidth
                val visible = if (canKeepBreak || caption.spanStyles.isNotEmpty()) caption
                    else AnnotatedString(caption.text.replace("\n", ""))
                Text(visible, Modifier.testTag("first-steps-caption"), fontSize = size, lineHeight = size * 1.58f,
                    textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading))
            }
        }
    }
}

@Composable
private fun FirstStepsHeading(title: String, u: Dp, step: Int?, total: Int, showBrand: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(u * 8.4f), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val heading = with(density) { (u * 3).toSp() }
        if (showBrand && maxWidth > 405.dp) {
            Text("RealLanguage", Modifier.align(Alignment.CenterStart), fontFamily = RlFont.Brand,
                fontSize = with(density) { (u * 2.85f).toSp() }, letterSpacing = with(density) { (u * -.11f).toSp() })
        }
        Box {
            Text(title, Modifier.padding(bottom = u * 1.74f), fontSize = heading, lineHeight = heading * 1.2f, fontWeight = FontWeight.Bold,
                letterSpacing = heading * .04f)
            Image(painterResource(R.drawable.rl_handdrawn_terracotta_underline), null,
                Modifier.matchParentSize().padding(top = u * 3.6f).graphicsLayer { scaleX = 1.16f }
                    .then(if (step == null) Modifier.testTag("daily-reminder-title-underline") else Modifier),
                contentScale = ContentScale.FillBounds)
        }
        if (step != null) {
            val size = with(density) { (u * 1.58f).coerceAtLeast(13.dp).toSp() }
            val compact = maxWidth < 430.dp
            Column(Modifier.align(Alignment.CenterEnd).width(IntrinsicSize.Max),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * .5f)) {
                Row(Modifier.widthIn(min = if (!compact && total == 3) u * 14.6f else 0.dp),
                    horizontalArrangement = Arrangement.Center) {
                    if (!compact) {
                        Text(if (total == 3) "学习目标" else "首次设置", fontSize = size, lineHeight = size * 1.3f)
                        Spacer(Modifier.width(u * 1.58f))
                    }
                    Text("$step / $total", color = FirstStepsInk.Soft, fontSize = size, lineHeight = size * 1.3f)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * .42f)) {
                    repeat(total) { index ->
                        val color = when {
                            index + 1 < step -> FirstStepsInk.Blue
                            index + 1 == step -> FirstStepsInk.Rust
                            else -> Color(0xFFCFC6B7)
                        }
                        Spacer(Modifier.weight(1f).height((u * .35f).coerceAtLeast(3.dp))
                            .background(color, RoundedCornerShape(3.dp)))
                    }
                }
            }
        }
    }
}

@Composable
internal fun FirstStepsAction(
    label: String, u: Dp, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, back: Boolean = false, primary: Boolean = true,
    arrow: Boolean = false, icon: ImageVector? = null, iconModifier: Modifier = Modifier,
) {
    val fill = when {
        back -> Color.Transparent
        !primary -> Color(0x63FFFAF1)
        enabled -> FirstStepsInk.Rust
        else -> Color(0xFFE1D9CD)
    }
    val color = when {
        !enabled -> Color(0xFF656666)
        back || !primary -> FirstStepsInk.Navy
        else -> Color(0xFFFFFAF0)
    }
    val em = (u * 1.83f).coerceAtLeast(15.dp)
    val text = with(LocalDensity.current) { minOf(em * 1.4f, em.value.sp.toDp()).toSp() }
    val shape = RoundedCornerShape(em * .41f)
    Row(modifier.widthIn(min = when { back -> em * 4; primary -> em * 10.1f; else -> em * 7.2f })
        .heightIn(min = maxOf(44.dp, em * 2.74f)).clip(shape).background(fill)
        .then(if (!back && !primary) Modifier.border(1.dp, Color(0xFFB7A990), shape) else Modifier)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = if (back) 0.dp else em * .8f, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(em * .46f, if (back) Alignment.Start else Alignment.CenterHorizontally)) {
        if (back || icon != null) Icon(icon ?: Icons.AutoMirrored.Outlined.ArrowBack, null,
            iconModifier.size(em * 1.22f), tint = color)
        Text(label, color = color, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.SemiBold,
            fontSize = text, lineHeight = text * 1.4f)
        if (arrow) Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(em * 1.22f), tint = color)
    }
}
