package com.reallanguage.app.core.app

import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import org.junit.Assert.*
import org.junit.Test

class LearningJourneyTest {
    private val chapter = FixedLearningChapter("chapter", 1, listOf(
        FixedLearningSentence("context", "Background.", "背景。", false),
        FixedLearningSentence("flow:s1", "First.", "第一句。", true),
        FixedLearningSentence("context-middle", "Context.", "语境。", false),
        FixedLearningSentence("flow:s2", "Second.", "第二句。", true),
        FixedLearningSentence("flow:s3", "Third.", "第三句。", true),
    ))

    @Test fun completedReviewRetainsActualChapterAndReadOnlySourceContext() {
        val actualChapter = chapter.copy(chapterNumber = 3)
        val snapshot = completedStepSnapshot(actualChapter, "flow:s2", "LR-02", "基础讲解", "已保存讲解")
        assertEquals("第 3 章 · 基础讲解", snapshot.titleZh)
        assertEquals(actualChapter.sentences, snapshot.contextSentences)
        assertEquals("flow:s2", snapshot.activeSentenceId)
        assertEquals("Second.", snapshot.contentEn)
        assertEquals("第二句。", snapshot.contentZh)
        assertNull("Read-only viewing must not overwrite the current learning pointer", learningCheckpoint(HomeDiaryRoute.CompletedStepReview(snapshot, HomeDiaryRoute.Home)))
    }

    @Test fun everyFocusCompletesEachRequiredStageBeforeChapterWriting() {
        val expected = listOf(
            "LR-02:flow:s1", "LR-02:flow:s2", "LR-02:flow:s3",
            "LR-03:flow:s1", "LR-04:flow:s1", "LR-03:flow:s2", "LR-04:flow:s2", "LR-03:flow:s3", "LR-04:flow:s3",
            "LR-05:flow:s1", "LR-05:flow:s2", "LR-05:flow:s3",
            "LR-06:flow:s1", "LR-06:flow:s2", "LR-06:flow:s3",
            "LR-07:flow:s1", "LR-07:flow:s2", "LR-07:flow:s3",
            "LR-08:flow:s1",
        )
        var current = HomeDiaryRoute.ResumeLearning(chapter.chapterId, "LR-02", "flow:s1")
        val actual = mutableListOf("${current.moduleId}:${current.stepId}")
        repeat(30) {
            if (current.moduleId == "LR-08") return@repeat
            current = requireNotNull(nextLearningStep(chapter, requireNotNull(current.stepId), current.moduleId))
            actual.add("${current.moduleId}:${current.stepId}")
        }
        assertEquals(expected, actual)
    }

    @Test fun contextUnknownAndEmptyChaptersCannotAdvanceAsFocusWork() {
        assertNull(nextLearningStep(chapter, "context", "LR-02"))
        assertNull(nextLearningStep(chapter, "missing", "LR-04"))
        assertNull(nextLearningStep(chapter.copy(sentences = emptyList()), "flow:s1", "LR-06"))
        assertNull(nextLearningStep(chapter, "flow:s1", "invalid"))
    }

    @Test fun oneFocusKeepsTheExistingModuleSequence() {
        val single = chapter.copy(sentences = chapter.sentences.take(2))
        for (module in 2..7) {
            assertEquals(HomeDiaryRoute.ResumeLearning("chapter", "LR-0${module + 1}", "flow:s1"), nextLearningStep(single, "flow:s1", "LR-0$module"))
        }
    }

    @Test fun groupedPlanFinishesAllReadingBeforeCopyingAndEndsTheFirstPhaseOnlyOnce() {
        var current = HomeDiaryRoute.ResumeLearning(chapter.chapterId, "LR-03", "flow:s1")
        val actual = mutableListOf<String>()
        val boundaries = mutableListOf<String>()
        while (current.moduleId != "LR-06") {
            val focus = requireNotNull(current.stepId)
            actual.add("${current.moduleId}:$focus")
            val next = requireNotNull(nextLearningStep(chapter, focus, current.moduleId, grouped = true))
            if (crossesStudyPhase(current.moduleId, next.moduleId)) boundaries.add(focus)
            current = next
        }
        assertEquals(listOf("LR-03:flow:s1", "LR-03:flow:s2", "LR-03:flow:s3",
            "LR-04:flow:s1", "LR-04:flow:s2", "LR-04:flow:s3",
            "LR-05:flow:s1", "LR-05:flow:s2", "LR-05:flow:s3"), actual)
        assertEquals(listOf("flow:s3"), boundaries)
    }

    @Test fun phasesCoverEveryModuleOnceAndPreserveLegacyDefaults() {
        assertEquals(listOf(4, 2, 2), chapterStudyPhases.map { it.modules.size })
        assertEquals(chapterModules, chapterStudyPhases.flatMap { it.modules })
        assertEquals(listOf("熟悉原句", "开口表达", "书写与应答"), chapterStudyPhases.map { it.label })
        assertEquals(listOf(2, 1, 2, 2, 5, 2, 1, 3), chapterModules.map(defaultPracticeCounts::getValue))
        val saved = decodePracticeCounts("LR-03:4,LR-04:2,LR-05:0,LR-06:1,LR-07:3")
        val old = ChapterStudySelection(chapterModules.toSet() - "LR-05" - "LR-08", true, saved)
        assertEquals(listOf(2, 4, 2, 0, 1, 3, 0, 3), chapterModules.map(old.displayCounts()::getValue))
        assertEquals(saved, decodePracticeCounts(encodePracticeCounts(saved)))
        assertEquals(defaultPracticeCounts, decodePracticeCounts(encodePracticeCounts(defaultPracticeCounts)))
        assertEquals(emptyMap<String, Int>(), decodePracticeCounts("LR-02:-1,LR-08:2,LR-09:4,LR-10:2"))
    }

    @Test fun disablingDemoLeavesTheExplanationAndSkippingAllExercisesStillEndsTheChapter() {
        val counts = defaultPracticeCounts.mapValues { 0 }
        val plan = chapterPlanFor(counts, hasPatterns = true)
        assertEquals(setOf("LR-02"), plan.modules)
        assertEquals(counts, plan.displayCounts())
        assertTrue(plannedLearningNext(chapter, "flow:s3", "LR-02", plan.modules, HomeDiaryRoute.Home,
            grouped = true) is HomeDiaryRoute.ChapterResult)
        assertFalse("LR-07" in chapterPlanFor(defaultPracticeCounts, hasPatterns = false).modules)
        assertEquals(listOf(1, 0, 0), practiceDurations(chapter, 0, counts))
    }

    @Test fun everyCombinationOfSkippedExercisesMovesForwardAndBackThroughTheSameFocuses() {
        val focuses = chapter.sentences.filter { it.isFocus }.map { it.sentenceId }
        for (patterns in listOf(emptySet(), setOf("flow:s2"), focuses.toSet())) {
            for (mask in 0 until (1 shl chapterModules.size)) {
                val counts = chapterModules.mapIndexed { i, id -> id to if ((mask and (1 shl i)) == 0) 0 else 1 }.toMap()
                val plan = chapterPlanFor(counts, patterns.isNotEmpty())
                val expected = chapterModules.flatMap { id ->
                    val ids = when {
                        id == "LR-02" -> focuses
                        counts[id] == 0 -> emptyList()
                        id == "LR-07" -> focuses.filter(patterns::contains)
                        id in listOf("LR-08", "LR-09") -> focuses.take(1)
                        else -> focuses
                    }
                    ids.map { focus -> HomeDiaryRoute.ResumeLearning(chapter.chapterId, id, focus) }
                }
                assertEquals(expected.map { it.moduleId }.toSet(), plan.modules)
                expected.forEachIndexed { index, page ->
                    val focus = requireNotNull(page.stepId)
                    val next = plannedLearningNext(chapter, focus, page.moduleId, plan.modules, HomeDiaryRoute.Home, true, patterns)
                    if (index == expected.lastIndex) assertTrue(next is HomeDiaryRoute.ChapterResult)
                    else assertEquals(expected[index + 1], next)
                    val back = groupedLearningPrevious(chapter, page.moduleId, focus, plan.modules, patterns, HomeDiaryRoute.Home)
                    if (index == 0) assertTrue(back is HomeDiaryRoute.ChapterLearning)
                    else assertEquals(expected[index - 1], back)
                }
            }
        }
    }

    @Test fun preparationUsesActualFocusLengthAndPatternCountForTheDisplayedTime() {
        val one = chapter.copy(sentences = listOf(chapter.sentences.first(),
            FixedLearningSentence("focus", "Does Friday morning work for you?", "周五上午方便吗？", true)))
        assertEquals(listOf(3, 4, 3), practiceDurations(one, 1, defaultPracticeCounts))
        assertEquals(listOf(3, 2, 3), practiceDurations(one, 0, defaultPracticeCounts))
    }

    @Test fun groupedPlanCanSkipAWholePhaseAndReturnToTheLastAvailableSentence() {
        val selected = setOf("LR-02", "LR-03", "LR-07", "LR-08")
        val startWriting = HomeDiaryRoute.ResumeLearning("chapter", "LR-08", "flow:s1")
        assertEquals(
            HomeDiaryRoute.ResumeLearning("chapter", "LR-07", "flow:s1"),
            plannedLearningNext(chapter, "flow:s3", "LR-03", selected, HomeDiaryRoute.Home, grouped = true),
        )
        assertEquals(
            HomeDiaryRoute.ResumeLearning("chapter", "LR-07", "flow:s2"),
            groupedLearningPrevious(chapter, startWriting.moduleId, requireNotNull(startWriting.stepId), selected,
                setOf("flow:s2"), HomeDiaryRoute.Home),
        )
        assertFalse(crossesStudyPhase("LR-03", "LR-04"))
    }
}
