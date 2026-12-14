package com.reallanguage.app.feature.knowledge.data

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.util.UUID
import java.util.Locale
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind
import com.reallanguage.app.feature.formation.domain.LearningTarget
import com.reallanguage.app.feature.formation.domain.LearningTargetType
import com.reallanguage.app.feature.formation.domain.isVocabularyBookEligible
import com.reallanguage.app.core.network.HttpRequest
import com.reallanguage.app.core.network.HttpTransport
import com.reallanguage.app.core.session.SessionRuntime
import com.reallanguage.app.feature.formation.data.FormationDatabase
import com.reallanguage.app.feature.knowledge.domain.KnowledgeStatus
import com.reallanguage.app.feature.knowledge.domain.VocabularyBookRepository
import com.reallanguage.app.feature.knowledge.domain.VocabularyLoadResult
import com.reallanguage.app.feature.knowledge.domain.VocabularyExample
import com.reallanguage.app.feature.knowledge.domain.VocabularySenseRecord
import com.reallanguage.app.feature.formation.domain.isPlausibleVocabularyDisplay
import com.reallanguage.app.feature.settings.domain.BasicVocabulary
import com.reallanguage.app.core.vocabulary.VocabularyCatalog
import com.reallanguage.app.core.vocabulary.AndroidVocabularyPoolPreference
import com.reallanguage.app.core.vocabulary.VocabularyPool
import com.reallanguage.app.core.vocabulary.bestMeaningMatch
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun interface CurrentVocabularyScopeSource {
    suspend fun load(): Set<String>?
}

class LocalFirstVocabularyScopeSource(
    private val runtime: SessionRuntime,
    private val preference: AndroidVocabularyPoolPreference,
    private val fallback: CurrentVocabularyScopeSource,
) : CurrentVocabularyScopeSource {
    override suspend fun load(): Set<String>? {
        val accountId = runtime.accountId ?: return null
        preference.read(accountId)?.let { return setOf(it.name) }
        val remote = fallback.load() ?: return null
        val selected = remote.singleOrNull() ?: return null
        if (!preference.write(accountId, selected)) return null
        return setOf(selected)
    }
}

class HttpCurrentVocabularyScopeSource(
    private val transport: HttpTransport,
    private val runtime: SessionRuntime,
) : CurrentVocabularyScopeSource {
    override suspend fun load(): Set<String>? {
        val token = runtime.accessToken ?: return null
        return try {
            val response = transport.execute(
                HttpRequest(
                    method = "GET",
                    path = "/api/v1/settings/current",
                    body = "",
                    headers = mapOf("Authorization" to "Bearer $token"),
                ),
            )
            if (response.statusCode != 200) return null
            val json = JSONObject(response.body)
            val basic = json.get("basicVocabulary")
            require(basic is String)
            val basicScope = BasicVocabulary.valueOf(basic)
            // The retired purpose-vocabulary array is intentionally ignored. Filtering is now
            // one indexed lookup against the single selected peer vocabulary pool.
            setOf(basicScope.name)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }
}

class AndroidVocabularyBookRepository(
    context: Context,
    private val runtime: SessionRuntime,
    @Suppress("UNUSED_PARAMETER") scopeSource: CurrentVocabularyScopeSource? = null,
    private val vocabularyCatalog: VocabularyCatalog? = null,
) : VocabularyBookRepository {
    constructor(
        context: Context,
        runtime: SessionRuntime,
        scopeSource: CurrentVocabularyScopeSource,
    ) : this(context, runtime, scopeSource, null)

    private val applicationContext = context.applicationContext
    private val ownerAccountId = runtime.accountId
    private val ownerAccountEpoch = runtime.accountEpoch

    private fun ownerIsActive() = ownerAccountId != null && runtime.accountId == ownerAccountId &&
        runtime.accountEpoch == ownerAccountEpoch && runtime.accessToken != null

    override suspend fun loadAllRecords(): VocabularyLoadResult = withContext(Dispatchers.IO) {

        val accountId = ownerAccountId ?: return@withContext VocabularyLoadResult.Failed
        if (!ownerIsActive()) return@withContext VocabularyLoadResult.Failed
        try {
            if (!ownerIsActive()) return@withContext VocabularyLoadResult.Failed
            FormationDatabase(applicationContext).use { helper ->
            val db = helper.readableDatabase
            val records = db.rawQuery(
                """
                select v.item_id,v.display,v.meaning_zh,v.status,v.verified_success_count,v.rowid,
                  coalesce((select group_concat(w.wordlist, '') from vocabulary_wordlists w where w.account_id=v.account_id and w.item_id=v.item_id),''),
                  (select count(*) from vocabulary_occurrences o where o.account_id=v.account_id and o.item_id=v.item_id and o.is_focus=1),
                  (select count(*) from vocabulary_occurrences o where o.account_id=v.account_id and o.item_id=v.item_id and o.is_focus=0),
                  v.phonetic,v.pronunciation_audio_id,v.representative_scene,p.kind
                from vocabulary_items v
                left join personal_vocabulary p on p.account_id=v.account_id and p.item_id=v.item_id
                where v.account_id=? and coalesce(p.removed,0)=0
                order by coalesce(p.rowid,0) desc,v.rowid desc
                """.trimIndent(),
                arrayOf(accountId),
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val itemId = cursor.getString(0)
                        val display = cursor.getString(1)
                        if (!display.isPlausibleVocabularyDisplay()) continue
                        val examples = db.rawQuery(
                            "select text_en,text_zh,audio_id from vocabulary_examples where account_id=? and item_id=? order by example_order",
                            arrayOf(accountId, itemId),
                        ).use { exampleCursor -> buildList {
                            while (exampleCursor.moveToNext()) add(VocabularyExample(exampleCursor.getString(0), exampleCursor.getString(1), exampleCursor.getString(2)))
                        } }
                        add(
                            VocabularySenseRecord(
                                senseId = itemId,
                                englishForm = display,
                                meaningZh = cursor.getString(2),
                                status = when (cursor.getString(3)) {
                                    "PENDING" -> KnowledgeStatus.NOT_STARTED
                                    "SELF_ASSESSED" -> KnowledgeStatus.TENTATIVE
                                    "VERIFIED" -> KnowledgeStatus.MASTERED
                                    "LEARNING" -> KnowledgeStatus.LEARNING
                                    else -> error("Unknown saved vocabulary status")
                                },
                                effectiveLearnedCount = cursor.getInt(4),
                                learningScopes = cursor.getString(6).split('').filter(String::isNotBlank).toSet(),
                                enteredOrder = cursor.getLong(5),
                                phonetic = cursor.optionalMetadata(9),
                                pronunciationText = cursor.optionalMetadata(10) ?: display,
                                representativeScene = cursor.optionalMetadata(11),
                                examples = examples,
                                focusOccurrenceCount = cursor.getInt(7),
                                contextOccurrenceCount = cursor.getInt(8),
                                kind = cursor.optionalMetadata(12)?.takeUnless { it == "UNKNOWN" }?.let(VocabularyKind::valueOf),
                            ),
                        )
                    }
                }
            }
            val catalogBound = if (vocabularyCatalog == null) records else records.map { record ->
                val match = vocabularyCatalog.find(record.englishForm).bestMeaningMatch(record.meaningZh)
                if (match == null) record else record.copy(
                    catalogSenseId = match.senseId,
                    learningScopes = match.pools.mapTo(linkedSetOf()) { it.name },
                    phonetic = record.phonetic ?: match.phonetic,
                )
            }
            if (ownerIsActive()) {
                VocabularyLoadResult.Ready(
                    currentScopes = emptySet(),
                    records = catalogBound,
                    longestHeadword = catalogBound.maxByOrNull { it.englishForm.length }?.englishForm.orEmpty(),
                )
            } else VocabularyLoadResult.Failed
        } } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { VocabularyLoadResult.Failed }
    }

    override suspend fun loadPage(query: String, limit: Int, offset: Int): VocabularyLoadResult {
        val saved = loadAllRecords() as? VocabularyLoadResult.Ready ?: return VocabularyLoadResult.Failed
        val records = saved.records.filter {
            it.englishForm.contains(query, ignoreCase = true) || it.meaningZh.contains(query, ignoreCase = true)
        }
        return saved.copy(records = records)
    }

    internal suspend fun contains(english: String, meaning: String): Boolean = withContext(Dispatchers.IO) {
        val owner = ownerAccountId ?: return@withContext false
        if (!ownerIsActive()) return@withContext false
        FormationDatabase(applicationContext).use { helper ->
            helper.readableDatabase.rawQuery(
                """select 1 from vocabulary_items v
                   left join personal_vocabulary p on p.account_id=v.account_id and p.item_id=v.item_id
                   where v.account_id=? and v.normalized_form=? and v.semantic_sense_key=?
                     and coalesce(p.removed,0)=0 limit 1""",
                arrayOf(owner, personalVocabularyKey(english), personalVocabularyKey(meaning)),
            ).use { it.moveToFirst() && ownerIsActive() }
        }
    }

    override suspend fun save(english: String, meaning: String, kind: VocabularyKind): Boolean = withContext(Dispatchers.IO) {
        val display = english.trim()
        val sense = meaning.trim()
        val target = LearningTarget("manual", "manual", display, sense, LearningTargetType.valueOf(kind.name))
        if (display.length !in 1..150 || sense.length !in 1..200 ||
            !display.isPlausibleVocabularyDisplay() || !target.isVocabularyBookEligible(display)
        ) return@withContext false
        val normalized = personalVocabularyKey(display)
        val key = personalVocabularyKey(sense)
        mutate { db, account ->
            val item = UUID.nameUUIDFromBytes(listOf("vocabulary", account, normalized, key).joinToString("\u001f").toByteArray()).toString()
            db.insertWithOnConflict("vocabulary_items", null, ContentValues().apply {
                put("account_id", account)
                put("item_id", item)
                put("normalized_form", normalized)
                put("semantic_sense_key", key)
                put("display", display)
                put("meaning_zh", sense)
                put("status", "PENDING")
                put("verified_success_count", 0)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            val actualId = db.rawQuery(
                "select item_id from vocabulary_items where account_id=? and normalized_form=? and semantic_sense_key=?",
                arrayOf(account, normalized, key),
            ).use { cursor -> check(cursor.moveToFirst()); cursor.getString(0) }
            db.markPersonalVocabulary(account, actualId, kind)
            db.execSQL("update personal_vocabulary set removed=0 where account_id=? and item_id=?", arrayOf(account, actualId))
        }
    }

    override suspend fun remove(itemId: String): Boolean = withContext(Dispatchers.IO) {
        mutate { db, account ->
            db.execSQL(
                "insert or ignore into personal_vocabulary(account_id,item_id,kind,removed) select account_id,item_id,'UNKNOWN',1 from vocabulary_items where account_id=? and item_id=?",
                arrayOf(account, itemId),
            )
            db.execSQL("update personal_vocabulary set removed=1 where account_id=? and item_id=?", arrayOf(account, itemId))
        }
    }

    private fun mutate(change: (SQLiteDatabase, String) -> Unit): Boolean {
        val account = ownerAccountId ?: return false
        if (!ownerIsActive()) return false
        return try {
            FormationDatabase(applicationContext).use { helper ->
                val db = helper.writableDatabase
                db.beginTransaction()
                try {
                    change(db, account)
                    check(ownerIsActive())
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}

private fun android.database.Cursor.optionalMetadata(index: Int): String? =
    if (isNull(index)) null else getString(index)?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("null", ignoreCase = true)
    }

internal fun personalVocabularyKey(value: String) = value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

internal fun SQLiteDatabase.markPersonalVocabulary(account: String, item: String, kind: VocabularyKind) {
    execSQL("insert or ignore into personal_vocabulary(account_id,item_id,kind) values(?,?,?)", arrayOf(account, item, kind.name))
    execSQL("update personal_vocabulary set kind=? where account_id=? and item_id=? and kind='UNKNOWN'", arrayOf(kind.name, account, item))
}
