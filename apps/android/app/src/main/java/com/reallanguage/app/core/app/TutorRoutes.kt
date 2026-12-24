package com.reallanguage.app.core.app

import com.reallanguage.app.feature.learning.presentation.TutorPose
import com.reallanguage.app.feature.review.domain.ReviewAbilityModule

internal data class TutorRoute(
    val text: String,
    val pose: TutorPose = TutorPose.Point,
    val quiet: Boolean = false,
)

/** Fallbacks only. The active screen knows the actual round, playback, recording and result. */
internal fun tutorRoute(route: HomeDiaryRoute): TutorRoute? = when (route) {
    is HomeDiaryRoute.SceneHome -> TutorRoute("选个最近想用英语聊的话题吧。", TutorPose.SceneChoice)
    is HomeDiaryRoute.SceneDirectDescription -> TutorRoute("想跟谁说话？想说什么？", TutorPose.Listen)
    is HomeDiaryRoute.SceneTypeSelection -> TutorRoute("想练一问一答就选对话，想讲件事就选短文。")
    is HomeDiaryRoute.SceneQuestions -> TutorRoute("选项里没有合适的？可以自己写。", TutorPose.Listen)
    is HomeDiaryRoute.SceneGeneration -> TutorRoute("我来把刚才的回答串起来。", TutorPose.Rest, quiet = true)
    is HomeDiaryRoute.EnglishGeneration -> TutorRoute("我来看看这几句用英语怎么说。", TutorPose.Rest, quiet = true)
    is HomeDiaryRoute.LearningTargets -> TutorRoute("我在找这几句里值得练的表达。", TutorPose.Rest, quiet = true)
    is HomeDiaryRoute.SceneChineseReview -> TutorRoute("读一遍，哪里跟你想说的不一样就改一下。")
    is HomeDiaryRoute.CaptureImport -> when (route.origin) {
        CaptureOrigin.SCREENSHOT -> TutorRoute("选好截图，记得核对识别出来的文字。")
        CaptureOrigin.AUDIO_IMPORT -> TutorRoute("选一段想用来练习的音频。")
        CaptureOrigin.AI_SCENE, CaptureOrigin.DIARY, CaptureOrigin.RECORDING -> null
    }
    HomeDiaryRoute.RecordingIntro -> TutorRoute("录音前，先看看录音会存在哪里。")
    is HomeDiaryRoute.RecordingConfirmation -> TutorRoute("可以先听一遍，再决定要不要转成文字。", quiet = true)
    is HomeDiaryRoute.TranscriptResult -> TutorRoute("人名和数字容易听错，再核对一下。")
    is HomeDiaryRoute.TranscriptionFailure -> TutorRoute("可以重新转写，不用重录。", TutorPose.Encourage)

    is HomeDiaryRoute.Bilingual, is HomeDiaryRoute.FocusSelection ->
        TutorRoute("挑一到三句你最想学会说的话。")
    is HomeDiaryRoute.EnglishConfirmation -> TutorRoute("哪种说法最贴近你的意思？")
    is HomeDiaryRoute.LearningTargetSelection -> if (route.targets.isEmpty()) {
        TutorRoute("想学哪个词，点一下原句里的词就行。")
    } else {
        TutorRoute("勾选想练的词和句式，也可以点原句里的词。")
    }
    is HomeDiaryRoute.FinalFix -> TutorRoute("再看一眼，句子和要练的内容都选好了吗？")
    is HomeDiaryRoute.ChapterLearning -> TutorRoute("点开每个阶段，就能调整这次练几遍。", TutorPose.Wave)

    // A restored lesson can enter any of these screens directly. Keep the fallback silent
    // until the screen can report whether it is already playing or capturing audio.
    is HomeDiaryRoute.ChapterExplanation -> TutorRoute("先看看这句话是怎么说的。", TutorPose.Rest, quiet = true)
    is HomeDiaryRoute.ExplanationReading -> TutorRoute("点一下不熟悉的词，看看它在这里的意思。", quiet = true)
    is HomeDiaryRoute.ReadSpeak -> TutorRoute("手指跟着单词走，边划边读。", TutorPose.Listen, quiet = true)
    is HomeDiaryRoute.Handwriting -> TutorRoute("照着原句写一遍，留意单词的拼法。", quiet = true)
    is HomeDiaryRoute.AudioDictation -> TutorRoute("先听完整句，再写下听到的内容。", TutorPose.Listen, quiet = true)
    is HomeDiaryRoute.ReadWriteCorrection -> TutorRoute("对照提示，把刚才没写对的地方再写一遍。", quiet = true)
    is HomeDiaryRoute.FullSentenceSpeaking -> TutorRoute("按自己的节奏，把整句话说出来。", TutorPose.Listen, quiet = true)
    is HomeDiaryRoute.PatternSpeaking -> TutorRoute("留意句子里哪部分能换成你自己的话。", TutorPose.Listen, quiet = true)
    is HomeDiaryRoute.CompleteWriting -> TutorRoute("看着中文，试着写出完整的英文。", quiet = true)
    is HomeDiaryRoute.SceneResponse -> TutorRoute("想象对方就在面前，你会怎么接话？", TutorPose.Listen, quiet = true)

    is HomeDiaryRoute.IncompleteLearning -> TutorRoute("有没练完的内容，可以从上次停下的地方继续。", TutorPose.Wave)
    is HomeDiaryRoute.ChapterSelection -> TutorRoute("下一章，你想先练哪一段？")
    is HomeDiaryRoute.CompletedStepReview -> TutorRoute("这里能回看之前的练习，返回就能接着练。", quiet = true)
    is HomeDiaryRoute.ChapterResult -> TutorRoute("辛苦了！看看这次练了哪些内容吧。", TutorPose.Encourage, quiet = true)
    HomeDiaryRoute.TodayReview -> TutorRoute("来看看今天有哪些句子可以再练练。", TutorPose.Wave)
    is HomeDiaryRoute.ReviewChapter -> TutorRoute("先想想当时的情景，还记得那句话吗？")
    is HomeDiaryRoute.ReviewAbilityExecution -> reviewTutorRoute(route.ability.module)
    is HomeDiaryRoute.ReviewResult -> TutorRoute("回顾辛苦了！来看看这次的结果吧。", TutorPose.Encourage, quiet = true)

    // No floating controls while capturing audio, waiting for navigation or asking for consent.
    is HomeDiaryRoute.ActiveRecording, is HomeDiaryRoute.MicrophonePermission,
    is HomeDiaryRoute.RecordingTranscription,
    is HomeDiaryRoute.SafetyCheck, is HomeDiaryRoute.SafetyHandlingLoading,
    is HomeDiaryRoute.SafetyHandling, is HomeDiaryRoute.ReviewPending,
    is HomeDiaryRoute.SemanticSplit, is HomeDiaryRoute.ChapterFormation,
    is HomeDiaryRoute.ResumeLearning, is HomeDiaryRoute.ChapterAbandonConfirmation -> null

    HomeDiaryRoute.Home, HomeDiaryRoute.VocabularyBook, HomeDiaryRoute.PatternBook,
    is HomeDiaryRoute.QuickTranslation, is HomeDiaryRoute.Input, is HomeDiaryRoute.Messages,
    is HomeDiaryRoute.ManualReviewResult, is HomeDiaryRoute.Account, is HomeDiaryRoute.Settings,
    is HomeDiaryRoute.SettingsEffect, is HomeDiaryRoute.Billing, is HomeDiaryRoute.Recharge,
    is HomeDiaryRoute.Refund, is HomeDiaryRoute.InsufficientBalance, is HomeDiaryRoute.LocalRecordings -> null
}

private fun reviewTutorRoute(module: ReviewAbilityModule): TutorRoute = when (module) {
    ReviewAbilityModule.WORD_MEANING -> TutorRoute("想想这个词在原句里是什么意思。", quiet = true)
    ReviewAbilityModule.PATTERN_WRITING -> TutorRoute("先想好句式，再把句子写完整。", quiet = true)
    ReviewAbilityModule.COMPLETE_WRITING -> TutorRoute("看中文，试着凭记忆写出整句。", quiet = true)
    ReviewAbilityModule.FULL_SENTENCE_SPEAKING -> TutorRoute("还记得这句话怎么说吗？", TutorPose.Listen, quiet = true)
    ReviewAbilityModule.PATTERN_SPEAKING -> TutorRoute("换个场景，试着用上这个句式。", TutorPose.Listen, quiet = true)
    ReviewAbilityModule.SCENE_RESPONSE -> TutorRoute("听听对方说了什么，再用英语回应。", TutorPose.Listen, quiet = true)
}

/** These screens put the guide inside the notebook. Single-sentence translation has its own desk. */
internal fun HomeDiaryRoute.usesPreparationSheet(): Boolean = when (this) {
    is HomeDiaryRoute.SceneHome, is HomeDiaryRoute.SceneDirectDescription,
    is HomeDiaryRoute.SceneTypeSelection, is HomeDiaryRoute.SceneQuestions,
    is HomeDiaryRoute.SceneGeneration, is HomeDiaryRoute.SceneChineseReview,
    is HomeDiaryRoute.Bilingual, is HomeDiaryRoute.FocusSelection,
    is HomeDiaryRoute.EnglishGeneration, is HomeDiaryRoute.EnglishConfirmation,
    is HomeDiaryRoute.LearningTargets -> true
    is HomeDiaryRoute.LearningTargetSelection ->
        sourceReturnRoute !is HomeDiaryRoute.QuickTranslation || chapters.sumOf { it.sentences.count { s -> s.isFocus } } != 1
    is HomeDiaryRoute.FinalFix ->
        sourceReturnRoute !is HomeDiaryRoute.QuickTranslation || chapters.sumOf { it.sentences.count { s -> s.isFocus } } != 1
    else -> false
}
