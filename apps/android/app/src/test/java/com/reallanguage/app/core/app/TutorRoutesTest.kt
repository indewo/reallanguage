package com.reallanguage.app.core.app

import com.reallanguage.app.feature.billing.domain.BalanceInsufficientContext
import com.reallanguage.app.feature.billing.domain.BalanceOriginState
import com.reallanguage.app.feature.formation.domain.LearningTarget
import com.reallanguage.app.feature.formation.domain.LearningTargetType
import com.reallanguage.app.feature.learning.domain.ChapterSelectionBoundary
import com.reallanguage.app.feature.learning.domain.CompletedStepSnapshot
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.presentation.TutorPose
import com.reallanguage.app.feature.review.domain.ReviewAbility
import com.reallanguage.app.feature.review.domain.ReviewAbilityModule
import com.reallanguage.app.feature.review.domain.ReviewAbilityStatus
import com.reallanguage.app.feature.review.domain.ReviewChapterSnapshot
import com.reallanguage.app.feature.review.domain.ReviewSourceType
import com.reallanguage.app.feature.safety.domain.ConfirmedSource
import com.reallanguage.app.feature.safety.domain.SafetyCaseDetails
import com.reallanguage.app.feature.safety.domain.SourceContentShape
import com.reallanguage.app.feature.safety.domain.SourceType
import com.reallanguage.app.feature.scene.domain.SceneContentType
import com.reallanguage.app.feature.scene.domain.SceneGeneratedDraft
import com.reallanguage.app.feature.scene.domain.SceneQuestionSession
import com.reallanguage.app.feature.scene.domain.SceneStart
import com.reallanguage.app.feature.settings.domain.InitialSettingsDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorRoutesTest {
    private val chapter = FixedLearningChapter("chapter", 1, listOf(
        FixedLearningSentence("s", "How about Friday?", "星期五怎么样？", true),
    ))
    private val source = "private-input"
    private val start = SceneStart.DirectDescription(source)
    private val session = SceneQuestionSession(start, SceneContentType.DIALOGUE, emptyList(), operationId = "scene")
    private val targets = HomeDiaryRoute.LearningTargetSelection(
        source, emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(),
    )

    private fun cue(route: HomeDiaryRoute): TutorRoute = requireNotNull(tutorRoute(route)) {
        "Missing tutor for ${route.javaClass.simpleName}"
    }.also {
        assertTrue(it.text.isNotBlank())
        assertFalse(it.text.contains(source))
    }

    @Test fun noOverlayOnHomePrivateAdminRecordingOrNavigation() {
        val input = ConfirmedSource(source, SourceType.DIARY, SourceContentShape.ARTICLE)
        listOf(
            HomeDiaryRoute.Home, HomeDiaryRoute.Input(source), HomeDiaryRoute.QuickTranslation(),
            HomeDiaryRoute.VocabularyBook, HomeDiaryRoute.PatternBook, HomeDiaryRoute.Settings(),
            HomeDiaryRoute.SettingsEffect(InitialSettingsDraft(), InitialSettingsDraft()),
            HomeDiaryRoute.Account(), HomeDiaryRoute.Messages(), HomeDiaryRoute.LocalRecordings(),
            HomeDiaryRoute.ManualReviewResult("request"), HomeDiaryRoute.Billing(),
            HomeDiaryRoute.Recharge(HomeDiaryRoute.Home), HomeDiaryRoute.Refund(),
            HomeDiaryRoute.InsufficientBalance(HomeDiaryRoute.Home,
                BalanceInsufficientContext("chapter", BalanceOriginState.NORMAL_LEARNING)),
            HomeDiaryRoute.ActiveRecording(), HomeDiaryRoute.MicrophonePermission(true),
            HomeDiaryRoute.RecordingTranscription("recording", 30),
            HomeDiaryRoute.SafetyCheck(source), HomeDiaryRoute.SemanticSplit(source),
            HomeDiaryRoute.SafetyHandlingLoading("case", source), HomeDiaryRoute.ReviewPending(SourceType.DIARY),
            HomeDiaryRoute.SafetyHandling(SafetyCaseDetails("case", input, "说明", input, emptyList())),
            HomeDiaryRoute.ChapterFormation(source, emptyList(), emptyList()),
            HomeDiaryRoute.ResumeLearning("chapter", "LR-07", "s"),
            HomeDiaryRoute.ChapterAbandonConfirmation(chapter.chapterId, HomeDiaryRoute.Home),
        ).forEach { assertNull(it.javaClass.simpleName, tutorRoute(it)) }
    }

    @Test fun scenarioPreparationUsesTheLearningSheetAndWaitsSilently() {
        listOf(
            HomeDiaryRoute.EnglishGeneration(source, emptyList(), emptyList(), emptyList()),
            HomeDiaryRoute.SceneGeneration(session),
            HomeDiaryRoute.LearningTargets(source, emptyList(), emptyList(), emptyMap()),
        ).forEach {
            assertTrue(it.usesPreparationSheet())
            assertTrue(cue(it).quiet)
        }
        listOf(
            HomeDiaryRoute.SceneHome(), HomeDiaryRoute.SceneDirectDescription(source),
            HomeDiaryRoute.SceneTypeSelection(start), HomeDiaryRoute.SceneQuestions(start, session.contentType),
            HomeDiaryRoute.SceneChineseReview(session, SceneGeneratedDraft("draft", session.contentType, emptyList())),
            HomeDiaryRoute.Bilingual(source, CaptureOrigin.AI_SCENE, SourceContentShape.DIALOGUE, "operation",
                emptyList(), HomeDiaryRoute.SceneHome()),
            HomeDiaryRoute.FocusSelection(source, emptyList()), targets,
            HomeDiaryRoute.EnglishConfirmation(source, emptyList(), emptyList()),
            HomeDiaryRoute.FinalFix(source, emptyList(), emptyList(), emptyMap(), emptyList(), emptySet()),
        ).forEach { assertTrue(it.javaClass.simpleName, it.usesPreparationSheet()) }
    }

    @Test fun materialsAndPlanningHaveCuesWithoutReadingTheUsersTextBack() {
        val selected = targets.copy(targets = listOf(LearningTarget("t", "u", source, "例", LearningTargetType.WORD)))
        listOf(
            HomeDiaryRoute.SceneHome(), HomeDiaryRoute.SceneDirectDescription(source),
            HomeDiaryRoute.SceneTypeSelection(start), HomeDiaryRoute.SceneQuestions(start, session.contentType),
            HomeDiaryRoute.SceneChineseReview(session, SceneGeneratedDraft("draft", session.contentType, emptyList())),
            HomeDiaryRoute.CaptureImport(CaptureOrigin.SCREENSHOT), HomeDiaryRoute.CaptureImport(CaptureOrigin.AUDIO_IMPORT),
            HomeDiaryRoute.RecordingIntro, HomeDiaryRoute.RecordingConfirmation("recording"),
            HomeDiaryRoute.TranscriptResult("recording", "transcript"), HomeDiaryRoute.TranscriptionFailure("recording", 3),
            HomeDiaryRoute.Bilingual(source, CaptureOrigin.DIARY, SourceContentShape.ARTICLE, "operation",
                emptyList(), HomeDiaryRoute.Input(source)),
            HomeDiaryRoute.FocusSelection(source, emptyList()),
            HomeDiaryRoute.EnglishConfirmation(source, emptyList(), emptyList()),
            HomeDiaryRoute.FinalFix(source, emptyList(), emptyList(), emptyMap(), emptyList(), emptySet()),
            HomeDiaryRoute.ChapterLearning("chapter"),
        ).forEach { cue(it) }
        assertFalse(cue(targets).text == cue(selected).text)
    }

    @Test fun enteringAnyStepDirectlyDoesNotInterruptPlaybackOrRecording() {
        val routes = listOf(
            HomeDiaryRoute.ChapterExplanation(chapter, "s"),
            HomeDiaryRoute.ExplanationReading(chapter, "s", source, emptyList()),
            HomeDiaryRoute.ReadSpeak(chapter, "s", source, emptyList()),
            HomeDiaryRoute.Handwriting(chapter, "s", source, emptyList()),
            HomeDiaryRoute.AudioDictation(chapter, "s", source, emptyList()),
            HomeDiaryRoute.ReadWriteCorrection(chapter, "s", source, emptyList(), source),
            HomeDiaryRoute.FullSentenceSpeaking(chapter, "s", source, emptyList()),
            HomeDiaryRoute.PatternSpeaking(chapter, "s", source, emptyList()),
            HomeDiaryRoute.CompleteWriting(chapter, "s", source, emptyList()),
            HomeDiaryRoute.SceneResponse(chapter, "s", source, emptyList()),
        )
        routes.forEach { assertTrue(it.javaClass.simpleName, cue(it).quiet) }
        assertEquals(routes.size, routes.map { cue(it).text }.distinct().size)
    }

    @Test fun reviewUsesActualAbilityAndNeverAssumesTheLearnerPassed() {
        val cues = ReviewAbilityModule.values().map { module ->
            val ability = ReviewAbility("a", module, ReviewAbilityStatus.LEARNING, "s", "target")
            val snapshot = ReviewChapterSnapshot("review", chapter.chapterId, ReviewSourceType.DIARY,
                source, listOf(source), source, listOf(ability))
            cue(HomeDiaryRoute.ReviewAbilityExecution("review", "entry", snapshot, ability)).also {
                assertTrue(it.quiet)
                assertEquals(!module.supportsWritingPractice, it.pose == TutorPose.Listen)
            }
        }
        assertEquals(cues.size, cues.map { it.text }.distinct().size)
        listOf(
            HomeDiaryRoute.TodayReview, HomeDiaryRoute.ReviewChapter("review"), HomeDiaryRoute.ReviewResult("review"),
            HomeDiaryRoute.ChapterResult(chapter), HomeDiaryRoute.IncompleteLearning(),
            HomeDiaryRoute.ChapterSelection(ChapterSelectionBoundary.ArchivedChapter(chapter.chapterId)),
            HomeDiaryRoute.CompletedStepReview(CompletedStepSnapshot("s", "讲解", source, source, null),
                HomeDiaryRoute.ChapterLearning(chapter.chapterId)),
        ).forEach { assertFalse(cue(it).pose == TutorPose.Praise) }
    }
}
