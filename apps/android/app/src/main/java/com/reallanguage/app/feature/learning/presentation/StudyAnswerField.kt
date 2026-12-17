package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.core.designsystem.RlKeyboardAwareBasicTextField

private val FieldInk = Color(0xFF435F77)
private val FieldShape = RoundedCornerShape(6.dp)

private fun Modifier.answerBox(focused: Boolean) = fillMaxWidth()
    .background(Color(0x7AFFFDF8), FieldShape)
    .border(if (focused) 2.dp else 1.dp, if (focused) FieldInk else Color(0xFFB6A88D), FieldShape)

/** Keep IME composition, selection and the landscape keyboard bar on the same editing source. */
@Composable
internal fun StudyAnswerField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String = "请输入完整英文",
    suffix: String = "",
    compact: Boolean = false,
    textSize: Int = if (compact) 17 else 19,
    suffixModifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val style = TextStyle(
        fontFamily = RlFont.Brand, fontWeight = FontWeight.Medium, color = RlColor.Ink,
        fontSize = textSize.sp, lineHeight = (textSize * 1.42f).sp,
    )
    RlKeyboardAwareBasicTextField(
        value, onValueChange,
        modifier = modifier.answerBox(focused).heightIn(min = if (compact) 60.dp else 76.dp),
        enabled = enabled, textStyle = style, interactionSource = interaction,
        cursorBrush = SolidColor(FieldInk),
    ) { editor ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (compact) 5.dp else 9.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(
                    placeholder, color = Color(0xFF777970), fontFamily = EditorialFont.Serif,
                    fontSize = (textSize * .88f).sp, lineHeight = style.lineHeight,
                )
                editor()
            }
            if (suffix.isNotEmpty()) Text(suffix, modifier = suffixModifier, style = style)
        }
    }
}

private val latinHintRun = Regex("""[A-Za-z0-9 .,!?'"’:-]+""")

@Composable
internal fun StudyHint(text: String, modifier: Modifier = Modifier) {
    val hint = remember(text) {
        buildAnnotatedString {
            append(text)
            latinHintRun.findAll(text).forEach {
                addStyle(SpanStyle(fontFamily = RlFont.Brand), it.range.first, it.range.last + 1)
            }
        }
    }
    Text(
        hint, modifier.fillMaxWidth().background(Color(0x127D926C)).drawBehind {
            val stroke = 2.5.dp.toPx()
            drawLine(Color(0xFF7D926C), Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
        }.padding(horizontal = 11.dp, vertical = 5.dp),
        fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Medium, color = Color(0xFF50664A),
        fontSize = 14.sp, lineHeight = 20.sp,
    )
}

/** A transcript may be edited only while its workflow accepts changes. */
@Composable
internal fun StudyTranscript(
    value: String,
    onValueChange: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val style = TextStyle(
        fontFamily = RlFont.Brand, fontWeight = FontWeight.Medium, color = RlColor.Ink,
        fontSize = 16.5.sp, lineHeight = 23.sp,
    )
    BoxWithConstraints(modifier.answerBox(focused).heightIn(min = 65.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
        val label = @Composable {
            Text("本次转写", fontFamily = EditorialFont.Serif, fontSize = 19.sp, lineHeight = 26.sp,
                color = FieldInk, fontWeight = FontWeight.Medium)
        }
        val text: @Composable (Modifier) -> Unit = { placement ->
            if (onValueChange == null) {
                Text(value, placement.then(textModifier), style = style)
            } else {
                RlKeyboardAwareBasicTextField(
                    value, onValueChange, placement.then(textModifier), textStyle = style,
                    cursorBrush = SolidColor(FieldInk), interactionSource = interaction,
                )
            }
        }
        if (maxWidth < 242.dp * LocalDensity.current.fontScale) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                label()
                text(Modifier.fillMaxWidth().heightIn(min = 32.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 49.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(Modifier.align(Alignment.CenterVertically)) { label() }
                text(Modifier.weight(1f).heightIn(min = 49.dp))
            }
        }
    }
}
