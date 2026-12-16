package com.reallanguage.app.feature.learning.presentation

import androidx.lifecycle.ViewModelStore
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.LearningProgressStore
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.domain.FullSentenceSpeakingRepository
import com.reallanguage.app.feature.learning.domain.ReadingFeedback
import com.reallanguage.app.feature.learning.domain.ReadingFeedbackAction
import com.reallanguage.app.feature.learning.domain.ReadingFeedbackResult
import com.reallanguage.app.feature.learning.domain.SpeakingEvaluationCandidate
import com.reallanguage.app.feature.learning.domain.SpeakingEvaluationDecision
import com.reallanguage.app.feature.learning.domain.SpeakingEvaluationResult
import com.reallanguage.app.feature.learning.domain.SpeakingDecisionSaveResult
import com.reallanguage.app.feature.learning.domain.SpeakingTrainingMode
import com.reallanguage.app.feature.learning.domain.SpeakingTranscription
import com.reallanguage.app.feature.learning.domain.SpeakingTranscriptionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FullSentenceSpeakingViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val chapter = FixedLearningChapter(
        "c1", 1,
        listOf(FixedLearningSentence("s1", "I expressed myself clearly.", "我清楚地表达了自己。", true)),
    )

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun translationIsOptionalOnlyAtTheIndependentPromptAndAfterAnUnsuccessfulAttempt() = runTest(dispatcher) {
        for (count in 1..5) {
            val model = FullSentenceSpeakingViewModel(chapter, "s1", FakeRepository(), plannedRounds = count)
            repeat(count - 1) {
                assertFalse(model.uiState.value.canToggleTranslation)
                model.onAction(FullSentenceSpeakingAction.TranslationToggled)
                assertFalse(model.uiState.value.assisted)
                model.onAction(FullSentenceSpeakingAction.SkipTrainingRequested)
            }
            assertTrue(model.uiState.value.canToggleTranslation)
            assertFalse(model.uiState.value.showEnglish)
            model.onAction(FullSentenceSpeakingAction.StartRequested)
            model.onAction(FullSentenceSpeakingAction.TranslationToggled)
            assertFalse(model.uiState.value.assisted)
            model.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            model.onAction(FullSentenceSpeakingAction.TranslationToggled)
            assertFalse(model.uiState.value.showEnglish)
            model.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
            advanceUntilIdle()
            assertEquals(SpeakingEvaluationDecision.PASS, model.uiState.value.finalDecision)
            assertTrue(model.uiState.value.showEnglish)
            assertFalse(model.uiState.value.canToggleTranslation)
            assertFalse(model.uiState.value.assisted)
        }
    }

    @Test fun collapsingTheTranslationAndRerecordingOnlyComparesTheConfirmedDraftLocally() = runTest(dispatcher) {
        val repository = FakeRepository()
        val vm = FullSentenceSpeakingViewModel(chapter, "s1", repository, plannedRounds = 1)
        vm.onAction(FullSentenceSpeakingAction.TranslationToggled)
        assertTrue(vm.uiState.value.showEnglish)
        vm.onAction(FullSentenceSpeakingAction.TranslationToggled)
        assertFalse(vm.uiState.value.showEnglish)
        assertTrue(vm.uiState.value.translationViewed)
        assertFalse(vm.uiState.value.answerAudioPlayed)
        repeat(2) { attempt ->
            assertTrue(vm.uiState.value.assisted)
            vm.onAction(FullSentenceSpeakingAction.StartRequested)
            vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            vm.onAction(FullSentenceSpeakingAction.TranscriptChanged("  "))
            vm.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
            assertTrue(vm.uiState.value.transcriptReadyForConfirmation)
            assertFalse(vm.uiState.value.practiceCompared)
            val edited = "My wording $attempt."
            vm.onAction(FullSentenceSpeakingAction.TranscriptChanged(" $edited "))
            vm.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
            advanceUntilIdle()
            vm.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
            vm.onAction(FullSentenceSpeakingAction.TranscriptChanged("late edit"))
            vm.onAction(FullSentenceSpeakingAction.StartRequested)
            assertTrue(vm.uiState.value.practiceCompared)
            assertTrue(vm.uiState.value.showEnglish)
            assertFalse(vm.uiState.value.canPlayAnswer)
            assertFalse(vm.uiState.value.transcriptReadyForConfirmation)
            assertFalse(vm.uiState.value.canToggleTranslation)
            assertFalse(vm.uiState.value.recording)
            assertEquals(edited, vm.uiState.value.transcript)
            assertNull(vm.uiState.value.finalDecision)
            vm.onAction(FullSentenceSpeakingAction.RetryRequested)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.practiceCompared)
            assertFalse(vm.uiState.value.showEnglish)
        }
        assertEquals(0, repository.evaluations)
        assertTrue(repository.savedDecisions.isEmpty())
    }

    @Test fun failedRetellingShowsTheEditedMeaningAndExactWordsAcrossReentryUntilRetry() = runTest(dispatcher) {
        val meaning = "你能周五下午来接我吗？"
        val transcript = "Could you pick me up on Friday afternoon?"
        val candidate = passingCandidate.copy(decision = SpeakingEvaluationDecision.FAIL,
            feedbackZh = "原句说的是周五上午。", transcriptMeaningZh = meaning, transcriptErrorText = "afternoon")
        val repository = FakeRepository(candidate)
        val progress = MemoryProgress()
        fun reopen() = FullSentenceSpeakingViewModel(chapter, "s1", repository, progress, plannedRounds = 1)
        val model = reopen()
        advanceUntilIdle()
        model.onAction(FullSentenceSpeakingAction.StartRequested)
        model.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        model.onAction(FullSentenceSpeakingAction.TranscriptChanged("  $transcript  "))
        model.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        val restored = reopen()
        advanceUntilIdle()
        for (state in listOf(model.uiState.value, restored.uiState.value)) {
            assertEquals(SpeakingEvaluationDecision.FAIL, state.finalDecision)
            assertEquals(meaning, state.transcriptMeaningZh)
            assertEquals(transcript, state.transcript)
            assertEquals("afternoon", state.transcript.substring(requireNotNull(state.transcriptErrorRange)))
            assertFalse(state.showEnglish)
        }
        assertEquals(1, repository.evaluations)
        restored.onAction(FullSentenceSpeakingAction.RetryRequested)
        advanceUntilIdle()
        assertNull(restored.uiState.value.transcriptMeaningZh)
        assertNull(restored.uiState.value.transcriptErrorRange)
        assertFalse(progress.payload.orEmpty().containsKey("candidateTranscriptErrorText"))
    }

    @Test fun uncertainOrUnlocatableCoachingNeverInventsAnError() {
        val failure = passingCandidate.copy(decision = SpeakingEvaluationDecision.FAIL, transcriptErrorText = "seven",
            transcriptMeaningZh = "我七点到。")
        for (text in listOf("I'll arrive at six.", "Seven.", "seventeen", "seven-seven", "seven or seven?", "seven’s")) {
            val verified = failure.verifiedFor(text)
            assertNull(verified.transcriptErrorText)
            assertEquals(failure.transcriptMeaningZh, verified.transcriptMeaningZh)
        }
        val answer = "I'll arrive at seven."
        for (decision in listOf(SpeakingEvaluationDecision.INCONCLUSIVE, SpeakingEvaluationDecision.PASS)) {
            val verified = failure.copy(decision = decision).verifiedFor(answer)
            assertNull(verified.transcriptErrorText)
            assertNull(verified.transcriptMeaningZh)
        }
        assertNull(failure.copy(transcriptMeaningZh = "untranslated").verifiedFor(answer).transcriptMeaningZh)
        assertNull(failure.copy(transcriptMeaningZh = "错".repeat(2001)).verifiedFor(answer).transcriptMeaningZh)
        assertEquals("seven", failure.verifiedFor("seventeen then seven.").transcriptErrorText)
    }

    @Test fun revealingAfterFailureDoesNotRepeatEvaluationOrRecordAnotherFailure() = runTest(dispatcher) {
        val repository = FakeRepository(candidate = passingCandidate.copy(decision = SpeakingEvaluationDecision.FAIL))
        val model = atFinalAttempt(repository)
        model.onAction(FullSentenceSpeakingAction.StartRequested)
        model.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        model.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertTrue(model.uiState.value.canToggleTranslation)
        assertFalse(model.uiState.value.showEnglish)
        model.onAction(FullSentenceSpeakingAction.TranslationToggled)
        assertTrue(model.uiState.value.showEnglish)
        assertEquals(SpeakingEvaluationDecision.FAIL, model.uiState.value.finalDecision)
        model.onAction(FullSentenceSpeakingAction.RetryRequested)
        model.onAction(FullSentenceSpeakingAction.StartRequested)
        model.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        model.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertTrue(model.uiState.value.practiceCompared)
        assertEquals(1, repository.evaluations)
        assertEquals(listOf(SpeakingEvaluationDecision.FAIL), repository.savedDecisions)
    }

    @Test fun revealRequiresDurableProgressAndReentryRetainsAnAssistedComparison() = runTest(dispatcher) {
        val repository = FakeRepository()
        val store = MemoryProgress()
        fun reopen() = FullSentenceSpeakingViewModel(chapter, "s1", repository, store, plannedRounds = 1)
        val first = reopen()
        advanceUntilIdle()
        store.writable = false
        first.onAction(FullSentenceSpeakingAction.TranslationToggled)
        assertFalse(first.uiState.value.showEnglish)
        advanceUntilIdle()
        assertFalse(first.uiState.value.showEnglish)
        assertFalse(first.uiState.value.assisted)
        assertTrue(first.uiState.value.progressFailed)
        store.writable = true
        first.onAction(FullSentenceSpeakingAction.TranslationToggled)
        advanceUntilIdle()
        assertTrue(first.uiState.value.showEnglish)
        assertFalse(first.uiState.value.progressFailed)
        first.onAction(FullSentenceSpeakingAction.TranslationToggled)
        advanceUntilIdle()
        val second = reopen()
        advanceUntilIdle()
        assertTrue(second.uiState.value.assisted)
        assertFalse(second.uiState.value.answerAudioPlayed)
        assertFalse(second.uiState.value.showEnglish)
        second.onAction(FullSentenceSpeakingAction.StartRequested)
        second.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        second.onAction(FullSentenceSpeakingAction.TranscriptChanged("What I actually said."))
        second.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        val third = reopen()
        advanceUntilIdle()
        assertTrue(third.uiState.value.practiceCompared)
        assertTrue(third.uiState.value.showEnglish)
        assertFalse(third.uiState.value.needsNewRecording)
        assertEquals("What I actually said.", third.uiState.value.transcript)
        assertNull(third.uiState.value.finalDecision)
        assertEquals(0, repository.evaluations)
    }

    @Test fun answerPlaybackAffectsOnlyAnEligibleIndependentRound() = runTest(dispatcher) {
        for (count in 1..5) {
            val model = FullSentenceSpeakingViewModel(chapter, "s1", FakeRepository(), plannedRounds = count)
            repeat(count - 1) {
                model.onAction(FullSentenceSpeakingAction.AnswerAudioRequested)
                assertFalse(model.uiState.value.answerAudioPlayed)
                model.onAction(FullSentenceSpeakingAction.SkipTrainingRequested)
            }
            assertTrue(model.uiState.value.isIndependentRetelling)
            assertTrue(model.uiState.value.canPlayAnswer)
            model.onAction(FullSentenceSpeakingAction.StartRequested)
            assertTrue(model.uiState.value.recording)
            assertFalse(model.uiState.value.canPlayAnswer)
            model.onAction(FullSentenceSpeakingAction.AnswerAudioRequested)
            assertFalse(model.uiState.value.answerAudioPlayed)
            model.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            assertTrue(model.uiState.value.canPlayAnswer)
            model.onAction(FullSentenceSpeakingAction.AnswerAudioRequested)
            assertTrue(model.uiState.value.answerAudioPlayed)
            model.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
            advanceUntilIdle()
            assertFalse(model.uiState.value.canPlayAnswer)
            assertEquals(SpeakingEvaluationDecision.FAIL, model.uiState.value.finalDecision)
        }
    }

    @Test fun shortenedPlanKeepsItsLastRoundIndependent() = runTest(dispatcher) {
        val repository = FakeRepository()
        val model = FullSentenceSpeakingViewModel(chapter, "s1", repository, plannedRounds = 4)
        repeat(3) { index ->
            assertEquals(index, model.uiState.value.currentRoundIndex)
            model.onAction(FullSentenceSpeakingAction.StartRequested)
            model.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            model.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
            advanceUntilIdle()
        }
        val finalRound = model.uiState.value
        assertTrue(finalRound.isIndependentRetelling)
        assertFalse(finalRound.showEnglish)
        assertEquals(3, finalRound.currentRoundIndex)
        assertEquals(4, finalRound.attemptIndex)
        assertEquals(
            listOf(SpeakingTrainingMode.BILINGUAL_FOLLOW, SpeakingTrainingMode.BILINGUAL_FOLLOW, SpeakingTrainingMode.ENGLISH_READING),
            repository.trainingModes,
        )
    }

    @Test fun assessmentOnlyPlanWritesTheAuthorizedRoundBeforeOpeningTheRecoveryJournal() = runTest(dispatcher) {
        val store = MemoryProgress()
        var restoredRound: Int? = null
        val repository = object : FullSentenceSpeakingRepository by FakeRepository() {
            override val requiresAttemptRecovery = true
            override suspend fun restoreAttempt(sentenceId: String, attemptIndex: Int): com.reallanguage.app.feature.learning.domain.FullSpeakingRecovery {
                assertEquals(attemptIndex.toString(), store.payload?.get("attemptIndex"))
                restoredRound = attemptIndex
                return com.reallanguage.app.feature.learning.domain.FullSpeakingRecovery.None
            }
        }
        val model = FullSentenceSpeakingViewModel(chapter, "s1", repository, store, plannedRounds = 1)
        advanceUntilIdle()
        assertEquals(4, restoredRound)
        assertTrue(model.uiState.value.isIndependentRetelling)
        assertFalse(model.uiState.value.progressFailed)
        assertEquals(0, model.uiState.value.currentRoundIndex)
    }

    @Test fun recognitionAdviceCannotBlockAnyOfTheFourPracticeRoundsOrPassTheFinalAssessment() = runTest(dispatcher) {
        val repository = FakeRepository(trainingAction = ReadingFeedbackAction.REPEAT_FOR_CLARITY, trainingTranscript = "嗯。")
        val model = createViewModel(repository)
        repeat(4) { round ->
            model.onAction(FullSentenceSpeakingAction.StartRequested)
            model.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            assertTrue("Practice round $round must offer continue after receiving feedback", model.uiState.value.trainingCanContinue)
            assertNull(model.uiState.value.finalDecision)
            model.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
            advanceUntilIdle()
            assertEquals(round + 1, model.uiState.value.attemptIndex)
        }
        assertTrue(model.uiState.value.isIndependentRetelling)
        assertFalse(model.uiState.value.trainingCanContinue)
        assertNull(model.uiState.value.finalDecision)
        assertTrue(repository.savedDecisions.isEmpty())
    }

    @Test fun trainingExceptionReleasesControlsWithoutAdvancingRound() = runTest(dispatcher) {
        val repository = FakeRepository(throwTraining = true)
        val model = FullSentenceSpeakingViewModel(chapter, "s1", repository)
        model.onAction(FullSentenceSpeakingAction.StartRequested)
        model.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        assertFalse(model.uiState.value.submitting)
        assertTrue(model.uiState.value.captureFailed)
        assertFalse(model.uiState.value.trainingCanContinue)
        assertEquals(0, model.uiState.value.attemptIndex)
        assertTrue(repository.savedDecisions.isEmpty())
    }

    @Test fun restoredPracticeAdviceOffersContinueWithoutReplayingAudioOrChargingAgain() = runTest(dispatcher) {
        val delegate = FakeRepository(throwTraining = true)
        val repository = object : FullSentenceSpeakingRepository by delegate {
            override val requiresAttemptRecovery = true
            override suspend fun restoreAttempt(sentenceId: String, attemptIndex: Int) =
                if (attemptIndex == 0) com.reallanguage.app.feature.learning.domain.FullSpeakingRecovery.TrainingReady(
                    ReadingFeedback("未识别出完整内容，请核对。", ReadingFeedbackAction.REPEAT_FOR_CLARITY, transcript = "嗯。"),
                ) else com.reallanguage.app.feature.learning.domain.FullSpeakingRecovery.None
        }
        val model = FullSentenceSpeakingViewModel(chapter, "s1", repository, MemoryProgress())
        advanceUntilIdle()
        assertTrue(model.uiState.value.trainingCanContinue)
        assertEquals("嗯。", model.uiState.value.feedbackTranscript)
        model.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
        advanceUntilIdle()
        assertEquals(1, model.uiState.value.attemptIndex)
        assertFalse(model.uiState.value.trainingCanContinue)
        assertTrue(delegate.trainingModes.isEmpty())
        assertTrue(delegate.savedDecisions.isEmpty())
    }

    @Test fun recognizedTrainingWordsRemainDistinctFromSummaryAndClearForTheNextRound() = runTest(dispatcher) {
        val repository = FakeRepository(trainingTranscript = "future university life")
        val model = createViewModel(repository)
        model.onAction(FullSentenceSpeakingAction.StartRequested)
        model.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        assertEquals("future university life", model.uiState.value.feedbackTranscript)
        assertEquals("请留意关键音和节奏。", model.uiState.value.feedbackZh)
        model.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
        advanceUntilIdle()
        assertNull(model.uiState.value.feedbackTranscript)
        assertEquals(1, model.uiState.value.attemptIndex)
        assertTrue(repository.savedDecisions.isEmpty())
    }

    @Test fun transcriptionExceptionReleasesControlsWithoutInventingTranscript() = runTest(dispatcher) {
        val repository = FakeRepository(throwTranscription = true)
        val model = atFinalAttempt(repository)
        model.onAction(FullSentenceSpeakingAction.StartRequested)
        model.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        assertFalse(model.uiState.value.submitting)
        assertTrue(model.uiState.value.captureFailed)
        assertFalse(model.uiState.value.transcriptReadyForConfirmation)
        assertEquals("", model.uiState.value.transcript)
        assertEquals(0, repository.evaluations)
    }

    @Test fun decisionSaveExceptionRetainsCandidateAndRetriesSaveWithoutNewEvaluation() = runTest(dispatcher) {
        val repository = FakeRepository(throwSave = true)
        val model = atFinalAttempt(repository)
        model.onAction(FullSentenceSpeakingAction.StartRequested)
        model.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        model.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertFalse(model.uiState.value.submitting)
        assertTrue(model.uiState.value.decisionSaveFailed)
        assertNull(model.uiState.value.finalDecision)
        assertEquals("recognized transcript", model.uiState.value.transcript)
        repository.throwSave = false
        model.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(1, repository.evaluations)
        assertEquals(SpeakingEvaluationDecision.PASS, model.uiState.value.finalDecision)
    }

    @Test fun evaluationExceptionKeepsRecognizedTextAndDoesNotSavePass() = runTest(dispatcher) {
        val repository = FakeRepository(throwEvaluation = true)
        val model = atFinalAttempt(repository)
        model.onAction(FullSentenceSpeakingAction.StartRequested)
        model.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        model.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertFalse(model.uiState.value.submitting)
        assertTrue(model.uiState.value.captureFailed)
        assertEquals("recognized transcript", model.uiState.value.transcript)
        assertTrue(model.uiState.value.needsNewRecording)
        assertNull(model.uiState.value.finalDecision)
        assertTrue(repository.savedDecisions.isEmpty())
        assertEquals(1, repository.evaluations)
    }

    @Test
    fun failedEvaluationRequiresNewAudioInsteadOfConfirmingAConsumedRecordingForever() = runTest(dispatcher) {
        val repository = FakeRepository(evaluationFails = true)
        val viewModel = atFinalAttempt(repository)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.needsNewRecording)
        assertFalse(viewModel.uiState.value.transcriptReadyForConfirmation)
        assertEquals("recognized transcript", viewModel.uiState.value.transcript)
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(1, repository.evaluations)
        assertTrue(repository.savedDecisions.isEmpty())
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        assertTrue(viewModel.uiState.value.recording)
    }

    @Test
    fun restoresTrainingRoundAndHeardAnswerWithoutRepeatingFeedback() = runTest(dispatcher) {
        val store = MemoryProgress()
        val repository = FakeRepository()
        val vm = FullSentenceSpeakingViewModel(chapter, "s1", repository, store)
        advanceUntilIdle()
        repeat(4) {
            vm.onAction(FullSentenceSpeakingAction.StartRequested)
            vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            vm.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
            advanceUntilIdle()
        }
        vm.onAction(FullSentenceSpeakingAction.AnswerAudioRequested)
        advanceUntilIdle()
        val restoredRepository = FakeRepository()
        val restored = FullSentenceSpeakingViewModel(chapter, "s1", restoredRepository, store)
        advanceUntilIdle()
        assertEquals(4, restored.uiState.value.attemptIndex)
        assertTrue(restored.uiState.value.answerAudioPlayed)
        assertEquals(0, restoredRepository.trainingModes.size)
    }

    @Test
    fun restoresPendingEvaluationAndRetriesOnlyTheLocalSave() = runTest(dispatcher) {
        val store = MemoryProgress()
        val repository = FakeRepository(saveResult = SpeakingDecisionSaveResult.Failed)
        val vm = FullSentenceSpeakingViewModel(chapter, "s1", repository, store)
        advanceUntilIdle()
        repeat(4) {
            vm.onAction(FullSentenceSpeakingAction.StartRequested)
            vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            vm.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
            advanceUntilIdle()
        }
        vm.onAction(FullSentenceSpeakingAction.StartRequested)
        vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        vm.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        val nextRepository = FakeRepository()
        val restored = FullSentenceSpeakingViewModel(chapter, "s1", nextRepository, store)
        advanceUntilIdle()
        restored.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(0, nextRepository.evaluations)
        assertEquals(listOf(SpeakingEvaluationDecision.PASS), nextRepository.savedDecisions)
    }

    @Test
    fun failedProgressWriteDoesNotConfirmTheNextRound() = runTest(dispatcher) {
        val store = MemoryProgress()
        val vm = FullSentenceSpeakingViewModel(chapter, "s1", FakeRepository(), store)
        advanceUntilIdle()
        vm.onAction(FullSentenceSpeakingAction.StartRequested)
        vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        store.writable = false
        vm.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.attemptIndex)
        assertTrue(vm.uiState.value.progressFailed)
        store.writable = true
        vm.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.attemptIndex)
    }

    @Test
    fun queuedAutoSaveCannotRevertAnAcknowledgedTrainingRoundBeforeCatchingUp() = runTest(dispatcher) {
        // A Main.immediate mutex waiter can resume inside unlock, before the
        // transition's caller publishes its next UI state. Both I/O gates are real
        // suspension points; no private state/reflection or artificial thread is used.
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = GatedNextRoundProgress()
        val repository = FakeRepository()
        val models = ViewModelStore()
        try {
            val vm = FullSentenceSpeakingViewModel(chapter, "s1", repository, store)
                .also { models.put("queued-round", it) }
            assertTrue("The initial ordinary auto-save must really own the save mutex", store.firstWriteStarted.isCompleted)
            assertFalse(vm.uiState.value.submitting)
            vm.onAction(FullSentenceSpeakingAction.StartRequested)
            vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.trainingCanContinue)
            assertEquals(listOf(SpeakingTrainingMode.BILINGUAL_FOLLOW), repository.trainingModes)

            // The collector is still saving the initial state. The latest training
            // feedback remains queued while the explicit next-round save waits.
            vm.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
            assertTrue(vm.uiState.value.submitting)
            store.releaseFirstWrite.complete(Unit)
            advanceUntilIdle()
            assertTrue("Next-round persistence must acquire the lock before the queued feedback auto-save", store.transitionWriteStarted.isCompleted)
            val transition = store.transitionWriteStarted.await()
            assertEquals("1", transition["attemptIndex"])
            assertEquals("false", transition["trainingCanContinue"])

            store.releaseTransitionWrite.complete(Unit)
            advanceUntilIdle()
            val committedIndex = store.committed.indexOf(transition)
            assertTrue("The next round must actually be committed, not skipped", committedIndex >= 0)
            val laterWrites = store.committed.drop(committedIndex + 1)
            assertTrue("An acknowledged round cannot be replaced by the previous round, even transiently: $laterWrites",
                laterWrites.all { it["attemptIndex"] == "1" && it["trainingCanContinue"] == "false" })
            assertEquals(1, vm.uiState.value.attemptIndex)
            assertEquals("1", store.payload?.get("attemptIndex"))
            assertFalse(vm.uiState.value.progressFailed)
            assertEquals(1, repository.trainingModes.size)
            assertEquals(0, repository.evaluations)
            assertTrue(repository.savedDecisions.isEmpty())

            val freshRepository = FakeRepository()
            val restored = FullSentenceSpeakingViewModel(chapter, "s1", freshRepository, store)
                .also { models.put("restored-round", it) }
            advanceUntilIdle()
            assertEquals(1, restored.uiState.value.attemptIndex)
            assertFalse(restored.uiState.value.trainingCanContinue)
            assertTrue(freshRepository.trainingModes.isEmpty())
            assertEquals(0, freshRepository.evaluations)
            assertTrue(freshRepository.savedDecisions.isEmpty())
        } finally {
            store.releaseFirstWrite.complete(Unit)
            store.releaseTransitionWrite.complete(Unit)
            models.clear()
        }
    }

    @Test
    fun rapidFinishAndConfirmationDoNotDuplicatePaidRequests() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = createViewModel(repository)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        assertEquals(1, repository.trainingModes.size)
        val final = atFinalAttempt(repository)
        final.onAction(FullSentenceSpeakingAction.StartRequested)
        final.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        final.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        final.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        final.onAction(FullSentenceSpeakingAction.TranscriptChanged("late edit"))
        advanceUntilIdle()
        assertEquals(1, repository.evaluations)
        assertEquals("recognized transcript", final.uiState.value.transcript)
    }

    @Test
    fun savedPassCanRetryFailedCheckpointWithoutRepeatingEvaluationOrResultSave() = runTest(dispatcher) {
        val progress = MemoryProgress()
        val repository = FakeRepository()
        val vm = FullSentenceSpeakingViewModel(chapter, "s1", repository, progress)
        advanceUntilIdle()
        repeat(4) {
            vm.onAction(FullSentenceSpeakingAction.StartRequested)
            vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            vm.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
            advanceUntilIdle()
        }
        vm.onAction(FullSentenceSpeakingAction.StartRequested)
        vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        progress.rejectFinalDecision = true
        val next = backgroundScope.async(UnconfinedTestDispatcher(testScheduler)) { vm.effects.first() }
        vm.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(listOf(SpeakingEvaluationDecision.PASS), repository.savedDecisions)
        assertTrue(vm.uiState.value.progressFailed)
        assertEquals(SpeakingEvaluationDecision.PASS, vm.uiState.value.finalDecision)
        assertFalse(next.isCompleted)

        progress.rejectFinalDecision = false
        vm.onAction(FullSentenceSpeakingAction.RetryRequested)
        advanceUntilIdle()
        assertEquals("PASS", progress.payload?.get("finalDecision"))
        assertEquals(SpeakingEvaluationDecision.PASS, vm.uiState.value.finalDecision)
        assertFalse(vm.uiState.value.progressFailed)
        assertFalse("Saving must keep the result visible", next.isCompleted)
        vm.onAction(FullSentenceSpeakingAction.ContinueAfterEvaluation)
        advanceUntilIdle()
        assertTrue("Explicit continue delivers the saved completion", next.isCompleted)
        assertEquals(FullSentenceSpeakingEffect.OpenPatternSpeaking, next.await())
        assertEquals(1, repository.evaluations)
        assertEquals(listOf(SpeakingEvaluationDecision.PASS), repository.savedDecisions)
    }

    @Test
    fun repeatedCheckpointRetryRemainsBlockedUntilSavedThenEmitsOnlyOneCompletion() = runTest(dispatcher) {
        val progress = MemoryProgress()
        val repository = FakeRepository()
        val vm = FullSentenceSpeakingViewModel(chapter, "s1", repository, progress)
        advanceUntilIdle()
        repeat(4) {
            vm.onAction(FullSentenceSpeakingAction.StartRequested)
            vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            vm.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
            advanceUntilIdle()
        }
        vm.onAction(FullSentenceSpeakingAction.StartRequested)
        vm.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        progress.rejectFinalDecision = true
        val next = backgroundScope.async(UnconfinedTestDispatcher(testScheduler)) { vm.effects.first() }
        vm.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        vm.onAction(FullSentenceSpeakingAction.RetryRequested)
        vm.onAction(FullSentenceSpeakingAction.RetryRequested)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.progressFailed)
        assertEquals(SpeakingEvaluationDecision.PASS, vm.uiState.value.finalDecision)
        assertFalse(next.isCompleted)
        progress.rejectFinalDecision = false
        vm.onAction(FullSentenceSpeakingAction.RetryRequested)
        vm.onAction(FullSentenceSpeakingAction.RetryRequested)
        advanceUntilIdle()
        assertFalse(next.isCompleted)
        vm.onAction(FullSentenceSpeakingAction.ContinueAfterEvaluation)
        vm.onAction(FullSentenceSpeakingAction.ContinueAfterEvaluation)
        advanceUntilIdle()
        assertTrue(next.isCompleted)
        assertEquals(FullSentenceSpeakingEffect.OpenPatternSpeaking, next.await())
        val duplicate = backgroundScope.async(UnconfinedTestDispatcher(testScheduler)) { vm.effects.first() }
        advanceUntilIdle()
        assertFalse("Rapid retry must not skip another sentence", duplicate.isCompleted)
        assertEquals(1, repository.evaluations)
        assertEquals(listOf(SpeakingEvaluationDecision.PASS), repository.savedDecisions)
    }

    @Test
    fun retryAfterHearingAnswerCannotBecomeAnIndependentPass() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = atFinalAttempt(repository)
        viewModel.onAction(FullSentenceSpeakingAction.AnswerAudioRequested)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(SpeakingEvaluationDecision.FAIL, viewModel.uiState.value.finalDecision)
        viewModel.onAction(FullSentenceSpeakingAction.RetryRequested)
        assertTrue(viewModel.uiState.value.answerAudioPlayed)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(SpeakingEvaluationDecision.FAIL, viewModel.uiState.value.finalDecision)
    }

    @Test
    fun retryingFailedLocalDecisionSaveDoesNotEvaluateAudioAgain() = runTest(dispatcher) {
        val repository = FakeRepository(saveResult = SpeakingDecisionSaveResult.Failed)
        val viewModel = atFinalAttempt(repository)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        repository.saveResult = SpeakingDecisionSaveResult.Saved
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(1, repository.evaluations)
        assertEquals(SpeakingEvaluationDecision.PASS, viewModel.uiState.value.finalDecision)
    }

    @Test
    fun followsTwoBilingualThenReadsTwoEnglishWithoutMasteryDecision() = runTest(dispatcher) {
        val repository = FakeRepository(trainingAction = ReadingFeedbackAction.CONTINUE)
        val viewModel = createViewModel(repository)
        repeat(4) { attempt ->
            val before = viewModel.uiState.value
            assertEquals(attempt < 2, before.showChinese)
            assertTrue(before.showEnglish)
            viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
            assertTrue(viewModel.uiState.value.recording)
            viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.finalDecision)
            assertTrue(viewModel.uiState.value.trainingCanContinue)
            viewModel.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
        }
        assertTrue(viewModel.uiState.value.isIndependentRetelling)
        assertFalse(viewModel.uiState.value.showEnglish)
        assertTrue(viewModel.uiState.value.showChinese)
        assertEquals(
            listOf(
                SpeakingTrainingMode.BILINGUAL_FOLLOW,
                SpeakingTrainingMode.BILINGUAL_FOLLOW,
                SpeakingTrainingMode.ENGLISH_READING,
                SpeakingTrainingMode.ENGLISH_READING,
            ),
            repository.trainingModes,
        )
    }

    @Test
    fun fifthAttemptKeepsEditedTranscriptAndSavedPassVisibleUntilExplicitContinue() = runTest(dispatcher) {
        val repository = FakeRepository()
        val viewModel = atFinalAttempt(repository)
        val effect = async { viewModel.effects.first() }
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.transcriptReadyForConfirmation)
        viewModel.onAction(FullSentenceSpeakingAction.TranscriptChanged(" edited transcript "))
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals("edited transcript", repository.lastTranscript)
        assertEquals(listOf(SpeakingEvaluationDecision.PASS), repository.savedDecisions)
        assertEquals(SpeakingEvaluationDecision.PASS, viewModel.uiState.value.finalDecision)
        assertFalse(effect.isCompleted)
        viewModel.onAction(FullSentenceSpeakingAction.ContinueAfterEvaluation)
        advanceUntilIdle()
        assertEquals(FullSentenceSpeakingEffect.OpenPatternSpeaking, effect.await())
    }

    @Test
    fun playingAnswerOnFifthAttemptMakesPassCandidateFail() = runTest(dispatcher) {
        val viewModel = atFinalAttempt(FakeRepository())
        viewModel.onAction(FullSentenceSpeakingAction.AnswerAudioRequested)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.answerAudioPlayed)
        assertEquals(SpeakingEvaluationDecision.FAIL, viewModel.uiState.value.finalDecision)
    }

    @Test
    fun thresholdAndCoreMeaningAreEnforcedLocally() = runTest(dispatcher) {
        val repository = FakeRepository(
            candidate = passingCandidate.copy(completenessScore = 79),
        )
        val viewModel = atFinalAttempt(repository)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.TranscriptChanged("almost complete"))
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(SpeakingEvaluationDecision.FAIL, viewModel.uiState.value.finalDecision)
    }

    @Test
    fun inconclusiveAndBlankTranscriptNeverCreateAValidResult() = runTest(dispatcher) {
        val repository = FakeRepository(
            candidate = passingCandidate.copy(decision = SpeakingEvaluationDecision.INCONCLUSIVE),
            transcript = "",
        )
        val viewModel = atFinalAttempt(repository)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.transcriptReadyForConfirmation)
        assertNull(viewModel.uiState.value.finalDecision)
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals("Blank ASR output cannot start a paid evaluation", 0, repository.evaluations)
        assertNull(viewModel.uiState.value.finalDecision)
        assertTrue(viewModel.uiState.value.transcriptReadyForConfirmation)
        viewModel.onAction(FullSentenceSpeakingAction.TranscriptChanged("unclear capture"))
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertEquals(SpeakingEvaluationDecision.INCONCLUSIVE, viewModel.uiState.value.finalDecision)
        viewModel.onAction(FullSentenceSpeakingAction.RetryRequested)
        assertNull(viewModel.uiState.value.finalDecision)
        assertFalse(viewModel.uiState.value.transcriptReadyForConfirmation)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        assertTrue("An inconclusive result must allow a fresh recording", viewModel.uiState.value.recording)
    }

    @Test
    fun failedUserCanRetryOrArchiveAndContinue() = runTest(dispatcher) {
        val repository = FakeRepository(
            candidate = passingCandidate.copy(decision = SpeakingEvaluationDecision.FAIL),
        )
        val viewModel = atFinalAttempt(repository)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.TranscriptChanged("wrong"))
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.RetryRequested)
        assertNull(viewModel.uiState.value.finalDecision)
        val effect = async { viewModel.effects.first() }
        viewModel.onAction(FullSentenceSpeakingAction.StopPractisingRequested)
        advanceUntilIdle()
        assertEquals(FullSentenceSpeakingEffect.ArchiveWrongAndContinue, effect.await())
    }

    @Test
    fun localDraftMustSaveBeforePassCanNavigate() = runTest(dispatcher) {
        val repository = FakeRepository(saveResult = SpeakingDecisionSaveResult.Failed)
        val viewModel = atFinalAttempt(repository)
        viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
        viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
        advanceUntilIdle()
        viewModel.onAction(FullSentenceSpeakingAction.ConfirmTranscriptRequested)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.captureFailed)
        assertNull(viewModel.uiState.value.finalDecision)
    }

    private fun createViewModel(repository: FakeRepository) = FullSentenceSpeakingViewModel(
        chapter = chapter,
        currentFocusSentenceId = "s1",
        repository = repository,
    )

    private fun TestScope.atFinalAttempt(
        repository: FakeRepository,
    ): FullSentenceSpeakingViewModel {
        val viewModel = createViewModel(repository)
        repeat(4) {
            viewModel.onAction(FullSentenceSpeakingAction.StartRequested)
            viewModel.onAction(FullSentenceSpeakingAction.FinishedRequested)
            advanceUntilIdle()
            viewModel.onAction(FullSentenceSpeakingAction.ContinueTrainingRequested)
        }
        return viewModel
    }

    private class FakeRepository(
        private val candidate: SpeakingEvaluationCandidate = passingCandidate,
        private val transcript: String = "recognized transcript",
        var saveResult: SpeakingDecisionSaveResult = SpeakingDecisionSaveResult.Saved,
        val evaluationFails: Boolean = false,
        private val trainingAction: ReadingFeedbackAction = ReadingFeedbackAction.CONTINUE,
        private val throwTraining: Boolean = false,
        private val throwTranscription: Boolean = false,
        var throwSave: Boolean = false,
        private val throwEvaluation: Boolean = false,
        private val trainingTranscript: String? = null,
    ) : FullSentenceSpeakingRepository {
        val trainingModes = mutableListOf<SpeakingTrainingMode>()
        var lastTranscript: String? = null
        var evaluations = 0
        val savedDecisions = mutableListOf<SpeakingEvaluationDecision>()

        override fun startCapture(): Boolean = true

        override fun cancelCapture() = Unit

        override suspend fun trainingFeedback(
            sentenceId: String,
            mode: SpeakingTrainingMode,
        ): ReadingFeedbackResult {
            trainingModes += mode
            if (throwTraining) throw java.io.IOException("interrupted")
            return ReadingFeedbackResult.Ready(
                ReadingFeedback("请留意关键音和节奏。", trainingAction, transcript = trainingTranscript),
            )
        }

        override suspend fun evaluateIndependentRetelling(
            sentenceId: String,
            confirmedTranscript: String,
            answerAudioPlayed: Boolean,
        ): SpeakingEvaluationResult {
            evaluations++
            lastTranscript = confirmedTranscript
            if (throwEvaluation) throw java.io.IOException("interrupted")
            if (evaluationFails) return SpeakingEvaluationResult.Failed
            return SpeakingEvaluationResult.Ready(candidate)
        }

        override suspend fun transcribeIndependentRetelling(
            sentenceId: String,
        ): SpeakingTranscriptionResult {
            if (throwTranscription) throw java.io.IOException("interrupted")
            return SpeakingTranscriptionResult.Ready(
            SpeakingTranscription(transcript, emptyList(), 0.9),
        )
        }

        override suspend fun saveIndependentDecision(
            sentenceId: String,
            decision: SpeakingEvaluationDecision,
        ): SpeakingDecisionSaveResult {
            savedDecisions += decision
            if (throwSave) throw java.io.IOException("interrupted")
            return saveResult
        }
    }

    private class GatedNextRoundProgress : LearningProgressStore {
        var payload: Map<String, String>? = null
        private var writes = 0
        val committed = mutableListOf<Map<String, String>>()
        val firstWriteStarted = CompletableDeferred<Unit>()
        val transitionWriteStarted = CompletableDeferred<Map<String, String>>()
        val releaseFirstWrite = CompletableDeferred<Unit>()
        val releaseTransitionWrite = CompletableDeferred<Unit>()
        override suspend fun read() = payload?.toMap()
        override suspend fun write(values: Map<String, String>): Boolean {
            val snapshot = values.toMap()
            when (++writes) {
                1 -> { firstWriteStarted.complete(Unit); releaseFirstWrite.await() }
                2 -> { transitionWriteStarted.complete(snapshot); releaseTransitionWrite.await() }
            }
            payload = snapshot
            committed.add(snapshot)
            return true
        }
    }

    private class MemoryProgress : LearningProgressStore {
        var payload: Map<String, String>? = null
        var writable = true
        var rejectFinalDecision = false
        override suspend fun read() = payload
        override suspend fun write(values: Map<String, String>): Boolean {
            if (!writable || (rejectFinalDecision && values["finalDecision"] == "PASS")) return false
            payload = values.toMap()
            return true
        }
    }

    companion object {
        private val passingCandidate = SpeakingEvaluationCandidate(
            decision = SpeakingEvaluationDecision.PASS,
            completenessScore = 90,
            coreMeaningRecognizable = true,
            pronunciationIntelligible = true,
            feedbackZh = "内容完整且发音清楚。",
        )
    }
}
