package com.reallanguage.app.core.app

import android.content.Context
import com.reallanguage.app.core.session.SessionRuntime
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only the supported pair can be persisted. A temporary swap on the desk never writes this store. */
enum class DeskLanguage(val code: String, val label: String) {
    CHINESE("zh-CN", "简体中文"), ENGLISH("en", "英语");
    fun opposite() = if (this == CHINESE) ENGLISH else CHINESE
}

data class EntryPreferences(
    val source: DeskLanguage = DeskLanguage.CHINESE,
    val quickRecord: Boolean = false,
) {
    val target get() = source.opposite()
    fun select(language: DeskLanguage, original: Boolean) =
        copy(source = if (original) language else language.opposite())
}

internal class EntryPreferencesStore(context: Context, private val session: SessionRuntime) {
    private val owner = session.accountId
    private val epoch = session.accountEpoch
    private val prefs = context.applicationContext.getSharedPreferences("entry-preferences-v1", Context.MODE_PRIVATE)
    private val key = owner?.let { id ->
        MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
    }
    private fun current() = !owner.isNullOrBlank() && session.accountId == owner && epoch == session.accountEpoch

    fun read(): EntryPreferences {
        if (!current()) return EntryPreferences()
        val source = prefs.getString("$key.source", null)
        return EntryPreferences(DeskLanguage.entries.find { it.code == source } ?: DeskLanguage.CHINESE,
            prefs.getBoolean("$key.record", false))
    }

    suspend fun save(value: EntryPreferences) = withContext(Dispatchers.IO) {
        check(current())
        check(prefs.edit().putString("$key.source", value.source.code)
            .putBoolean("$key.record", value.quickRecord).commit())
        check(current())
    }
}
