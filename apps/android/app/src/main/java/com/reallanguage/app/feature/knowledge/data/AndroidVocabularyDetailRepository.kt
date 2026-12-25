package com.reallanguage.app.feature.knowledge.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.reallanguage.app.core.network.HttpRequest
import com.reallanguage.app.core.network.HttpTransport
import com.reallanguage.app.core.session.DeletedAccountLocalAccess
import com.reallanguage.app.core.session.SessionRuntime
import com.reallanguage.app.feature.formation.data.AndroidFormationPayloadKeys
import com.reallanguage.app.feature.formation.data.FormationDatabase
import com.reallanguage.app.feature.formation.data.FormationPayloadCipher
import com.reallanguage.app.feature.formation.data.FormationPayloadIdentity
import com.reallanguage.app.feature.formation.data.FormationPayloadOwner
import com.reallanguage.app.feature.formation.data.fixedSourceAccountHash
import com.reallanguage.app.feature.knowledge.domain.VocabularySenseRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal data class VocabularySource(val en: String, val zh: String, val saved: Boolean)

internal data class VocabularyMnemonic(val kind: String, val caption: String)

internal data class VocabularyDetail(
    val commandId: String,
    val partOfSpeech: String?,
    val phonetic: String?,
    val source: VocabularySource,
    val usagePattern: String,
    val usageZh: String,
    val exampleEn: String,
    val exampleZh: String,
    val notes: List<String>,
    val memory: VocabularyMnemonic?,
    val contextualMeaning: String? = null,
)

internal data class VocabularyArtwork(val bitmap: ImageBitmap, val memory: VocabularyMnemonic)

internal enum class VocabularyDetailFailure { RETRY, PROCESSING, EXPIRED, INVALID_RESULT, RECONCILIATION, BALANCE, UNAVAILABLE }

internal sealed interface VocabularyDetailResult<out T> {
    data class Ready<T>(val value: T) : VocabularyDetailResult<T>
    data class Failed(val reason: VocabularyDetailFailure) : VocabularyDetailResult<Nothing>
}

internal class AndroidVocabularyDetailRepository(
    context: Context,
    private val transport: HttpTransport,
    private val runtime: SessionRuntime,
    private val catalog: com.reallanguage.app.core.vocabulary.VocabularyCatalog? = null,
) {
    private val context = context.applicationContext
    private val owner = runtime.accountId
    private val epoch = runtime.accountEpoch
    private val cipher = FormationPayloadCipher(AndroidFormationPayloadKeys(), maxPlaintextBytes = MAX_IMAGE_JSON)

    private fun ownerActive(): Boolean =
        owner != null && runtime.accountId == owner && runtime.accountEpoch == epoch &&
            runtime.accessToken != null && DeletedAccountLocalAccess.allowsAccount(owner)

    // Never change the saved gloss or the server cache identity. Only supplement
    // a foreign-language gloss if both independent translations agree.
    private suspend fun enrich(sense: VocabularySenseRecord, detail: VocabularyDetail): VocabularyDetail {
        if (catalog == null || sense.meaningZh.any { it in '一'..'鿿' }) return detail
        val candidates = try {
            catalog.find(sense.englishForm)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            return detail
        }
        val matches = candidates.flatMap { it.meaningZh.split(Regex("[，、；,;\\s]+")) }
            .filter { it.length >= 2 && it.all { ch -> ch in '一'..'鿿' } &&
                it in detail.source.zh && it in detail.exampleZh }.distinct()
        return detail.copy(contextualMeaning = matches.singleOrNull())
    }

    suspend fun load(sense: VocabularySenseRecord, regenerate: Boolean): VocabularyDetailResult<VocabularyDetail> =
        runRequest {
            val account = checkNotNull(owner)
            val source = savedSource(account, sense.senseId)
            val request = JSONObject()
                .put("termEn", sense.englishForm.cleanLine())
                .put("meaningZh", sense.meaningZh.cleanLine())
            sense.partOfSpeech.cleanLine().takeIf { it.isNotEmpty() }?.let { request.put("partOfSpeech", it) }
            source?.let { request.put("sourceEn", it.en).put("sourceZh", it.zh) }
            val cacheKey = fixedSourceAccountHash("v2:${sense.senseId}:$request")
            val commandFile = "$cacheKey.request"
            val command = synchronized(cacheLock) {
                val previous = if (regenerate) null else read(account, commandFile, 40)?.let {
                    runCatching { UUID.fromString(it).toString() }.getOrNull()
                }
                previous ?: UUID.randomUUID().toString().also { write(account, commandFile, it) }
            }
            if (!regenerate) {
                read(account, "$cacheKey.detail", MAX_TEXT_JSON)?.let { cached ->
                    val detail = runCatching {
                        JSONObject(cached).takeIf { it.getString("commandId") == command }
                            ?.let { decodeDetail(it, command, source) }
                    }.getOrNull()
                    detail?.let { return@runRequest VocabularyDetailResult.Ready(enrich(sense, it)) }
                }
            }
            val payload = post("/api/v1/knowledge/vocabulary-detail", request.put("commandId", command))
            val detail = checkNotNull(decodeDetail(payload, command, source))
            write(account, "$cacheKey.detail", payload.put("commandId", command).toString())
            VocabularyDetailResult.Ready(enrich(sense, detail))
        }

    suspend fun loadImage(commandId: String): VocabularyDetailResult<VocabularyArtwork> = runRequest {
        val account = checkNotNull(owner)
        val imageKey = "${UUID.fromString(commandId)}.image"
        read(account, imageKey, MAX_IMAGE_JSON)?.let { cached ->
            runCatching { decodeImage(JSONObject(cached)) }.getOrNull()?.let {
                return@runRequest VocabularyDetailResult.Ready(it)
            }
        }
        val payload = post("/api/v1/vocabulary/word-detail/image", JSONObject().put("detailCommandId", commandId))
        val image = checkNotNull(decodeImage(payload))
        write(account, imageKey, payload.toString())
        VocabularyDetailResult.Ready(image)
    }

    private fun savedSource(account: String, itemId: String): VocabularySource? =
        FormationDatabase(context).use { helper ->
            helper.readableDatabase.rawQuery(
                """
                select s.text_en, s.text_zh
                from vocabulary_occurrences o join fixed_sentences s
                  on s.account_id=o.account_id and s.chapter_id=o.chapter_id and s.unit_id=o.sentence_id
                where o.account_id=? and o.item_id=?
                order by o.is_focus desc, o.rowid desc
                """.trimIndent(),
                arrayOf(account, itemId),
            ).use source@ { cursor ->
                while (cursor.moveToNext()) {
                    val en = cursor.getString(0).trim()
                    val zh = cursor.getString(1).trim()
                    if (en.length in 1..520 && zh.length in 1..520) return@source VocabularySource(en, zh, saved = true)
                }
                null
            }
        }

    private suspend fun post(path: String, body: JSONObject): JSONObject {
        check(ownerActive())
        val token = checkNotNull(runtime.accessToken)
        val response = transport.execute(HttpRequest("POST", path, body.toString(), mapOf("Authorization" to "Bearer $token")))
        check(ownerActive())
        if (response.statusCode !in 200..299) {
            val code = runCatching {
                val body = JSONObject(response.body)
                body.optJSONObject("error")?.optString("code") ?: body.optString("code")
            }.getOrDefault("")
            throw VocabularyRequestException(
                when {
                    response.statusCode == 402 -> VocabularyDetailFailure.BALANCE
                    response.statusCode == 409 && code == "AI_OPERATION_PROCESSING" -> VocabularyDetailFailure.PROCESSING
                    response.statusCode == 409 && code == "AI_CHARGE_RECONCILIATION_REQUIRED" -> VocabularyDetailFailure.RECONCILIATION
                    response.statusCode == 410 && code == "AI_OPERATION_EXPIRED" -> VocabularyDetailFailure.EXPIRED
                    response.statusCode == 502 && code == "AI_OUTPUT_BUSINESS_INVALID" -> VocabularyDetailFailure.INVALID_RESULT
                    response.statusCode == 404 || response.statusCode == 501 -> VocabularyDetailFailure.UNAVAILABLE
                    else -> VocabularyDetailFailure.RETRY
                },
            )
        }
        return JSONObject(response.body)
    }

    private suspend fun <T> runRequest(
        work: suspend () -> VocabularyDetailResult<T>,
    ): VocabularyDetailResult<T> = withContext(Dispatchers.IO) {
        try {
            check(ownerActive())
            work().also { check(ownerActive()) }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: VocabularyRequestException) { VocabularyDetailResult.Failed(failure.reason) }
        catch (_: Exception) { VocabularyDetailResult.Failed(VocabularyDetailFailure.RETRY) }
    }

    private fun read(account: String, key: String, limit: Int): String? = synchronized(cacheLock) {
        runCatching {
            cacheFile(account, key).openRead().use { input ->
                if (input.available() !in 1..limit + 1024) null
                else cipher.decrypt(cacheIdentity(account, key), input.readBytes())?.toString(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    private fun write(account: String, key: String, content: String) = synchronized(cacheLock) {
        check(ownerActive())
        val asset = cacheFile(account, key)
        val encrypted = cipher.encrypt(cacheIdentity(account, key), content.toByteArray(Charsets.UTF_8))
        check(ownerActive())
        val stream = asset.startWrite()
        try {
            stream.write(encrypted)
            check(ownerActive())
            asset.finishWrite(stream)
        } catch (failure: Exception) {
            asset.failWrite(stream)
            throw failure
        }
    }

    private fun cacheFile(account: String, key: String): AtomicFile =
        AtomicFile(File(accountVocabularyDetailsDirectory(context.noBackupFilesDir, account), key))

    private fun cacheIdentity(account: String, key: String) =
        FormationPayloadIdentity(FormationPayloadOwner(fixedSourceAccountHash(account), "vocabulary-detail:$key"), 0, 1)

    private fun decodeDetail(json: JSONObject, commandId: String, saved: VocabularySource?): VocabularyDetail? = runCatching {
        val source = VocabularySource(
            json.getString("sourceEn"), json.getString("sourceZh"), json.getString("sourceKind") == "SAVED",
        )
        check(saved?.let { it == source } ?: !source.saved)
        val memory = json.optJSONObject("memory")
        val notes = json.getJSONArray("notesZh")
        VocabularyDetail(
            commandId = commandId,
            partOfSpeech = json.optDetailString("partOfSpeech"),
            phonetic = json.optDetailString("phonetic"),
            source = source,
            usagePattern = json.getString("usagePattern"),
            usageZh = json.getString("usageZh"),
            exampleEn = json.getString("exampleEn"),
            exampleZh = json.getString("exampleZh"),
            notes = List(notes.length(), notes::getString),
            memory = memory?.let { mnemonic(it.getString("kind"), it.getString("captionZh")) },
        )
    }.getOrNull()

    private fun decodeImage(json: JSONObject): VocabularyArtwork? = runCatching {
        check(json.getString("mimeType") in setOf("image/png", "image/jpeg", "image/webp"))
        val memory = mnemonic(json.getString("memoryKind"), json.getString("captionZh"))
        val encoded = json.getString("imageBase64")
        check(encoded.length in 1..MAX_IMAGE_JSON - 1000)
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        check(bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
        val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }))
        VocabularyArtwork(bitmap.asImageBitmap(), memory)
    }.getOrNull()

    private fun mnemonic(kind: String, caption: String): VocabularyMnemonic {
        require(kind in setOf("SOUND", "MEANING") && caption.isNotBlank())
        return VocabularyMnemonic(kind, caption)
    }

    private fun JSONObject.optDetailString(key: String) = if (isNull(key)) null else getString(key).takeIf { it.isNotBlank() }
    private fun String.cleanLine() = replace(Regex("\\s+"), " ").trim()
    private class VocabularyRequestException(val reason: VocabularyDetailFailure) : Exception()
    private companion object {
        const val MAX_TEXT_JSON = 32 * 1024
        const val MAX_IMAGE_JSON = 4_195_304
        val cacheLock = Any()
    }
}

internal fun accountVocabularyDetailsDirectory(base: File, account: String): File =
    File(File(base, "vocabulary-details"), fixedSourceAccountHash(account))
