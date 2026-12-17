package com.reallanguage.app.core.app

import android.content.Context
import com.reallanguage.app.feature.formation.data.FormationDatabase
import com.reallanguage.app.feature.home.domain.TRANSLATION_SOURCE_PREFIX
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class TranslationChapter(
    val chapterId: String,
    val archived: Boolean,
    val moduleId: String,
    val stepId: String,
)

/** The desk retains the original translation. Only an archived chapter starts a new attempt.
 * Deriving the successor from its predecessor keeps retries and recovered drafts on the same ID. */
internal fun HomeDiaryRoute.LearningTargets.translationDestination(
    findChapter: (String) -> TranslationChapter?,
): HomeDiaryRoute {
    var source = sourceEntryId
    val visited = mutableSetOf<String>()
    while (visited.add(source)) {
        val fixed = findChapter(source) ?: return if (source == sourceEntryId) this else copy(sourceEntryId = source)
        if (!fixed.archived) return HomeDiaryRoute.ResumeLearning(fixed.chapterId, fixed.moduleId, fixed.stepId)
        source = TRANSLATION_SOURCE_PREFIX + UUID.nameUUIDFromBytes("repeat:${fixed.chapterId}".toByteArray())
    }
    error("Invalid translation study history")
}

internal suspend fun HomeDiaryRoute.LearningTargets.translationDestination(
    context: Context,
    accountId: String,
): HomeDiaryRoute = withContext(Dispatchers.IO) {
    FormationDatabase(context.applicationContext).use { helper ->
        val database = helper.readableDatabase
        translationDestination { source ->
            database.rawQuery(
                """select c.chapter_id, a.chapter_id, coalesce(p.module_id,'LR-01'), coalesce(p.step_id,'entry')
                   from fixed_source_payloads s
                   join chapters c on c.account_id=s.account_id and c.flow_id=s.flow_id
                   left join chapter_archives a on a.account_id=c.account_id and a.chapter_id=c.chapter_id
                   left join learning_checkpoints p on p.account_id=c.account_id and p.chapter_id=c.chapter_id
                   where s.account_id=? and s.source_entry_id=?
                   order by a.chapter_id is not null, c.rowid desc limit 1""",
                arrayOf(accountId, source),
            ).use { row ->
                if (!row.moveToFirst()) null
                else TranslationChapter(row.getString(0), !row.isNull(1), row.getString(2), row.getString(3))
            }
        }
    }
}
