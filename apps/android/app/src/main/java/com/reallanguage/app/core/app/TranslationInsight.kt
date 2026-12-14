package com.reallanguage.app.core.app

import com.reallanguage.app.core.network.HttpRequest
import com.reallanguage.app.core.vocabulary.VocabularyCatalogSense
import com.reallanguage.app.core.vocabulary.VocabularyMatchKind
import com.reallanguage.app.feature.formation.domain.isPlausibleVocabularyDisplay
import com.reallanguage.app.feature.formation.domain.sourceWordTokens
import com.reallanguage.app.feature.home.domain.TRANSLATION_SOURCE_PREFIX
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind
import com.reallanguage.app.feature.safety.domain.SourceContentShape
import java.io.IOException
import java.text.BreakIterator
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

internal data class TranslationPair(val english: String, val chinese: String) {
    fun text(englishSide: Boolean): String = if (englishSide) english else chinese
}

internal data class QuickTranslationResult(
    val pair: TranslationPair,
    val kind: VocabularyKind? = null,
    val study: HomeDiaryRoute.LearningTargets? = null,
    val phrases: List<TranslationPair> = emptyList(),
    val definitions: List<TranslationDefinition> = emptyList(),
)
internal data class TranslationDefinition(val partOfSpeech: String, val chinese: String)

internal enum class InsightKind { WORD, FIXED_EXPRESSION, GRAMMAR }

internal class TranslationProblem(
    message: String, val canRetry: Boolean, val rejectedOutput: Boolean = false,
) : IOException(message)

internal fun translationProblem(status: Int, code: String?): TranslationProblem = when {
    code == "AI_CHARGE_RECONCILIATION_REQUIRED" -> TranslationProblem("费用正在核对，请稍后查看账户。", false)
    code == "IDEMPOTENCY_KEY_REUSED" -> TranslationProblem("原文已变更，请重新翻译。", false)
    code == "AI_OPERATION_PROCESSING" -> TranslationProblem("讲解仍在生成，请稍后重试。", true)
    status == 502 && code == "AI_OUTPUT_BUSINESS_INVALID" ->
        TranslationProblem("这次讲解不完整，请重试。", true, rejectedOutput = true)
    status == 401 -> TranslationProblem("登录已过期，请重新登录。", false)
    status == 402 -> TranslationProblem("余额不足，请查看账户。", false)
    status == 422 -> TranslationProblem("这段内容无法用于生成讲解。", false)
    status == 429 -> TranslationProblem("请求较多，请稍后重试。", true)
    else -> TranslationProblem("暂时无法加载讲解，请重试。", status >= 500 || status == 408)
}

internal data class InsightRequest(val pair: TranslationPair, val kind: InsightKind, val term: String? = null) {
    fun commandId(entryId: String): String = UUID.nameUUIDFromBytes(
        listOf(entryId, pair.english, pair.chinese, kind.name, term.orEmpty()).joinToString("\u0000").toByteArray()
    ).toString()
}

internal sealed interface TranslationInsight {
    data class Lexical(
        val term: TranslationPair,
        val kind: VocabularyKind,
        val partOfSpeech: String?,
        val phonetic: String?,
        val usage: String,
        val example: TranslationPair,
        val collocations: List<TranslationPair>,
        val senses: List<TranslationPair>,
    ) : TranslationInsight

    data class Grammar(
        val title: String,
        val pattern: String,
        val usage: String,
        val parts: List<TranslationPair>,
        val variations: List<TranslationPair>,
        val replies: List<TranslationPair>,
    ) : TranslationInsight
}

// The insight endpoint treats apostrophes, hyphens and internal periods as
// part of the word. A tap on "doesn't" must not send just "does".
private val translationToken = Regex("""[\p{IsLatin}\p{M}\d]+(?:[.'’‘‐‑-][\p{IsLatin}\p{M}\d]+)*""")
internal fun String.translationWords() = translationToken.findAll(this).filter { word ->
    word.value.any { it in 'a'..'z' || it in 'A'..'Z' }
}

internal fun String.translationTermRange(term: String): IntRange? {
    if (term.isBlank()) return null
    val tokens = translationToken.findAll(this).toList()
    val ends = tokens.map { it.range.last + 1 }.toSet()
    return tokens.firstNotNullOfOrNull { token ->
        val start = token.range.first
        val end = start + term.length
        if (end in ends && regionMatches(start, term, 0, term.length, ignoreCase = true)) start until end else null
    }
}

/** Sentence audio accepts up to 600 UTF-16 units per request. Preserve word boundaries if possible. */
internal fun String.translationSpeechChunks(): List<String> {
    val cuts = BreakIterator.getSentenceInstance(Locale.US).apply { setText(this@translationSpeechChunks) }
    return buildList {
        var start = 0
        while (start < length) {
            var end = (start + 600).coerceAtMost(length)
            if (end < length) {
                val sentenceEnd = cuts.preceding(end + 1)
                val wordEnd = lastIndexOfAny(charArrayOf(' ', '\n', '\t'), end)
                end = when {
                    sentenceEnd > start -> sentenceEnd
                    wordEnd > start -> wordEnd
                    this@translationSpeechChunks[end].isLowSurrogate() -> end - 1
                    else -> end
                }
            }
            substring(start, end).trim().takeIf { it.isNotEmpty() }?.let(::add)
            start = end
        }
    }
}

internal fun TranslationPair.phraseRequest(phrase: TranslationPair): InsightRequest {
    val range = english.translationTermRange(phrase.english)
    return if (range != null) InsightRequest(this, InsightKind.FIXED_EXPRESSION, english.substring(range))
    else InsightRequest(phrase, InsightKind.FIXED_EXPRESSION, phrase.english)
}

internal fun VocabularyCatalogSense.translationKind(): VocabularyKind =
    if (itemType == "词组" || itemType == "FIXED_EXPRESSION" || sourceWordTokens.findAll(display).count() > 1)
        VocabularyKind.FIXED_EXPRESSION else VocabularyKind.WORD

/** Exact forms first. Among duplicates, prefer the definition shared by more source lists. */
internal fun List<VocabularyCatalogSense>.standaloneTranslation(input: String): QuickTranslationResult? {
    val senses = filter { it.meaningZh.isNotBlank() && it.meaningZh.length <= 200 }
        .sortedWith(compareByDescending<VocabularyCatalogSense> { it.matchKind == VocabularyMatchKind.EXACT }
            .thenByDescending { it.pools.size })
    val primary = senses.firstOrNull() ?: return null
    val definitions = senses.distinctBy { it.meaningZh }
        .map { TranslationDefinition(it.partOfSpeech, it.meaningZh) }
    return QuickTranslationResult(TranslationPair(input, primary.meaningZh), primary.translationKind(),
        definitions = definitions)
}

internal fun HomeDiaryRoute.Bilingual.translationResult(route: HomeDiaryRoute.QuickTranslation): QuickTranslationResult {
    val english = paragraphs.joinToString("\n") { it.textEn }.trim()
    val chinese = paragraphs.joinToString("\n") { it.textZh }.trim()
    require(english.isNotBlank() && chinese.isNotBlank())
    // A source may have been split into aligned sentence fragments. Only a single
    // aligned sentence can bypass passage selection and enter target selection.
    val units = paragraphs.singleOrNull()?.sentences.orEmpty()
    val single = units.singleOrNull() ?: units.firstOrNull()?.takeIf {
        // SPLIT may divide one long sentence into clauses. Preserve the
        // verified full paragraph when the pieces truly form one sentence.
        units.joinToString(" ") { it.textEn.trim() } == english &&
            BreakIterator.getSentenceInstance(Locale.US).apply { setText(english) }.next() == english.length
    }
    val study = single?.let {
        copy(selected = setOf(it.id), paragraphs = listOf(
            paragraphs.single().copy(sentences = listOf(it.copy(textEn = english, textZh = chinese)))
        )).learningTargets().copy(sourceReturnRoute = route, sourceEntryId = TRANSLATION_SOURCE_PREFIX + commandId)
    }
    val phrases = paragraphs.flatMap { it.sentences }.flatMap { it.expressions }.mapNotNull {
        val range = english.translationTermRange(it.textEn) ?: return@mapNotNull null
        if (it.textEn.length > 150 || sourceWordTokens.findAll(it.textEn).count() !in 2..7) null
        else TranslationPair(english.substring(range), it.textZh)
    }.distinctBy { it.english.lowercase() }.take(3)
    val kind = when {
        sourceWordTokens.matches(english) && english.any(Char::isLetter) -> VocabularyKind.WORD
        phrases.any { it.english == english } && english.isPlausibleVocabularyDisplay() -> VocabularyKind.FIXED_EXPRESSION
        else -> null
    }
    return QuickTranslationResult(TranslationPair(english, chinese), kind, study, phrases)
}

internal suspend fun ProductionAppGraph.translateText(
    input: String, route: HomeDiaryRoute.QuickTranslation,
): QuickTranslationResult {
    val local = if (input.length <= 150 && input.isPlausibleVocabularyDisplay() &&
        input.translationWords().joinToString(" ") { it.value } == input) lookupTranslationTerm(input) else null
    local?.standaloneTranslation(input)?.let { return it }
    return capturePassages(route.entryId, input, CaptureOrigin.DIARY, SourceContentShape.ARTICLE, route)
        .translationResult(route)
}

internal suspend fun ProductionAppGraph.loadTranslationInsight(
    request: InsightRequest, entryId: String,
): TranslationInsight {
    val owner = currentSessionOwner()
    val token = translationSession.accessToken ?: throw IOException("请先登录。")
    val body = JSONObject().put("commandId", request.commandId(entryId))
        .put("kind", request.kind.name).put("textEn", request.pair.english).put("textZh", request.pair.chinese)
    request.term?.let { body.put("termEn", it) }
    val response = translationTransport.execute(HttpRequest(
        "POST", "/api/v1/knowledge/translation-insight", body.toString(), mapOf("Authorization" to "Bearer $token"),
    ))
    if (owner != currentSessionOwner()) throw CancellationException("Account changed")
    if (response.statusCode != 200) {
        val code = runCatching { JSONObject(response.body).optJSONObject("error")?.optString("code") }.getOrNull()
        throw translationProblem(response.statusCode, code)
    }
    val json = JSONObject(response.body)
    require(json.getString("kind") == request.kind.name)
    fun value(name: String) = json.getString(name).trim().also { require(it.isNotBlank() && it != "null") }
    fun optional(name: String) = if (json.isNull(name)) null else json.optString(name).trim().ifBlank { null }
    fun pairs(name: String): List<TranslationPair> {
        val array = json.getJSONArray(name)
        return List(array.length()) { index ->
            val pair = array.getJSONObject(index)
            TranslationPair(pair.getString("textEn").trim(), pair.getString("textZh").trim())
        }.filter { it.english.isNotBlank() && it.chinese.isNotBlank() }
    }
    return when (request.kind) {
        InsightKind.GRAMMAR -> TranslationInsight.Grammar(value("titleZh"), value("patternEn"), value("usageZh"),
            pairs("parts").also { require(it.isNotEmpty()) }, pairs("variations"), pairs("replies"))
        else -> {
            val term = value("termEn")
            require(term.equals(request.term, ignoreCase = true))
            TranslationInsight.Lexical(TranslationPair(term, value("meaningZh")), VocabularyKind.valueOf(request.kind.name),
                optional("partOfSpeech"), optional("phonetic"), value("usageZh"),
                TranslationPair(value("exampleEn"), value("exampleZh")), pairs("collocations"), pairs("otherSenses"))
        }
    }
}
