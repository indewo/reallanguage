package com.reallanguage.app.core.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.EditorialPageHeader
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.presentation.LearningAction
import com.reallanguage.app.core.session.SessionRuntime
import com.reallanguage.app.feature.formation.data.FormationDatabase
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val chapterModules = (2..9).map { "LR-0$it" }
internal val chapterModuleLabels = chapterModules.zip(listOf("基础讲解", "朗读", "手写抄写", "音频听写",
    "整句会说", "句式会说", "完整书写", "场景回应")).toMap()

internal data class ChapterStudyPhase(val label: String, val modules: List<String>)

internal val chapterStudyPhases = listOf(
    ChapterStudyPhase("理解原句", listOf("LR-02", "LR-03")),
    ChapterStudyPhase("巩固原句", listOf("LR-04", "LR-05")),
    ChapterStudyPhase("复述与运用", listOf("LR-06", "LR-07", "LR-08", "LR-09")),
)

internal fun chapterStudyPhase(module: String): ChapterStudyPhase =
    chapterStudyPhases.first { module in it.modules }

internal fun crossesStudyPhase(chapter: FixedLearningChapter, focus: String, module: String, nextModule: String, grouped: Boolean): Boolean {
    if (chapterStudyPhase(module) == chapterStudyPhase(nextModule)) return false
    if (grouped) return true
    // Previously started chapters still alternate reading and copying by sentence.
    if (module == "LR-04" && nextModule == "LR-03") return false
    return module != "LR-03" || nextModule != "LR-04" ||
        chapter.sentences.lastOrNull { it.isFocus }?.sentenceId == focus
}

internal data class ChapterPracticeRepetition(val defaultCount: Int, val unit: String, val maximum: Int = 5)

internal val chapterPracticeRepetitions = mapOf(
    "LR-03" to ChapterPracticeRepetition(1, "遍"),
    "LR-04" to ChapterPracticeRepetition(2, "次"),
    "LR-05" to ChapterPracticeRepetition(2, "遍"),
    "LR-06" to ChapterPracticeRepetition(5, "轮"),
    "LR-07" to ChapterPracticeRepetition(2, "个场景"),
)

internal val defaultPracticeCounts = chapterPracticeRepetitions.mapValues { it.value.defaultCount }

internal data class ChapterStudySelection(
    val modules: Set<String>,
    val groupedOrder: Boolean,
    val repetitions: Map<String, Int> = emptyMap(),
) {
    fun count(module: String): Int? = repetitions[module]?.takeIf { it > 0 }
}

internal val defaultChapterStudySelection = ChapterStudySelection(chapterModules.toSet(), groupedOrder = false)

internal data class StudyMilestone(val module: String, val destination: HomeDiaryRoute, val fullPlan: Boolean)

@Composable
internal fun StudyMilestoneScreen(milestone: StudyMilestone, onContinue: () -> Unit, onBack: () -> Unit,
    onLater: (() -> Unit)? = null) {
    val next = milestone.destination as? HomeDiaryRoute.ResumeLearning
    val phase = chapterStudyPhase(milestone.module)
    val message = if (next == null) {
        if (milestone.fullPlan) "一章练下来了，辛苦了！" else "练到这里，辛苦了！"
    } else "继续加油！"
    RlPaperBackground(showCornerCollage = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            EditorialPageHeader(if (next == null) "本章收尾" else "阶段小结", onBack)
            Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (next != null) {
                        Text("${phase.label} · 已结束", color = RlColor.TextSecondary,
                            fontFamily = EditorialFont.Serif, fontSize = 15.sp)
                    }
                    Text(message, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 30.sp,
                        lineHeight = 42.sp, fontWeight = FontWeight.Bold)
                }
                val art = when {
                    next == null -> R.drawable.rl_v73_review_boundary_books
                    phase == chapterStudyPhases[1] -> R.drawable.rl_v73_learning_cassette
                    else -> R.drawable.rl_v73_learning_open_book
                }
                Image(painterResource(art), null, Modifier.weight(.7f).heightIn(max = 185.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                onLater?.let { LearningAction("稍后继续", it, Modifier.width(135.dp)) }
                LearningAction(next?.let { "进入${chapterModuleLabels.getValue(it.moduleId)}" } ?: "查看本章结果",
                    onContinue, Modifier.widthIn(min = 144.dp, max = 230.dp), primary = true)
            }
        }
    }
}

internal fun studyChapter(route: HomeDiaryRoute): FixedLearningChapter? = when (route) {
    is HomeDiaryRoute.ChapterExplanation -> route.chapter
    is HomeDiaryRoute.ExplanationReading -> route.chapter
    is HomeDiaryRoute.ReadSpeak -> route.chapter
    is HomeDiaryRoute.Handwriting -> route.chapter
    is HomeDiaryRoute.AudioDictation -> route.chapter
    is HomeDiaryRoute.ReadWriteCorrection -> route.chapter
    is HomeDiaryRoute.FullSentenceSpeaking -> route.chapter
    is HomeDiaryRoute.PatternSpeaking -> route.chapter
    is HomeDiaryRoute.CompleteWriting -> route.chapter
    is HomeDiaryRoute.SceneResponse -> route.chapter
    else -> null
}

internal class ChapterStudyPlans(context: Context, private val runtime: SessionRuntime) {
    private val context = context.applicationContext
    private val account = runtime.accountId
    private val epoch = runtime.accountEpoch
    private fun owner(): String = checkNotNull(account).also {
        check(runtime.accountId == it && runtime.accountEpoch == epoch && runtime.accessToken != null)
    }

    suspend fun load(chapterId: String): ChapterStudySelection? = withContext(Dispatchers.IO) {
        val account = owner()
        FormationDatabase(context).use { helper ->
            helper.readableDatabase.rawQuery(
                "select modules,grouped_order,repetition_counts from chapter_study_plans where account_id=? and chapter_id=?",
                arrayOf(account, chapterId),
            ).use {
                if (it.moveToFirst()) ChapterStudySelection(
                    it.getString(0).split(',').toSet(), it.getInt(1) != 0, decodePracticeCounts(it.getString(2)),
                )
                else null
            }
        }
    }

    suspend fun save(chapterId: String, plan: ChapterStudySelection) = withContext(Dispatchers.IO) {
        val account = owner()
        FormationDatabase(context).use { helper ->
            helper.writableDatabase.execSQL(
                "insert or ignore into chapter_study_plans(account_id,chapter_id,modules,grouped_order,repetition_counts) values(?,?,?,?,?)",
                arrayOf<Any>(account, chapterId, chapterModules.filter { it in plan.modules }.joinToString(","),
                    if (plan.groupedOrder) 1 else 0, encodePracticeCounts(plan.repetitions)),
            )
        }
    }

    suspend fun loadPracticeDefaults(): Map<String, Int> = withContext(Dispatchers.IO) {
        FormationDatabase(context).use { helper ->
            helper.readableDatabase.rawQuery(
                "select repetition_counts from chapter_practice_defaults where account_id=?", arrayOf(owner()),
            ).use { cursor ->
                if (cursor.moveToFirst()) defaultPracticeCounts + decodePracticeCounts(cursor.getString(0))
                else defaultPracticeCounts
            }
        }
    }

    suspend fun savePracticeDefaults(counts: Map<String, Int>) = withContext(Dispatchers.IO) {
        FormationDatabase(context).use { helper ->
            helper.writableDatabase.execSQL(
                "insert or replace into chapter_practice_defaults(account_id,repetition_counts) values(?,?)",
                arrayOf(owner(), encodePracticeCounts(counts)),
            )
        }
    }

    suspend fun markSkipped(chapterId: String) = withContext(Dispatchers.IO) {
        val account = owner()
        FormationDatabase(context).use { helper ->
            helper.writableDatabase.execSQL(
                "insert or ignore into chapter_study_plans(account_id,chapter_id,modules) values(?,?,?)",
                arrayOf(account, chapterId, chapterModules.joinToString(",")),
            )
            helper.writableDatabase.execSQL(
                "update chapter_study_plans set skipped=1 where account_id=? and chapter_id=?",
                arrayOf(account, chapterId),
            )
        }
    }

    suspend fun hasSkipped(chapterId: String): Boolean = withContext(Dispatchers.IO) {
        FormationDatabase(context).use { helper ->
            helper.readableDatabase.rawQuery(
                "select skipped from chapter_study_plans where account_id=? and chapter_id=?",
                arrayOf(owner(), chapterId),
            ).use { it.moveToFirst() && it.getInt(0) != 0 }
        }
    }
}

private fun encodePracticeCounts(counts: Map<String, Int>): String =
    chapterPracticeRepetitions.keys.mapNotNull { module ->
        counts[module]?.let { count ->
            require(count in 0..chapterPracticeRepetitions.getValue(module).maximum)
            "$module:$count"
        }
    }.joinToString(",")

private fun decodePracticeCounts(stored: String): Map<String, Int> = buildMap {
    stored.split(',').forEach { entry ->
        val module = entry.substringBefore(':')
        val count = entry.substringAfter(':', "").toIntOrNull()
        val maximum = chapterPracticeRepetitions[module]?.maximum
        if (count != null && maximum != null && count in 0..maximum) put(module, count)
    }
}

internal fun plannedLearningNext(
    chapter: FixedLearningChapter,
    focus: String,
    module: String,
    selected: Set<String>,
    returnRoute: HomeDiaryRoute,
    grouped: Boolean = false,
    patternFocuses: Set<String>? = null,
): HomeDiaryRoute {
    var candidate = nextLearningStep(chapter, focus, module, grouped)
    if (module == "LR-08") candidate = HomeDiaryRoute.ResumeLearning(chapter.chapterId, "LR-09", focus)
    while (candidate != null && (candidate.moduleId !in selected || (
            candidate.moduleId == "LR-07" && patternFocuses != null && candidate.stepId !in patternFocuses))) {
        val step = candidate.stepId ?: break
        candidate = if (candidate.moduleId == "LR-08") HomeDiaryRoute.ResumeLearning(chapter.chapterId, "LR-09", step)
            else nextLearningStep(chapter, step, candidate.moduleId, grouped)
    }
    return candidate ?: HomeDiaryRoute.ChapterResult(chapter, returnRoute = returnRoute)
}
