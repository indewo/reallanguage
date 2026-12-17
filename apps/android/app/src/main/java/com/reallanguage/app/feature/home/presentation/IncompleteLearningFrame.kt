package com.reallanguage.app.feature.home.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.reallanguage.app.R
import com.reallanguage.app.feature.learning.presentation.FamiliarIllustratedContent
import com.reallanguage.app.feature.learning.presentation.StudyIllustration
import com.reallanguage.app.feature.learning.presentation.StudySheet

@Composable
internal fun IncompleteLearningFrame(
    count: Int?,
    onBack: () -> Unit,
    footer: (@Composable RowScope.() -> Unit)?,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    StudySheet("未完成学习", onBack, footer = footer) {
        FamiliarIllustratedContent(illustration = { modifier ->
            StudyIllustration(
                R.drawable.rl_incomplete_learning_book_collage_v2,
                if (count == null) "数量待确认" else "进行中",
                modifier.testTag("incomplete-learning-artwork"),
                count = count?.toString(),
                labelModifier = Modifier.testTag("incomplete-book-statistics"),
                imageModifier = Modifier.testTag("incomplete-learning-book-image"),
            )
        }) {
            Box(Modifier.fillMaxSize().testTag("incomplete-learning-content")) {
                this@FamiliarIllustratedContent.content()
            }
        }
    }
}
