package com.reallanguage.app.core.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.EditorialPageHeader
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.feature.learning.presentation.LearningAction
import com.reallanguage.app.core.session.SessionRuntime
import com.reallanguage.app.feature.formation.data.FormationDatabase
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val chapterModules = (2..9).map { "LR-0$it" }
internal val chapterModuleLabels = chapterModules.zip(listOf("基础讲解", "朗读", "手写抄写", "音频听写",
    "整句会说", "句式会说", "完整书写", "场景回应")).toMap()

internal data class StudyMilestone(val module: String, val destination: HomeDiaryRoute, val fullPlan: Boolean)

@Composable
internal fun StudyMilestoneScreen(milestone: StudyMilestone, onContinue: () -> Unit, onBack: () -> Unit,
    onLater: (() -> Unit)? = null) {
    val next = milestone.destination as? HomeDiaryRoute.ResumeLearning
    val message = if (next == null) {
        if (milestone.fullPlan) "一章练下来了，辛苦了！" else "今天先练到这儿。"
    } else when (milestone.module) {
        "LR-02" -> "这句先记个大概就行。"
        "LR-03" -> "刚才那句，你读下来了。"
        "LR-04" -> "两遍都写完了，真棒！"
        "LR-05" -> "一整句听写下来，不容易。"
        "LR-06" -> "没看英文，你也开口说了。"
        "LR-07" -> "这个说法，你已经换着场景用过了。"
        "LR-08" -> "刚才那句英文，是你自己写出来的。"
        else -> "刚才那段对话，你接上了。"
    }
    RlPaperBackground(showCornerCollage = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            EditorialPageHeader(if (next == null) "本章收尾" else chapterModuleLabels.getValue(milestone.module), onBack)
            Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Text(message, Modifier.weight(1f), fontFamily = EditorialFont.Serif, fontSize = 30.sp, lineHeight = 42.sp)
                val art = when {
                    next == null -> R.drawable.rl_v73_review_boundary_books
                    milestone.module == "LR-05" -> R.drawable.rl_v73_learning_cassette
                    milestone.module == "LR-03" || milestone.module == "LR-06" -> R.drawable.rl_scene_response_microphone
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

    suspend fun load(chapterId: String): Set<String>? = withContext(Dispatchers.IO) {
        val account = owner()
        FormationDatabase(context).use { helper ->
            helper.readableDatabase.rawQuery(
                "select modules from chapter_study_plans where account_id=? and chapter_id=?",
                arrayOf(account, chapterId),
            ).use { if (it.moveToFirst()) it.getString(0).split(',').toSet() else null }
        }
    }

    suspend fun save(chapterId: String, modules: Set<String>) = withContext(Dispatchers.IO) {
        val account = owner()
        FormationDatabase(context).use { helper ->
            helper.writableDatabase.execSQL(
                "insert or ignore into chapter_study_plans(account_id,chapter_id,modules) values(?,?,?)",
                arrayOf(account, chapterId, chapterModules.filter { it in modules }.joinToString(",")),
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

internal fun plannedLearningNext(
    chapter: FixedLearningChapter,
    focus: String,
    module: String,
    selected: Set<String>,
    returnRoute: HomeDiaryRoute,
): HomeDiaryRoute {
    var candidate = nextLearningStep(chapter, focus, module)
    if (module == "LR-08") candidate = HomeDiaryRoute.ResumeLearning(chapter.chapterId, "LR-09", focus)
    while (candidate != null && candidate.moduleId !in selected) {
        val step = candidate.stepId ?: break
        candidate = if (candidate.moduleId == "LR-08") HomeDiaryRoute.ResumeLearning(chapter.chapterId, "LR-09", step)
            else nextLearningStep(chapter, step, candidate.moduleId)
    }
    return candidate ?: HomeDiaryRoute.ChapterResult(chapter, returnRoute = returnRoute)
}
