package com.reallanguage.app.feature.learning.presentation

import com.reallanguage.app.feature.learning.domain.FinalWritingBatchResult
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.domain.FixedSceneResponseTask
import com.reallanguage.app.feature.learning.domain.LockedSpeakingPattern
import com.reallanguage.app.feature.learning.domain.PatternPracticeExample
import com.reallanguage.app.feature.learning.domain.SceneEvaluationDecision
import com.reallanguage.app.feature.learning.domain.SpeakingEvaluationDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseTutorTest {
    private val sentence = FixedLearningSentence("s1", "The door opens at noon.", "中午开门。", true)
    private val chapter = FixedLearningChapter("c1", 1, listOf(sentence))
    private val explanation = ExplanationReadingUiState(chapter, "s1", "", expressions = emptyList())
    private val reading = ReadSpeakUiState(chapter, "s1")
    private val copy = HandwritingCopyUiState(chapter, "s1")
    private val dictation = AudioDictationUiState(chapter, "s1", lockedHintItems = emptyList())
    private val correction = ReadWriteCorrectionUiState(chapter, "s1", emptyList())
    private val retelling = FullSentenceSpeakingUiState(chapter, "s1", attemptIndex = 4, plannedRounds = 1)
    private val example = PatternPracticeExample("e1", "营业时间", "When?", sentence.textEn, sentence.textZh)
    private val pattern = PatternSpeakingUiState(
        chapter, "s1", listOf(LockedSpeakingPattern("p1", "s1", "at + time", "在某时")),
    )
    private val writing = CompleteWritingUiState(chapter, emptyList())
    private val scene = SceneResponseUiState(
        chapter, listOf(FixedSceneResponseTask("t1", "s1", null, emptyList(), sentence.textEn)),
    )

    @Test fun playbackCaptureAndBusyStatesStayQuiet() {
        listOf(
            explanation.tutorHint(), explanation.copy(audioPlaying = false, loading = true).tutorHint(),
            explanation.copy(audioPlaying = false).tutorHint(confirmRegeneration = true),
            reading.copy(listening = true).tutorHint(), reading.copy(audioPlaying = true).tutorHint(),
            reading.copy(submitting = true).tutorHint(), copy.tutorHint(hasInk = true),
            copy.copy(saving = true).tutorHint(hasInk = false), correction.tutorHint(hasInk = false),
            correction.copy(audioLooping = false).tutorHint(hasInk = true), dictation.tutorHint(),
            dictation.copy(audioLooping = false, submitting = true).tutorHint(),
            retelling.copy(recording = true).tutorHint(), retelling.copy(answerPlaybackActive = true).tutorHint(),
            retelling.copy(submitting = true).tutorHint(), retelling.tutorHint(confirmHelp = true),
            pattern.tutorHint(), pattern.copy(stage = PatternSpeakingStage.READING, recording = true).tutorHint(),
            pattern.copy(stage = PatternSpeakingStage.RESPONDING).tutorHint(playing = true),
            writing.tutorHint(), writing.copy(audioPlaying = false, saving = true).tutorHint(),
            scene.tutorHint(playing = true), scene.copy(recording = true).tutorHint(),
            scene.copy(transcribing = true).tutorHint(), scene.copy(submitting = true).tutorHint(),
        ).forEach { hint ->
            assertTrue(hint.text, hint.quiet)
            assertTrue(hint.text, hint.pose == TutorPose.Rest || hint.pose == TutorPose.Listen)
        }
    }

    @Test fun differentPlansDoNotAnnouncePhantomRoundsOrTreatSkippedCopyAsCompleted() {
        val read = reading.copy(completed = true, requiredReadingCount = 3)
        assertTrue(read.tutorHint().text.contains("再读一遍"))
        assertEquals(TutorPose.Praise, read.copy(readingRound = 3).tutorHint().pose)
        assertEquals(TutorPose.Encourage, read.copy(progressFailed = true).tutorHint().pose)
        val finished = copy.copy(copyInProgress = false, requiredCopyCount = 1)
        assertNotEquals(TutorPose.Praise, finished.copy(skippedCopyCount = 1).tutorHint(false).pose)
        assertEquals(TutorPose.Praise, finished.copy(confirmedCopyCount = 1).tutorHint(true).pose)
        assertTrue(reading.copy(microphoneDenied = true).tutorHint().text.contains("麦克风"))
    }

    @Test fun writingOnlyPraisesConfirmedCorrectAnswers() {
        val stopped = dictation.copy(audioLooping = false)
        assertEquals(TutorPose.Praise, stopped.copy(correct = true).tutorHint().pose)
        assertEquals(TutorPose.Encourage, stopped.copy(incorrect = true).tutorHint().pose)
        val final = writing.copy(audioPlaying = false, phase = CompleteWritingPhase.FINAL_BATCH)
        assertTrue(final.tutorHint().text.contains("一起提交"))
        assertNotEquals(TutorPose.Praise, final.copy(finalResult = FinalWritingBatchResult.SupportedLearningOnly).tutorHint().pose)
        val silent = final.copy(phase = CompleteWritingPhase.SILENT_SINGLE)
        assertTrue(silent.tutorHint(showAnswer = true).text.contains("收起"))
        assertEquals(TutorPose.Praise, silent.copy(currentAttemptCorrect = true).tutorHint().pose)
        assertEquals(TutorPose.Encourage, silent.copy(currentAttemptCorrect = false).tutorHint().pose)
    }

    @Test fun retellingSeparatesRecognitionPracticeAndSavedIndependentPass() {
        val editing = retelling.copy(transcriptReadyForConfirmation = true, transcript = sentence.textEn)
        assertTrue(editing.tutorHint().text.contains("转写"))
        assertTrue(editing.copy(technicalRetryBlocked = true).tutorHint().text.contains("重新录"))
        assertTrue(editing.copy(technicalRetryPending = true).tutorHint().text.contains("重试"))
        val passed = retelling.copy(finalDecision = SpeakingEvaluationDecision.PASS)
        assertEquals(TutorPose.Praise, passed.tutorHint().pose)
        assertNotEquals(TutorPose.Praise, passed.copy(progressFailed = true).tutorHint().pose)
        assertNotEquals(TutorPose.Praise, passed.copy(answerAudioPlayed = true).tutorHint().pose)
        assertNotEquals(TutorPose.Praise, retelling.copy(practiceCompared = true).tutorHint().pose)
        assertNotEquals(TutorPose.Praise, retelling.copy(finalDecision = SpeakingEvaluationDecision.FAIL).tutorHint().pose)
    }

    @Test fun patternLoadingReadingRespondingAndAdvanceErrorsHaveDifferentActions() {
        assertTrue(pattern.copy(failureMessageVisible = true).tutorHint().text.contains("重试生成"))
        val examples = pattern.copy(stage = PatternSpeakingStage.READING, examples = listOf(example))
        assertTrue(examples.tutorHint().text.contains("指读这一句"))
        assertTrue(examples.copy(recording = true, readingExampleId = "e1").tutorHint().text.contains("录完了"))
        assertTrue(examples.copy(completedReadingExampleIds = setOf("e1")).tutorHint().text.contains("开始具体回应"))
        val responding = examples.copy(stage = PatternSpeakingStage.RESPONDING, currentResponseCompleted = true)
        assertTrue(responding.copy(recording = true, currentResponseCompleted = false).tutorHint().text.contains("回应完毕"))
        assertTrue(responding.tutorHint().text.contains("继续"))
        assertTrue(responding.copy(repeatRecommended = true).tutorHint().text.contains("再说"))
        assertTrue(responding.tutorHint(advanceFailed = true).text.contains("重试"))
        assertFalse(pattern.copy(stage = PatternSpeakingStage.UNAVAILABLE).tutorHint().quiet)
    }

    @Test fun sceneFeedbackDoesNotRepeatPrivateTextOrRevealTheTarget() {
        val editing = scene.copy(roundIndex = 2, transcript = "private words", transcriptReady = true)
        val failed = scene.copy(roundIndex = 2, finalDecision = SceneEvaluationDecision.FAIL, feedbackZh = "private words")
        assertTrue(editing.tutorHint().text.contains("核对"))
        assertEquals(TutorPose.Encourage, failed.tutorHint().pose)
        assertTrue(failed.copy(saveFailed = true).tutorHint().text.contains("重试保存"))
        assertTrue(failed.copy(completed = true).tutorHint().quiet)
        listOf(editing.tutorHint(), failed.tutorHint(), retelling.tutorHint(), scene.copy(roundIndex = 2).tutorHint())
            .forEach { hint ->
                assertFalse(hint.text.contains("private words"))
                assertFalse(hint.text.contains(sentence.textEn))
                assertFalse(hint.text.contains(sentence.textZh))
            }
    }
}
