package com.reallanguage.app.feature.learning.presentation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.activity.ComponentActivity
import android.content.pm.ActivityInfo
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.domain.SpeakingEvaluationDecision
import com.reallanguage.app.feature.learning.domain.ReadingFeedbackAspect
import com.reallanguage.app.feature.learning.domain.ReadingFeedbackDetail
import com.reallanguage.app.feature.learning.domain.ReadingFeedbackEvidence
import org.junit.Rule
import org.junit.Test
import org.junit.Before

class FullSentenceSpeakingScreenTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()
    @Before fun focusedLearningWindow() { composeRule.activityRule.scenario.onActivity {
        it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        configureFocusedLearningWindow(it.window)
    }
        composeRule.waitUntil(5_000) {
            composeRule.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
    }

    @Test fun pendingTechnicalRetryLocksEvidenceAndDispatchesOnlyRetry() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("retry-chapter", 1, listOf(
                FixedLearningSentence("retry-focus", "Today is a wonderful day.", "今天是美好的一天。", true),
            )),
            currentFocusSentenceId = "retry-focus",
            attemptIndex = 2,
            technicalRetryPending = true,
            answerPlaybackFailed = true,
            captureFailed = true,
        )
        var exitRequests = 0
        composeRule.setContent { RlTheme { RlPaperBackground {
            CompositionLocalProvider(LocalLearningExitAction provides { exitRequests += 1 }) {
                FullSentenceSpeakingScreen(state, actions::add)
            }
        } } }
        val heading = composeRule.onNodeWithTag("learning-page-heading")
            .fetchSemanticsNode().boundsInRoot
        val exit = composeRule.onNodeWithTag("learning-header-exit").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("Exit must be contained by the shared heading, not float over the page: heading=$heading exit=$exit",
            exit.left >= heading.left && exit.right <= heading.right && exit.top >= heading.top && exit.bottom <= heading.bottom)
        composeRule.onNodeWithTag("learning-header-exit").performClick()
        org.junit.Assert.assertEquals(1, exitRequests)
        assertNoPlayback()
        composeRule.onNodeWithText(composeRule.activity.getString(com.reallanguage.app.R.string.full_sentence_speaking_answer_failed)).assertDoesNotExist()
        composeRule.onNodeWithText(composeRule.activity.getString(com.reallanguage.app.R.string.learning_audio_retry_pending)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("查看英文译文").assertDoesNotExist()
        composeRule.onAllNodesWithText("本次无法形成有效判断，请重试。").assertCountEquals(0)
        captureRetryFixtureIfRequested()
        composeRule.onNodeWithText("重试").assertIsDisplayed().assertIsEnabled().performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.RetryRequested), actions)
    }

    @Test fun singleRoundWarnsBeforeListeningAndTrainingStillPlaysDirectly() {
        val state = androidx.compose.runtime.mutableStateOf(FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("c1", 1, listOf(
                FixedLearningSentence("s1", "Are you ready?", "准备好了吗？", true),
            )),
            currentFocusSentenceId = "s1", attemptIndex = 4, plannedRounds = 1,
        ))
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        composeRule.setContent { RlTheme { FullSentenceSpeakingScreen(state.value, actions::add) } }
        composeRule.onNodeWithTag("full-sentence-listen").performClick()
        composeRule.onNodeWithText("先自己试试").assertIsDisplayed().performClick()
        composeRule.runOnIdle { org.junit.Assert.assertTrue(actions.isEmpty()) }
        composeRule.onNodeWithTag("full-sentence-listen").performClick()
        composeRule.onNode(hasText("听原句") and hasAnyAncestor(isDialog())).assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.AnswerAudioRequested), actions)
            state.value = state.value.copy(attemptIndex = 0, plannedRounds = 5)
        }
        composeRule.onNodeWithTag("full-sentence-listen").performClick()
        composeRule.onNodeWithText("要听原句吗？").assertDoesNotExist()
        composeRule.runOnIdle {
            org.junit.Assert.assertEquals(List(2) { FullSentenceSpeakingAction.AnswerAudioRequested }, actions)
            state.value = state.value.copy(attemptIndex = 4, answerPlaybackActive = true)
        }
        composeRule.onNodeWithText("停止播放").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("要听原句吗？").assertDoesNotExist()
        composeRule.runOnIdle {
            org.junit.Assert.assertEquals(FullSentenceSpeakingAction.StopAnswerAudio, actions.last())
        }
    }

    @Test fun recordingNeverOffersPlaybackOrPaidRegenerationAfterAnAudioFailure() {
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("c1", 1, listOf(
                FixedLearningSentence("s1", "Are you ready?", "准备好了吗？", true),
            )),
            currentFocusSentenceId = "s1", attemptIndex = 4, plannedRounds = 1,
            recording = true, answerPlaybackFailed = true,
        )
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        composeRule.setContent { RlTheme { FullSentenceSpeakingScreen(state, actions::add) } }
        assertNoPlayback()
        composeRule.onNodeWithText(composeRule.activity.getString(com.reallanguage.app.R.string.full_sentence_speaking_answer_failed)).assertDoesNotExist()
        composeRule.onNodeWithText("录完了").assertIsEnabled().performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.FinishedRequested), actions)
    }

    @Test fun readingAttemptAndCountAreCenteredTogetherBesidesThePrompt() {
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("c1", 1, listOf(
                FixedLearningSentence("s1", "Today is a wonderful day.", "今天是美好的一天。", true),
            )),
            currentFocusSentenceId = "s1",
            attemptIndex = 2,
        )
        composeRule.setContent { RlTheme { RlPaperBackground { FullSentenceSpeakingScreen(state) {} } } }
        val badge = composeRule.onNode(fullSpeakingAttempt("英文朗读", 3), useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val mode = composeRule.onNodeWithText("英文朗读").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val round = composeRule.onNodeWithText("3 / 5").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val target = composeRule.onNodeWithText("Today is a wonderful day.").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        check(mode.right <= round.left || mode.bottom <= round.top)
        check(badge.right <= target.left && mode.top >= badge.top && round.bottom <= badge.bottom)
        val labelCenter = (minOf(mode.left, round.left) + maxOf(mode.right, round.right)) / 2f
        org.junit.Assert.assertEquals("Mode and round must be centered under the illustration", badge.center.x, labelCenter, badge.width * .05f)
    }

    @Test fun bilingualAttemptShowsExplicitEvidenceBoundAiFeedbackInsteadOfAnUnlabelledParagraph() {
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("c1", 1, listOf(
                FixedLearningSentence("s1", "Today is a wonderful day.", "今天是美好的一天。", true),
            )),
            currentFocusSentenceId = "s1",
            attemptIndex = 0,
            feedbackZh = "整句内容完整，表达清楚。",
            feedbackConfidence = .88,
            feedbackDetails = listOf(
                ReadingFeedbackDetail(ReadingFeedbackAspect.WORD_OR_PHRASE, "wonderful day", "短语中的词音都可以辨认。", "保持两个词连贯。", ReadingFeedbackEvidence.AUDIO),
                ReadingFeedbackDetail(ReadingFeedbackAspect.RHYTHM, null, "句末停顿自然。", "继续按一个完整意群朗读。", ReadingFeedbackEvidence.AUDIO),
                ReadingFeedbackDetail(ReadingFeedbackAspect.COMPLETENESS, null, "识别文本覆盖当前重点句。", "保持整句完整。", ReadingFeedbackEvidence.TRANSCRIPT),
            ),
        )
        composeRule.setContent { RlTheme { RlPaperBackground { FullSentenceSpeakingScreen(state) {} } } }
        composeRule.onNodeWithTag("full-sentence-ai-feedback").assertIsDisplayed()
        composeRule.onNodeWithText("整句内容完整，表达清楚。").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("AI 反馈置信度：较高 · 仅供本轮练习参考").assertDoesNotExist()
        composeRule.onNodeWithText("词/短语").assertDoesNotExist()
        composeRule.onNodeWithTag("reading-feedback-details-toggle").performScrollTo().performClick()
        listOf("词/短语", "节奏", "完整度", "“wonderful day”  ").forEach { text ->
            composeRule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNode(fullSpeakingAttempt("中英跟读", 1), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Today is a wonderful day.").performScrollTo().assertIsDisplayed()
        captureAiFeedbackFixtureIfRequested()
    }

    @Test fun completedPracticeWithUncertainRecognitionKeepsContinueVisibleBelowLongContext() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("practice", 1, listOf(
                FixedLearningSentence("s1", "The online meeting started,", "线上会议开始了，", true),
                FixedLearningSentence("s2", "and I opened the shared screen to display the quarterly sales data spreadsheet I'd just finished organizing.", "然后我打开共享屏幕，展示刚整理好的季度销售数据表格。", false),
            )), currentFocusSentenceId = "s1", attemptIndex = 0,
            feedbackZh = "未识别出完整内容，请核对本次识别。", feedbackTranscript = "嗯。", trainingCanContinue = true,
        )
        composeRule.setContent { RlTheme { FullSentenceSpeakingScreen(state, actions::add) } }
        composeRule.onNodeWithText("继续").assertIsDisplayed().assertIsEnabled()
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        java.io.File(inst.targetContext.filesDir, "training-continue-visible.png").outputStream().use { output ->
            composeRule.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)
        }
        composeRule.onNodeWithText("继续").performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.ContinueTrainingRequested), actions)
    }

    @Test fun terminalAttemptLabelsNewRecordingExplicitlyInsteadOfPretendingTechnicalRetry() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = savedPassState(progressFailed = false).copy(finalDecision = null,
            evaluationReceived = false, transcriptReadyForConfirmation = false,
            technicalRetryBlocked = true, captureFailed = true)
        composeRule.setContent { RlTheme { RlPaperBackground { FullSentenceSpeakingScreen(state, actions::add) } } }
        composeRule.onNodeWithText(composeRule.activity.getString(com.reallanguage.app.R.string.full_sentence_speaking_retry_blocked))
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(state.transcript).assert(!hasSetTextAction())
        assertNoPlayback()
        composeRule.onNodeWithText("重新录音").assertIsDisplayed().assertIsEnabled().performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.StartRequested), actions)
    }

    @Test
    fun independentSceneUsesTheActualChapterAndNotTheSampleDiary() {
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("c1", 1, listOf(
                FixedLearningSentence("s0", "The train was late.", "火车晚点了。", false),
                FixedLearningSentence("s1", "I asked for help.", "我寻求了帮助。", true),
            )), currentFocusSentenceId = "s1", attemptIndex = 4,
        )
        composeRule.setContent { RlTheme { FullSentenceSpeakingScreen(state) {} } }
        composeRule.onNodeWithTag("full-sentence-scene").assertDoesNotExist()
        composeRule.onNodeWithText("我寻求了帮助。").assertIsDisplayed()
        composeRule.onNodeWithText("I asked for help.").assertDoesNotExist()
    }

    @Test
    fun retrySaveButtonDispatchesConfirmationAndNotAnotherRecording() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "I felt calm.", "我很平静。", true))),
            currentFocusSentenceId = "s1", attemptIndex = 4, transcript = "I felt calm.",
            transcriptReadyForConfirmation = true, evaluationReceived = true, decisionSaveFailed = true,
        )
        composeRule.setContent { RlTheme { FullSentenceSpeakingScreen(state, actions::add) } }
        composeRule.onNodeWithText("重试保存").assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.ConfirmTranscriptRequested), actions)
    }

    @Test
    fun savedPassWithProgressFailureOffersOnlyRetrySavingAndNeverStartsAnotherRecording() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = savedPassState(progressFailed = true)
        composeRule.setContent { RlTheme { RlPaperBackground {
            FullSentenceSpeakingScreen(state, actions::add)
        } } }
        composeRule.onNodeWithText("学习进度未能保存或恢复，请重试；不会重置已保存轮次。").assertIsDisplayed()
        composeRule.onNodeWithText(state.transcript).assertExists()
        assertNoPlayback()
        captureSavedPassProgressFixtureIfRequested()

        composeRule.onNodeWithText("重试保存").assertIsDisplayed().assertIsEnabled().performClick()

        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.RetryRequested), actions)
        composeRule.onNodeWithText(state.transcript).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun savedPassWithoutProgressFailureOffersContinueInsteadOfAnotherRecording() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = savedPassState(progressFailed = false)
        composeRule.setContent { RlTheme { RlPaperBackground {
            FullSentenceSpeakingScreen(state, actions::add)
        } } }

        composeRule.onNodeWithText("开始复述").assertDoesNotExist()
        composeRule.onNodeWithText("继续").assertIsDisplayed().assertIsEnabled().performClick()
        assertNoPlayback()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.ContinueAfterEvaluation), actions)
    }

    @Test
    fun confirmedReadOnlyTranscriptKeepsReadableInkWithoutUnlockingEditingOrPlayback() {
        assertReadOnlyTranscriptKeepsProtectedActions(savedPassState(progressFailed = false), "继续", primaryEnabled = true)
    }

    @Test
    fun submittingTranscriptKeepsReadableInkWithoutUnlockingEditingOrPlayback() {
        assertReadOnlyTranscriptKeepsProtectedActions(savedPassState(progressFailed = false).copy(
            finalDecision = null,
            evaluationReceived = false,
            submitting = true,
        ), "处理中")
    }

    @Test
    fun shortLargeFontScreenKeepsBothFooterLabelsInsideTheirButtons() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val retry = savedPassState(progressFailed = true)
        val state = androidx.compose.runtime.mutableStateOf(retry.copy(
            finalDecision = SpeakingEvaluationDecision.FAIL, progressFailed = false))
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(2f, 2f),
            ) { RlTheme { RlPaperBackground {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.requiredSize(640.dp, 360.dp)) {
                    FullSentenceSpeakingScreen(state.value, actions::add)
                }
            } } }
        }
        saveSpeakingSnapshot("20-large-font") { composeRule.onRoot().captureToImage().asAndroidBitmap() }
        listOf("暂不练习", "再练一次", "重试保存").forEach { label ->
            if (label == "重试保存") composeRule.runOnIdle { state.value = retry }
            val text = composeRule.onNodeWithText(label, useUnmergedTree = true)
            text.assertIsDisplayed()
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            text.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) {
                org.junit.Assert.assertTrue(it(layouts))
            }
            val layout = layouts.single()
            org.junit.Assert.assertEquals("Keep the entire button label together: $label", 1, layout.lineCount)
            val coordinates = text.fetchSemanticsNode().layoutInfo.coordinates
            val origin = coordinates.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
            val clip = coordinates.findRootCoordinates().localBoundingBoxOf(coordinates, clipBounds = true)
                .intersect(composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot)
            val glyphs = label.indices.map { layout.getBoundingBox(it).translate(origin) }
            org.junit.Assert.assertTrue("The entire footer label must remain inside the button: label=$label clip=$clip glyphs=$glyphs",
                glyphs.all { box -> box.top >= clip.top - 1f && box.bottom <= clip.bottom + 1f &&
                    box.left >= clip.left - 1f && box.right <= clip.right + 1f })
        }
        assertNoPlayback()
        composeRule.onNodeWithText("重试保存").assertIsEnabled().performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.RetryRequested), actions)
    }

    @Test
    fun longConfirmedTranscriptCanBeTouchScrolledToItsLastGlyphOnShortLargeFontScreen() {
        val transcript = "I walked to the library and found a quiet place to read. " +
            "I made careful notes about what I learned and checked them before going home. " +
            "The last line is still part of my confirmed answer."
        val state = savedPassState(progressFailed = true).copy(transcript = transcript)
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        var touchSlop = 0f
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(2f, 2f),
            ) { RlTheme { RlPaperBackground {
                touchSlop = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.requiredSize(640.dp, 360.dp)
                    .testTag("full-speaking-long-transcript-viewport")) {
                    FullSentenceSpeakingScreen(state, actions::add)
                }
            } } }
        }
        val input = composeRule.onNodeWithText(transcript)
        input.assert(!hasSetTextAction())
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        input.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) {
            org.junit.Assert.assertTrue(it(layouts))
        }
        val layout = layouts.single()
        org.junit.Assert.assertEquals(transcript, layout.layoutInput.text.text)
        org.junit.Assert.assertTrue("The fixture must genuinely wrap to multiple lines", layout.lineCount > 3)
        val paper = composeRule.onNodeWithTag("full-sentence-scroll")
        paper.assertIsDisplayed()
        fun position() = paper.fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value()
        var remainingTailDistance = Float.POSITIVE_INFINITY
        var readableTailSlack = 0f
        fun lastLineVisibility(): Pair<Boolean, String> {
            val fieldId = input.fetchSemanticsNode().id
            val field = composeRule.onNode(androidx.compose.ui.test.SemanticsMatcher("the same transcript's unmerged coordinates") {
                it.id == fieldId
            }, useUnmergedTree = true).fetchSemanticsNode()
            // The confirmed transcript is now a plain paragraph, without an editable field's padding.
            val coordinates = field.layoutInfo.coordinates
            check(coordinates.size.width == layout.size.width)
            val origin = coordinates.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
            val clip = coordinates.findRootCoordinates().localBoundingBoxOf(coordinates, clipBounds = true)
                .intersect(paper.fetchSemanticsNode().boundsInRoot)
            val line = layout.lineCount - 1
            val boxes = (layout.getLineStart(line) until layout.getLineEnd(line, visibleEnd = true))
                .filter { !transcript[it].isWhitespace() }.map { layout.getBoundingBox(it).translate(origin) }
            val usable = if (clip.width > 0f && clip.height > 0f) clip else paper.fetchSemanticsNode().boundsInRoot
            remainingTailDistance = (boxes.maxOfOrNull { it.bottom } ?: Float.POSITIVE_INFINITY) - usable.bottom
            readableTailSlack = (usable.height - (boxes.firstOrNull()?.height ?: usable.height)).coerceAtLeast(0f)
            val visible = boxes.isNotEmpty() && !layout.isLineEllipsized(line) &&
                layout.getLineEnd(line) == transcript.length && boxes.all { box ->
                    box.top >= clip.top - 1f && box.bottom <= clip.bottom + 1f &&
                        box.left >= clip.left - 1f && box.right <= clip.right + 1f
                }
            return visible to "lastLine=$line paragraph=${layout.size} origin=$origin clip=$clip glyphs=$boxes scroll=${position()}"
        }
        val initialPosition = position()
        var visibility = lastLineVisibility()
        var gestures = 0
        while (!visibility.first && gestures < 180) {
            val range = paper.fetchSemanticsNode().config[
                androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange]
            if (range.value() >= range.maxValue() - 1f) break
            // Move through distant content efficiently, then use small physical drags so the
            // last line cannot jump over a short viewport's narrow readable interval.
            paper.performTouchInput {
                val distance = (remainingTailDistance + readableTailSlack / 2f + touchSlop)
                    .coerceIn(touchSlop + 2f, height * .70f)
                swipe(androidx.compose.ui.geometry.Offset(centerX, height * .85f),
                    androidx.compose.ui.geometry.Offset(centerX, height * .85f - distance), durationMillis = 300)
            }
            composeRule.waitForIdle()
            gestures += 1
            visibility = lastLineVisibility()
        }
        captureLongTranscriptFixtureIfRequested()
        org.junit.Assert.assertTrue("The outer paper must respond to actual touch scrolling", gestures > 0 && position() > initialPosition)
        if (!visibility.first) {
            val range = paper.fetchSemanticsNode().config[
                androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange]
            org.junit.Assert.assertTrue("Gesture budget exhausted before a product verdict: gestures=$gestures value=${range.value()} max=${range.maxValue()} touchSlop=$touchSlop ${visibility.second}",
                range.value() >= range.maxValue() - 1f)
        }
        org.junit.Assert.assertTrue("The last line's actual glyph boxes must fit the clipped paper, not just exist in semantics: ${visibility.second}", visibility.first)
        input.assert(!hasSetTextAction())
        assertNoPlayback()
        val retry = composeRule.onNodeWithText("重试保存").assertIsDisplayed().assertIsEnabled()
        org.junit.Assert.assertTrue("The retry control must remain a usable touch target", retry.fetchSemanticsNode().boundsInRoot.height >= 72f)
        retry.performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.RetryRequested), actions)
    }

    @Test
    fun progressFailureIsVisibleAndLongFeedbackCanBeReadWithoutHidingActions() {
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "I felt calm.", "我很平静。", true))),
            currentFocusSentenceId = "s1", attemptIndex = 4, progressFailed = true,
            feedbackZh = "这是需要读完整的反馈。".repeat(80) + "反馈末尾",
        )
        composeRule.setContent { RlTheme { FullSentenceSpeakingScreen(state) {} } }
        composeRule.onNodeWithText("学习进度未能保存或恢复，请重试；不会重置已保存轮次。").assertIsDisplayed()
        composeRule.onNodeWithText(state.feedbackZh!!).performScrollTo()
        composeRule.onNodeWithText("开始复述").assertIsDisplayed()
    }

    @Test
    fun answerPlaybackIsDisabledWhileAnEvaluationIsBeingSubmitted() {
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "I felt calm.", "我很平静。", true))),
            currentFocusSentenceId = "s1", attemptIndex = 4, submitting = true,
        )
        composeRule.setContent { RlTheme { FullSentenceSpeakingScreen(state) {} } }
        assertNoPlayback()
    }

    @Test
    fun showsIndependentRetellingWorkspaceAndDispatchesFinish() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter(
                "c1",
                1,
                listOf(
                    FixedLearningSentence(
                        "s1",
                        "But in the end, I worked up the courage to explain my idea clearly.",
                        "但最后还是鼓起勇气把想法讲清楚了。",
                        true,
                    ),
                ),
            ),
            currentFocusSentenceId = "s1",
            attemptIndex = 4,
            recording = true,
            transcript = "But in the end, I worked up the courage to explain my idea clearly.",
        )

        composeRule.setContent { RlTheme { FullSentenceSpeakingScreen(state, actions::add) } }

        composeRule.onNodeWithTag("full-sentence-workspace").assertIsDisplayed()
        composeRule.onNodeWithTag("full-sentence-attempt").assertIsDisplayed()
        composeRule.onNodeWithTag("full-sentence-recording-status").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeRule.onNodeWithText("录完了").assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.FinishedRequested), actions)
    }

    private fun assertNoPlayback() {
        composeRule.onNodeWithTag("full-sentence-listen").assertDoesNotExist()
        composeRule.onNodeWithText("听原句").assertDoesNotExist()
        composeRule.onNodeWithText("重新生成示范发音（重新计费）").assertDoesNotExist()
    }

    private fun savedPassState(progressFailed: Boolean) = FullSentenceSpeakingUiState(
        chapter = FixedLearningChapter("screen-only-chapter", 1, listOf(
            FixedLearningSentence("context-before", "I was a little nervous during today's meeting.", "今天开会时，我本来有点紧张。", false),
            FixedLearningSentence("screen-only-focus", "But in the end, I worked up the courage to explain my idea clearly.", "但最后还是鼓起勇气把想法讲清楚了。", true),
            FixedLearningSentence("context-after", "My colleague nodded after listening.", "同事听完后点了点头。", false),
        )),
        currentFocusSentenceId = "screen-only-focus",
        attemptIndex = 4,
        transcript = "In the end, I worked up the courage to clearly explain my idea.",
        transcriptReadyForConfirmation = true,
        evaluationReceived = true,
        finalDecision = SpeakingEvaluationDecision.PASS,
        decisionSaveFailed = false,
        progressFailed = progressFailed,
    )

    private fun assertReadOnlyTranscriptKeepsProtectedActions(
        state: FullSentenceSpeakingUiState,
        primaryText: String,
        primaryEnabled: Boolean = false,
    ) {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        composeRule.setContent { RlTheme { RlPaperBackground {
            FullSentenceSpeakingScreen(state, actions::add)
        } } }
        val transcript = composeRule.onNodeWithText(state.transcript)
        transcript.performScrollTo().assertIsDisplayed().assert(!hasSetTextAction())
        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
        assertNoPlayback()
        val primary = composeRule.onNodeWithText(primaryText).assertIsDisplayed()
        if (primaryEnabled) primary.assertIsEnabled() else primary.assertIsNotEnabled().performClick()
        org.junit.Assert.assertTrue("Readability must not unlock transcript editing or audio playback", actions.isEmpty())
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        transcript.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) {
            org.junit.Assert.assertTrue(it(layouts))
        }
        val layout = layouts.single()
        org.junit.Assert.assertEquals(state.transcript, layout.layoutInput.text.text)
        val color = layout.layoutInput.style.color
        org.junit.Assert.assertTrue("Read-only transcript must retain an opaque text color, actual=$color",
            color == com.reallanguage.app.core.designsystem.RlColor.Ink ||
                color == com.reallanguage.app.core.designsystem.RlColor.Primary ||
                color == com.reallanguage.app.core.designsystem.RlColor.TextSecondary)
    }

    private fun captureLongTranscriptFixtureIfRequested() {
        val phase = androidx.test.platform.app.InstrumentationRegistry.getArguments()
            .getString("speakingLongTranscriptSnapshot") ?: return
        require(phase in setOf("before", "after"))
        val bitmap = composeRule.onNodeWithTag("full-speaking-long-transcript-viewport")
            .captureToImage().asAndroidBitmap()
        try {
            val folder = java.io.File(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .targetContext.getExternalFilesDir(null), "visual-qa")
            check(folder.isDirectory || folder.mkdirs())
            val output = java.io.File(folder, "27-speaking-long-transcript-$phase.png")
            check(output.canonicalFile.parentFile == folder.canonicalFile)
            output.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { bitmap.recycle() }
    }

    private fun captureRetryFixtureIfRequested() {
        val requested = androidx.test.platform.app.InstrumentationRegistry.getArguments()
            .getString("speakingRetrySnapshot") ?: return
        require(requested == "after")
        composeRule.waitForIdle()
        composeRule.onNode(fullSpeakingAttempt("英文朗读", 3), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Today is a wonderful day.").assertIsDisplayed()
        composeRule.onNodeWithTag("learning-header-exit").assertIsDisplayed()
        composeRule.onNodeWithText("重试").assertIsDisplayed()
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.waitForIdle(200, 5_000)
        val folder = java.io.File(instrumentation.targetContext.filesDir, "visual-qa")
        check(folder.isDirectory || folder.mkdirs())
        val output = java.io.File(folder, "full-speaking-retry-after.png")
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            output.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { bitmap.recycle() }
        if (androidx.test.platform.app.InstrumentationRegistry.getArguments()
                .getString("holdSpeakingRetrySnapshot") == "true") {
            android.os.SystemClock.sleep(15_000)
        }
    }

    private fun captureAiFeedbackFixtureIfRequested() {
        val requested = androidx.test.platform.app.InstrumentationRegistry.getArguments()
            .getString("aiFeedbackSnapshot") ?: return
        require(requested == "after")
        composeRule.waitForIdle()
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.waitForIdle(200, 5_000)
        val folder = java.io.File(instrumentation.targetContext.getExternalFilesDir(null), "visual-qa")
        check(folder.isDirectory || folder.mkdirs())
        val output = java.io.File(folder, "full-speaking-ai-feedback-after.png")
        val bitmap = composeRule.onRoot(useUnmergedTree = true).captureToImage().asAndroidBitmap()
        try {
            output.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
        android.os.SystemClock.sleep(15_000)
    }

    /** Rendered state fixture only: no recording, evaluation, saved result or credential is generated. */
    private fun captureSavedPassProgressFixtureIfRequested() {
        val phase = androidx.test.platform.app.InstrumentationRegistry.getArguments()
            .getString("speakingProgressSnapshot") ?: return
        require(phase in setOf("before", "after"))
        composeRule.waitForIdle()
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val transcript = savedPassState(progressFailed = true).transcript
        val error = "学习进度未能保存或恢复，请重试；不会重置已保存轮次。"
        val primaryMatcher = androidx.compose.ui.test.hasText("开始复述") or androidx.compose.ui.test.hasText("重试保存")
        fun visibleStateBounds(text: String): Pair<androidx.compose.ui.geometry.Rect, androidx.compose.ui.geometry.Rect> {
            composeRule.onNodeWithText(text).assertIsDisplayed()
            composeRule.onNode(primaryMatcher).assertIsDisplayed()
            composeRule.onNode(fullSpeakingAttempt("独立复述", 5), useUnmergedTree = true).assertIsDisplayed()
            return composeRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot to
                composeRule.onNode(primaryMatcher).fetchSemanticsNode().boundsInRoot
        }
        val view = java.util.concurrent.atomic.AtomicReference<android.view.View>()
        instrumentation.runOnMainSync {
            val activities = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
            check(activities.size == 1) { "A single active test window is required for this screenshot" }
            val activity = activities.single()
            check(activity is androidx.activity.ComponentActivity)
            view.set(activity.window.decorView)
        }
        fun capture(suffix: String, visibleText: String) {
            val beforeDraw = visibleStateBounds(visibleText)
            val drawn = java.util.concurrent.CountDownLatch(1)
            val listener = android.view.ViewTreeObserver.OnDrawListener { drawn.countDown() }
            instrumentation.runOnMainSync {
                view.get().viewTreeObserver.addOnDrawListener(listener)
                view.get().postInvalidateOnAnimation()
            }
            try {
                check(drawn.await(10, java.util.concurrent.TimeUnit.SECONDS)) { "The test window did not redraw" }
            } finally {
                instrumentation.runOnMainSync {
                    if (view.get().viewTreeObserver.isAlive) view.get().viewTreeObserver.removeOnDrawListener(listener)
                }
            }
            instrumentation.uiAutomation.waitForIdle(200, 5_000)
            org.junit.Assert.assertEquals("The local scroll position must not change while drawing", beforeDraw, visibleStateBounds(visibleText))
            val folder = java.io.File(instrumentation.targetContext.getExternalFilesDir(null), "visual-qa")
            check(folder.isDirectory || folder.mkdirs())
            val output = java.io.File(folder, "27-speaking-progress-$phase$suffix.png")
            check(output.canonicalFile.parentFile == folder.canonicalFile)
            val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            try {
                org.junit.Assert.assertEquals("The captured frame must retain its text and main-button positions", beforeDraw, visibleStateBounds(visibleText))
                output.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            } finally { bitmap.recycle() }
        }
        capture("", error)
        composeRule.onNodeWithText(transcript).performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()
        capture("-transcript", transcript)
    }
    @Test fun blankTranscriptCannotBeConfirmedAndOffersAnExplicitRerecordAction() {
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("layout-only", 1, listOf(
                FixedLearningSentence("s1", "Please share the timeline.", "请分享时间表。", true),
            )),
            currentFocusSentenceId = "s1", attemptIndex = 4,
            transcript = "", transcriptReadyForConfirmation = true,
        )
        composeRule.setContent { RlTheme { RlPaperBackground { FullSentenceSpeakingScreen(state, actions::add) } } }
        composeRule.onNodeWithText("确认并判断").assertIsNotEnabled()
        composeRule.onNodeWithTag("full-sentence-rerecord").performScrollTo()
            .assertIsDisplayed().assertIsEnabled().performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.RetryRequested), actions)
        composeRule.onAllNodesWithText("继续").assertCountEquals(0)
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.takeScreenshot()!!.let { bitmap ->
            java.io.File(instrumentation.targetContext.filesDir, "retelling-blank-rerecord.png").outputStream().use {
                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
            bitmap.recycle()
        }
    }

    @Test fun failedRetellingKeepsLongFeedbackReadableAndStopActionReachable() {
        val feedback = "这次表达尚未完整覆盖关键意思。请注意说明下一阶段的时间表，并补充关键里程碑和交付成果；可以先整理表达，再重新尝试。"
        val actions = mutableListOf<FullSentenceSpeakingAction>()
        val state = FullSentenceSpeakingUiState(
            FixedLearningChapter("layout-only", 1, listOf(FixedLearningSentence("s1", "Please share the timeline.", "请分享时间表。", true))),
            "s1", attemptIndex = 4, feedbackZh = feedback,
            finalDecision = SpeakingEvaluationDecision.FAIL, evaluationReceived = true)
        composeRule.setContent { RlTheme { RlPaperBackground { FullSentenceSpeakingScreen(state, actions::add) } } }
        composeRule.onNodeWithText(feedback).performScrollTo().assertIsDisplayed()
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        composeRule.onNodeWithText(feedback).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { check(it(layouts)) }
        check(!layouts.single().hasVisualOverflow)
        check(layouts.single().getLineEnd(0) >= 8) { "Feedback must not collapse into one-character columns" }
        composeRule.onNodeWithText("暂不练习").assertIsDisplayed().assertIsEnabled()
        val stopBounds = composeRule.onNodeWithText("暂不练习").fetchSemanticsNode().boundsInRoot
        assertNoPlayback()
        val retryBounds = composeRule.onNodeWithText(composeRule.activity.getString(com.reallanguage.app.R.string.full_sentence_speaking_retry)).fetchSemanticsNode().boundsInRoot
        check(kotlin.math.abs(stopBounds.center.y - retryBounds.center.y) < 3f)
        check(stopBounds.right < retryBounds.left)
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        inst.uiAutomation.takeScreenshot()!!.let { bitmap ->
            java.io.File(inst.targetContext.filesDir, "retelling-failure-stop.png").outputStream().use {
                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
            bitmap.recycle()
        }
        composeRule.onNodeWithText("暂不练习").performClick()
        org.junit.Assert.assertEquals(listOf(FullSentenceSpeakingAction.StopPractisingRequested), actions)
    }
}
