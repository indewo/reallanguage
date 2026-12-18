package com.reallanguage.app.feature.learning.presentation

import androidx.compose.runtime.Composable

/** Hints describe the next action. Never repeat an answer, user transcript or model output. */
internal data class ExerciseHint(
    val text: String,
    val pose: TutorPose = TutorPose.Point,
    val quiet: Boolean = false,
)

internal fun waitingHint(text: String) = ExerciseHint(text, TutorPose.Rest, quiet = true)
internal fun listeningHint(text: String) = ExerciseHint(text, TutorPose.Listen, quiet = true)
internal fun encouragement(text: String) = ExerciseHint(text, TutorPose.Encourage)
internal fun praise(text: String) = ExerciseHint(text, TutorPose.Praise)

@Composable
internal fun ExerciseTutor(hint: ExerciseHint) {
    TutorCue(hint.text, hint.pose, quiet = hint.quiet)
}
