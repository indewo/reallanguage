package com.reallanguage.app.core.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.domain.normalizedEnglishTypography
import com.reallanguage.app.feature.learning.presentation.StudyIllustration
import com.reallanguage.app.feature.learning.presentation.StudySheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.presentation.LearningAction
import com.reallanguage.app.feature.learning.presentation.TutorCue
import com.reallanguage.app.feature.learning.presentation.TutorPose
import com.reallanguage.app.core.session.SessionRuntime
import com.reallanguage.app.feature.formation.data.FormationDatabase
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal val chapterModules = (2..9).map { "LR-0$it" }
internal val chapterModuleLabels = chapterModules.zip(listOf("基础讲解", "朗读", "手写抄写", "音频听写",
    "整句会说", "句式会说", "完整书写", "场景回应")).toMap()

internal data class ChapterStudyPhase(val label: String, val modules: List<String>)

internal val chapterStudyPhases = listOf(
    ChapterStudyPhase("熟悉原句", listOf("LR-02", "LR-03", "LR-04", "LR-05")),
    ChapterStudyPhase("开口表达", listOf("LR-06", "LR-07")),
    ChapterStudyPhase("书写与应答", listOf("LR-08", "LR-09")),
)

internal fun chapterStudyPhase(module: String): ChapterStudyPhase =
    chapterStudyPhases.first { module in it.modules }

internal fun crossesStudyPhase(module: String, nextModule: String): Boolean =
    chapterStudyPhase(module) != chapterStudyPhase(nextModule)

internal data class ChapterPracticeRepetition(val defaultCount: Int, val unit: String, val maximum: Int = 5)

internal val chapterPracticeRepetitions = mapOf(
    "LR-02" to ChapterPracticeRepetition(2, "遍"),
    "LR-03" to ChapterPracticeRepetition(1, "遍"),
    "LR-04" to ChapterPracticeRepetition(2, "次"),
    "LR-05" to ChapterPracticeRepetition(2, "遍"),
    "LR-06" to ChapterPracticeRepetition(5, "轮"),
    "LR-07" to ChapterPracticeRepetition(2, "个场景"),
    "LR-08" to ChapterPracticeRepetition(1, "", maximum = 1),
    "LR-09" to ChapterPracticeRepetition(3, "轮", maximum = 3),
)

internal val defaultPracticeCounts = chapterPracticeRepetitions.mapValues { it.value.defaultCount }

internal data class ChapterStudySelection(
    val modules: Set<String>,
    val groupedOrder: Boolean,
    val repetitions: Map<String, Int> = emptyMap(),
) {
    fun count(module: String): Int? = repetitions[module]?.takeIf { it > 0 }
}

// Zero disables the automatic demonstration, never the explanation itself.
internal fun chapterPlanFor(counts: Map<String, Int>, hasPatterns: Boolean): ChapterStudySelection {
    val values = defaultPracticeCounts + counts
    val selected = chapterModules.filterTo(mutableSetOf()) { module ->
        module == "LR-02" || (values.getValue(module) > 0 && (module != "LR-07" || hasPatterns))
    }
    return ChapterStudySelection(selected, groupedOrder = true, repetitions = values)
}

internal fun ChapterStudySelection.displayCounts(): Map<String, Int> =
    defaultPracticeCounts.mapValues { (module, fallback) ->
        if (module !in modules && module != "LR-02") 0 else repetitions[module] ?: fallback
    }

// Estimates in half-minutes. Sum rounded stage durations so the total always matches the cards.
internal fun practiceDurations(chapter: FixedLearningChapter, patternCount: Int, counts: Map<String, Int>): List<Int> {
    val words = chapter.sentences.filter { it.isFocus }.map { sentence ->
        sentence.textEn.trim().split(Regex("\\s+")).size
    }
    fun duration(seconds: Double) = if (seconds <= 0) 0 else (seconds / 30).roundToInt().coerceAtLeast(1)
    val demo = counts.getValue("LR-02")
    val read = counts.getValue("LR-03")
    val copy = counts.getValue("LR-04")
    val dictate = counts.getValue("LR-05")
    val speak = counts.getValue("LR-06")
    val scenarios = counts.getValue("LR-07")
    val write = counts.getValue("LR-08")
    val reply = counts.getValue("LR-09")
    return listOf(
        duration(words.sumOf { w ->
            14 + demo * (1 + w * .4) + read * (6 + w * .75) + copy * (3 + w * 3) +
                if (dictate > 0) dictate * (1 + w * .55) + 7 + w * 1.6 else 0.0
        }),
        duration(words.sumOf { w ->
            if (speak > 0) (speak - 1) * (7 + w * .65) + 11 + w * .75 else 0.0
        } + patternCount * scenarios * 27),
        duration(words.sumOf { w -> write * (3 * (7 + 1.6 * w) + w * .55) + reply * (12 + w * .8) }),
    )
}

internal val defaultChapterStudySelection = ChapterStudySelection(chapterModules.toSet(), groupedOrder = false)

internal data class StudyMilestone(val module: String, val destination: HomeDiaryRoute, val fullPlan: Boolean,
    val sentence: FixedLearningSentence?)

@Composable
internal fun StudyMilestoneScreen(milestone: StudyMilestone, onContinue: () -> Unit, onBack: () -> Unit,
    onLater: (() -> Unit)? = null) {
    val next = milestone.destination as? HomeDiaryRoute.ResumeLearning
    val phase = chapterStudyPhase(milestone.module)
    TutorCue(
        text = when {
            next != null -> "接下来练「${chapterModuleLabels.getValue(next.moduleId)}」。"
            milestone.fullPlan -> "辛苦了！一起看看本章结果吧。"
            else -> "点「查看本章结果」，看看这次练了什么。"
        },
        pose = if (milestone.fullPlan && next == null) TutorPose.Praise else TutorPose.Encourage,
    )
    val message = if (next == null) {
        if (milestone.fullPlan) "一章练下来了，辛苦了！" else "练到这里，辛苦了！"
    } else "继续加油！"
    StudySheet(if (next == null) "本章收尾" else "阶段小结", onBack, onExit = null, footer = {
        onLater?.let { LearningAction("稍后继续", it) }
        LearningAction(next?.let { "进入${chapterModuleLabels.getValue(it.moduleId)}" } ?: "查看本章结果",
            onContinue, primary = true)
    }) {
        val art = when {
            next == null -> R.drawable.rl_v73_review_boundary_books
            phase == chapterStudyPhases[1] -> R.drawable.rl_practice_mic
            else -> R.drawable.rl_practice_book
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            StudyIllustration(art, phase.label, Modifier.fillMaxHeight().fillMaxWidth(.35f).padding(end = 10.dp),
                if (next == null) null else "已结束")
            VerticalDivider(Modifier.fillMaxHeight(.82f), color = RlColor.Border.copy(alpha = .55f))
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 26.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically)) {
                Text(message, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 28.sp,
                    lineHeight = 37.sp, fontWeight = FontWeight.Bold)
                milestone.sentence?.let { sentence ->
                    HorizontalDivider(color = RlColor.Border.copy(alpha = .55f))
                    Text(sentence.textEn.normalizedEnglishTypography(), color = RlColor.Ink,
                        fontFamily = EditorialFont.Serif, fontSize = 21.sp, lineHeight = 28.sp)
                    Text(sentence.textZh, color = RlColor.TextSecondary,
                        fontFamily = EditorialFont.Serif, fontSize = 16.sp, lineHeight = 22.sp)
                }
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

internal fun encodePracticeCounts(counts: Map<String, Int>): String =
    chapterPracticeRepetitions.keys.mapNotNull { module ->
        counts[module]?.let { count ->
            require(count in 0..chapterPracticeRepetitions.getValue(module).maximum)
            "$module:$count"
        }
    }.joinToString(",")

internal fun decodePracticeCounts(stored: String): Map<String, Int> = buildMap {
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
