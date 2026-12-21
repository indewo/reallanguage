package com.reallanguage.app.feature.learning.data

import android.content.Context
import android.util.AtomicFile
import com.reallanguage.app.feature.formation.data.AndroidFixedSourcePayloadKeys
import java.io.File
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/** Device cache for synthesized examples only. Uses the account's revocable material key.
 * Access on IO dispatcher. The filename already includes account, text and voice revision. */
internal class SentencePlaybackCache(context: Context, account: String) {
    private val directory = File(context.cacheDir, "sentence-playback")
    private val keys = AndroidFixedSourcePayloadKeys()
    private val owner = MessageDigest.getInstance("SHA-256").digest(account.toByteArray())
        .joinToString("") { "%02x".format(it) }

    private fun file(id: String): File {
        require(id.matches(Regex("[a-f0-9]{64}")))
        return File(directory, id)
    }

    private fun binding(id: String) = "reallanguage/sentence-playback/v1/$id".toByteArray()

    fun read(id: String): ByteArray? = synchronized(lock) {
        val path = file(id)
        if (path.length() !in 29L..MAX_FILE) return null
        try {
            val key = keys.existing(owner, 1) ?: return null
            val data = path.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
            cipher.updateAAD(binding(id))
            cipher.doFinal(data, 12, data.size - 12).also { path.setLastModified(System.currentTimeMillis()) }
        } catch (_: Exception) {
            null
        }
    }

    fun save(id: String, audio: ByteArray) {
        if (audio.size < 44 || audio.size + 28L > MAX_FILE ||
            audio.decodeToString(0, 4) != "RIFF" || audio.decodeToString(8, 12) != "WAVE") return
        synchronized(lock) {
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, keys.createIfAbsent(owner, 1))
                require(cipher.iv.size == 12)
                cipher.updateAAD(binding(id))
                val encrypted = cipher.doFinal(audio)
                directory.mkdirs()
                val target = AtomicFile(file(id))
                val stream = target.startWrite()
                try {
                    stream.write(cipher.iv)
                    stream.write(encrypted)
                    target.finishWrite(stream)
                } catch (failure: Exception) {
                    target.failWrite(stream)
                    throw failure
                }
                var total = 0L
                directory.listFiles()?.sortedByDescending { it.lastModified() }?.forEach { entry ->
                    total += entry.length()
                    if (total > 64L * 1024 * 1024) entry.delete()
                }
            } catch (_: Exception) {
                // A full disk or unavailable key must not interrupt online playback.
            }
        }
    }

    private companion object {
        val lock = Any()
        const val MAX_FILE = 16L * 1024 * 1024 + 28
    }
}
