package com.reallanguage.app.core.app

import com.reallanguage.app.core.vocabulary.VocabularyCatalogSense
import com.reallanguage.app.core.vocabulary.VocabularyMatchKind
import com.reallanguage.app.core.vocabulary.VocabularyPool
import com.reallanguage.app.feature.capture.domain.BilingualExpression
import com.reallanguage.app.feature.capture.domain.BilingualParagraph
import com.reallanguage.app.feature.capture.domain.BilingualSentence
import com.reallanguage.app.feature.formation.domain.LearningTarget
import com.reallanguage.app.feature.formation.domain.LearningTargetType
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind
import com.reallanguage.app.feature.safety.domain.SourceContentShape
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class QuickTranslationStateTest {
    @Test fun rendersOnlyOneSeparatorBetweenStructuralParts() {
        val expected = "Are you available + time"
        assertEquals(expected, displayTargetStructure(listOf("Are you available", "+ time")))
        assertEquals(expected, displayTargetStructure(listOf("Are you available +", "＋", " time ")))
        assertEquals("C++ + course", displayTargetStructure(listOf("C++", "course")))
    }

    private val pair = TranslationPair("I’m looking forward to next week.", "我很期待下周。")
    private val route = HomeDiaryRoute.QuickTranslation("desk-entry")
    private val sentence = BilingualSentence("u1", pair.english, pair.chinese,
        listOf(BilingualExpression("looking forward to", "期待"), BilingualExpression("looking forward to", "期盼"),
            BilingualExpression("look forward to", "期待"), BilingualExpression("ward to", "片段")))
    private fun passages(vararg sentences: BilingualSentence) = HomeDiaryRoute.Bilingual(pair.chinese,
        CaptureOrigin.DIARY, SourceContentShape.ARTICLE, "command",
        listOf(BilingualParagraph(pair.chinese, pair.english, sentences.toList())), route)
    private val detail = TranslationInsight.Grammar("表达期待", "look forward to + 名词", "后接名词。",
        listOf(pair), emptyList(), emptyList())

    @Test fun directionChangesOnlyAffectTheDeskAndReuseTheExistingPair() {
        val state = QuickTranslationState()
        state.applyDefault(false)
        state.edit(pair.chinese)
        val result = passages(sentence).translationResult(route)
        state.translated(result)
        state.setDirection(true)
        state.applyDefault(false)
        assertTrue(state.sourceEnglish)
        assertEquals(pair.english, state.input)
        assertSame(result, state.result)
        state.setDirection(false)
        assertEquals(pair.chinese, state.input)
        state.applyDefault(true)
        assertEquals(pair.english, state.input)
        state.edit("When do you arrive?")
        assertNull(state.result)
        state.reset()
        state.applyDefault(false)
        assertEquals("", state.input)
        assertFalse(state.sourceEnglish)
    }

    @Test fun inputLanguageFollowsDictationAndDoesNotDestroyDraftWhenNoResultYet() {
        val state = QuickTranslationState()
        state.applyDefault(false)
        state.edit(pair.english)
        state.setDirection(true)
        assertEquals(pair.english, state.input)
        state.edit(pair.chinese)
        state.translated(QuickTranslationResult(pair))
        assertFalse(state.sourceEnglish)
        assertEquals(pair.chinese, state.input)
    }

    @Test fun fullTokensOnlyAndContextPreservedForExpressions() {
        assertEquals("I’m", pair.english.translationWords().first().value)
        assertEquals(listOf("I’m", "well-known", "U.S"), "I’m well-known, U.S.".translationWords().map { it.value }.toList())
        assertNull(pair.english.translationTermRange("ward to"))
        assertNull(pair.english.translationTermRange("look"))
        val exact = pair.phraseRequest(TranslationPair("Looking forward to", "期待"))
        assertEquals("looking forward to", exact.term)
        assertEquals(pair, exact.pair)
        val different = TranslationPair("look forward to", "期待")
        assertEquals(different, pair.phraseRequest(different).pair)
        assertNotEquals(exact.commandId("entry"), pair.phraseRequest(different).commandId("entry"))
        assertEquals(exact.commandId("entry"), exact.copy().commandId("entry"))
    }

    @Test fun onlyOneAlignedSentenceCanEnterLearningWithItsActualTranslation() {
        val result = passages(sentence).translationResult(route)
        assertEquals(listOf(TranslationPair("looking forward to", "期待")), result.phrases)
        assertNull(result.kind)
        val study = requireNotNull(result.study)
        assertEquals(route, study.sourceReturnRoute)
        val draft = study.chapters.single().sentences.single()
        assertEquals(pair.english, draft.candidates.single().textEn)
        assertEquals(pair.chinese, draft.textZh)
        assertEquals(draft.candidates.single().candidateId, study.selections[draft.unitId])
        assertNull(passages(sentence, sentence.copy(id = "u2")).translationResult(route).study)
    }

    @Test fun adjustingTargetsReturnsToTheSameTranslationAndKeepsExplicitDeselections() {
        val study = requireNotNull(passages(sentence).translationResult(route).study)
        val unit = study.chapters.single().sentences.single().unitId
        val targets = listOf(
            LearningTarget("week", unit, "week", "周", LearningTargetType.WORD),
            LearningTarget("phrase", unit, "look forward to", "期待", LearningTargetType.FIXED_EXPRESSION),
        )
        val confirmation = HomeDiaryRoute.FinalFix(
            study.text, study.units, study.chapters, study.selections, targets, setOf("phrase"),
            sourceReturnRoute = route, sourceEntryId = study.sourceEntryId,
        )
        val adjusted = formationPreviousRoute(confirmation) as HomeDiaryRoute.LearningTargetSelection
        assertEquals(study.sourceEntryId, adjusted.sourceEntryId)
        assertEquals(study.chapters, adjusted.chapters)
        assertEquals(study.selections, adjusted.selections)
        assertEquals(targets, adjusted.targets)
        assertEquals(setOf("phrase"), adjusted.initialSelectedTargetIds)
        assertSame(route, formationPreviousRoute(adjusted))
    }

    @Test fun repeatedStudyResumesTheExistingChapterAndNeverCreatesAnotherDraft() {
        val study = requireNotNull(passages(sentence).translationResult(route).study)
        assertSame(study, study.translationDestination { null })
        val active = TranslationChapter("chapter", false, "LR-06", "retell")
        assertEquals(HomeDiaryRoute.ResumeLearning("chapter", "LR-06", "retell"),
            study.translationDestination { source -> active.takeIf { source == study.sourceEntryId } })
        assertThrows(IllegalStateException::class.java) {
            study.translationDestination { error("unavailable") }
        }
    }

    @Test fun eachArchivedAttemptHasOneStableSuccessorEvenAfterRecoveringAnUnfinishedStudy() {
        val original = requireNotNull(passages(sentence).translationResult(route).study)
        val fixed = mutableMapOf<String, TranslationChapter>()
        val sourceIds = mutableSetOf(original.sourceEntryId)
        val commands = mutableSetOf(learningTargetExtractionCommandId(original))
        var next = original
        repeat(3) { index ->
            val chapter = TranslationChapter("chapter-$index", false, "LR-01", "entry")
            fixed[next.sourceEntryId] = chapter
            assertEquals(HomeDiaryRoute.ResumeLearning(chapter.chapterId, "LR-01", "entry"),
                original.translationDestination(fixed::get))
            fixed[next.sourceEntryId] = chapter.copy(archived = true)
            next = original.translationDestination(fixed::get) as HomeDiaryRoute.LearningTargets
            assertTrue(sourceIds.add(next.sourceEntryId))
            assertTrue(commands.add(learningTargetExtractionCommandId(next)))
            assertEquals(original.copy(sourceEntryId = next.sourceEntryId), next)
            assertEquals(next, original.translationDestination(fixed::get))
            val snapshot = requireNotNull(next.toFormationRecoverySnapshot(1, pair.chinese))
            val reopened = requireNotNull(snapshot.toFormationRecoveryRoute()).route as HomeDiaryRoute.LearningTargets
            val desk = QuickTranslationState()
            desk.restore(formationPreviousRoute(reopened) as HomeDiaryRoute.QuickTranslation)
            assertEquals(pair, desk.result?.pair)
            val restored = requireNotNull(desk.result?.study)
            assertEquals(next.sourceEntryId, restored.sourceEntryId)
            assertSame(restored, restored.translationDestination(fixed::get))
        }
    }

    @Test fun unfinishedSentenceReturnsToTranslationWithoutOverwritingANewDraft() {
        val study = requireNotNull(passages(sentence).translationResult(route).study)
        val snapshot = requireNotNull(study.toFormationRecoverySnapshot(1, pair.chinese))
        val reopened = requireNotNull(snapshot.toFormationRecoveryRoute()).route as HomeDiaryRoute.LearningTargets
        val origin = formationPreviousRoute(reopened) as HomeDiaryRoute.QuickTranslation
        val state = QuickTranslationState()
        state.applyDefault(true)
        state.restore(origin)
        assertEquals(pair, state.result?.pair)
        assertEquals(study.text, state.input)
        assertFalse(state.sourceEnglish)
        assertEquals(study.sourceEntryId, state.result?.study?.sourceEntryId)
        state.reset()
        state.edit("A newer draft")
        state.restore(origin)
        assertEquals("A newer draft", state.input)
        assertNull(state.result)
    }

    @Test fun catalogUsesItsRealChineseItemTypes() {
        val sense = VocabularyCatalogSense("s","w","of course","of course","o","词组",
            "短语","当然",null,emptySet(),VocabularyMatchKind.EXACT)
        assertEquals(VocabularyKind.FIXED_EXPRESSION, sense.translationKind())
        assertEquals(VocabularyKind.WORD, sense.copy(display = "course", itemType = "单词").translationKind())
    }

    @Test fun dictionaryUsesTheCommonSenseAndKeepsOtherSensesSelectable() {
        val noun = VocabularyCatalogSense("s","w","abandon","abandon","a","单词",
            "n.","放纵",null, setOf(VocabularyPool.TOEFL), VocabularyMatchKind.EXACT)
        val verb = noun.copy(partOfSpeech = "vt.", meaningZh = "抛弃;放弃",
            pools = setOf(VocabularyPool.SENIOR_HIGH, VocabularyPool.CET_4))
        val result = requireNotNull(listOf(noun, verb, verb).standaloneTranslation("abandon"))
        assertEquals("抛弃;放弃", result.pair.chinese)
        assertEquals(2, result.definitions.size)
        val state = QuickTranslationState()
        state.edit("abandon")
        state.translated(result)
        state.setDirection(false)
        state.selectDefinition(result.definitions.last())
        assertEquals(noun.meaningZh, state.input)
        assertEquals(noun.meaningZh, state.result?.pair?.chinese)
    }

    @Test fun oneSentenceSplitForReadingStillOpensAsOneStudyTarget() {
        val split = passages(sentence.copy(textEn = "I’m looking forward"),
            sentence.copy(id = "u2", textEn = "to next week."))
        val draft = requireNotNull(split.translationResult(route).study).chapters.single().sentences.single()
        assertEquals(pair.english, draft.candidates.single().textEn)
    }

    @Test fun translatedSentenceContainingAContrastKeepsItsBilingualAlignment() {
        val zh = "我想去，但是明天没空。"
        val en = "I’d like to go, but I’m busy tomorrow."
        val translated = passages(sentence).copy(text = en, paragraphs = listOf(
            BilingualParagraph(zh, en, listOf(BilingualSentence("u1", en, zh)))))
        val study = requireNotNull(translated.translationResult(route).study)
        val snapshot = requireNotNull(study.toFormationRecoverySnapshot(1, en))
        assertEquals(en, snapshot.bilingual?.paragraphs?.single()?.textEn)
        val reopened = requireNotNull(snapshot.toFormationRecoveryRoute()).route
        assertTrue(formationPreviousRoute(reopened) is HomeDiaryRoute.QuickTranslation)
    }

    @Test fun longPlaybackUsesTheAudioLimitAndPreservesEveryWord() {
        val text = "I can meet you next Tuesday. ".repeat(79).trim()
        val chunks = text.translationSpeechChunks()
        assertTrue(chunks.all { it.length in 1..600 && it.endsWith(".") })
        assertEquals(text, chunks.joinToString(" "))
        val token = "A".repeat(599) + "📎" + "B".repeat(34)
        assertEquals(599, token.translationSpeechChunks().first().length)
        assertEquals(token, token.translationSpeechChunks().joinToString(""))
    }

    @Test fun eachInsightIsRequestedOnceAndHistoryIsScopedToCurrentTranslation() = runTest {
        val state = QuickTranslationState()
        val grammar = InsightRequest(pair, InsightKind.GRAMMAR)
        val request = InsightRequest(pair, InsightKind.WORD, "week")
        val word = TranslationInsight.Lexical(TranslationPair("week", "周"), VocabularyKind.WORD,
            "名词", null, "一周", TranslationPair("See you next week.", "下周见。"), emptyList(), emptyList())
        state.show(grammar) { detail }
        state.show(request) { word }
        assertEquals(word, state.insight)
        state.back()
        assertEquals(detail, state.insight)
        state.show(request) { error("Duplicate word request") }
        state.show(grammar) { error("Duplicate grammar request") }
        state.back()
        assertNull(state.page)
        state.edit("Another sentence.")
        var calls = 0
        state.show(grammar) { calls++; detail }
        assertEquals(1, calls)
        state.reset()
        assertNull(state.insight)
    }

    @Test fun onlyConfirmedInvalidInsightCreatesAFreshCommandOnManualRetry() = runTest {
        val state = QuickTranslationState()
        val request = InsightRequest(pair, InsightKind.GRAMMAR)
        fun id() = request.commandId(state.insightEntry(request, "entry"))
        val initial = id()
        val blocked = translationProblem(409, "AI_CHARGE_RECONCILIATION_REQUIRED")
        assertFalse(blocked.canRetry)
        assertFalse(translationProblem(409, "IDEMPOTENCY_KEY_REUSED").canRetry)
        for (problem in listOf(java.net.SocketTimeoutException(), kotlinx.coroutines.CancellationException(),
            blocked, translationProblem(409, "AI_OPERATION_PROCESSING"), translationProblem(502, null))) {
            assertSame(problem, runCatching { state.show(request) { throw problem } }.exceptionOrNull())
            assertEquals(initial, id())
            assertNull(state.page)
        }
        val rejected = translationProblem(502, "AI_OUTPUT_BUSINESS_INVALID")
        assertTrue(rejected.canRetry)
        assertSame(rejected, runCatching { state.show(request) { throw rejected } }.exceptionOrNull())
        assertNotEquals(initial, id())
        val replacement = id()
        state.show(request) { detail }
        state.back()
        state.show(request) { error("A successful manual retry must be reused") }
        assertEquals(replacement, id())
        assertSame(detail, state.insight)
    }
}
