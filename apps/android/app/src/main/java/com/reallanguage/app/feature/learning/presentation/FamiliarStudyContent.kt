package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.domain.normalizedEnglishTypography

internal val FamiliarRule = Color(0x9CC9B99E)

internal fun Modifier.familiarDivider() = drawBehind {
    drawLine(FamiliarRule, Offset(size.width, size.height * .14f),
        Offset(size.width, size.height * .86f), 1.dp.toPx())
}

/** The prompt can grow to multiple lines without displacing the writing surface or the controls. */
@Composable
internal fun BoxWithConstraintsScope.FamiliarBilingualContent(
    sentence: FixedLearningSentence,
    english: @Composable (Modifier) -> Unit,
    workspace: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val compact = maxWidth < 590.dp || maxHeight < 185.dp
    val promptMaxHeight = maxHeight * .39f
    val gap = if (compact) 5.dp else 9.dp
    Column(Modifier.fillMaxSize()) {
        key(sentence.sentenceId) {
            Row(
                Modifier.fillMaxWidth().heightIn(max = promptMaxHeight)
                    .testTag("learning-focus-${sentence.sentenceId}")
                    .verticalScroll(rememberScrollState())
                    .padding(top = if (compact) 0.dp else 4.dp, bottom = gap)
                    .heightIn(min = if (compact) 28.dp else 34.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(.59f).padding(end = if (compact) 8.dp else 18.dp)
                    .testTag("learning-english-${sentence.sentenceId}")) {
                    english(Modifier.fillMaxWidth())
                }
                Spacer(Modifier.width(1.dp).height(28.dp).background(FamiliarRule))
                Text(
                    sentence.textZh, Modifier.weight(.41f).padding(start = if (compact) 12.dp else 30.dp)
                        .testTag("learning-chinese-${sentence.sentenceId}"),
                    color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                    fontSize = if (compact) 14.sp else 16.sp, lineHeight = if (compact) 20.sp else 23.sp,
                )
            }
        }
        HorizontalDivider(color = FamiliarRule)
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f).padding(top = gap, bottom = if (compact) 0.dp else 5.dp)
                .testTag("learning-page-workspace"), content = workspace,
        )
    }
}

/** The illustration and the reading or listening prompt share one sheet. Retain the
 * surrounding chapter sentences in their original order, outside the interactive prompt. */
@Composable
internal fun BoxWithConstraintsScope.FamiliarIllustratedContent(
    illustration: @Composable (Modifier) -> Unit,
    chapter: FixedLearningChapter? = null,
    focusId: String? = null,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val sentences = chapter?.sentences.orEmpty()
    val focusIndex = sentences.indexOfFirst { it.sentenceId == focusId }
    val multi = focusIndex >= 0 && sentences.size > 1
    val compact = multi || maxWidth < 570.dp || LocalDensity.current.fontScale > 1.3f
    val artworkWidth = maxWidth * if (compact) .218f else .28f
    val gap = maxWidth * if (compact) .025f else .047f
    val contextLimit = maxHeight * .2f
    if (LocalTutor.current != null) {
        Row(Modifier.fillMaxSize().testTag("learning-module-paper")) {
            illustration(Modifier.fillMaxHeight().fillMaxWidth(TutorFraction).familiarDivider())
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = minOf(gap, 19.dp))) {
                if (multi && focusIndex > 0) {
                    FamiliarContext(sentences.take(focusIndex), Modifier.heightIn(max = contextLimit))
                    HorizontalDivider(color = FamiliarRule)
                }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).testTag("learning-page-workspace"), content = content)
                if (multi && focusIndex < sentences.lastIndex) {
                    HorizontalDivider(color = FamiliarRule)
                    FamiliarContext(sentences.drop(focusIndex + 1), Modifier.heightIn(max = contextLimit))
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().testTag("learning-module-paper")) {
        if (multi && focusIndex > 0) {
            FamiliarContext(sentences.take(focusIndex), Modifier.heightIn(max = contextLimit))
            HorizontalDivider(color = FamiliarRule)
        }
        Row(Modifier.fillMaxWidth().weight(1f).testTag("learning-page-workspace")) {
            illustration(Modifier.width(artworkWidth).fillMaxHeight().familiarDivider())
            Spacer(Modifier.width(gap))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), content = content)
        }
        if (multi && focusIndex < sentences.lastIndex) {
            HorizontalDivider(color = FamiliarRule)
            FamiliarContext(sentences.drop(focusIndex + 1), Modifier.heightIn(max = contextLimit))
        }
    }
}

@Composable
private fun FamiliarContext(sentences: List<FixedLearningSentence>, modifier: Modifier) {
    key(sentences.first().sentenceId) {
        Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            sentences.forEach { sentence ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(sentence.textEn.normalizedEnglishTypography(),
                        Modifier.weight(.59f).testTag("learning-english-${sentence.sentenceId}"),
                        color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
                        fontSize = 14.sp, lineHeight = 19.sp)
                    Text(sentence.textZh, Modifier.weight(.41f).testTag("learning-chinese-${sentence.sentenceId}"),
                        color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
                        fontSize = 14.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}
