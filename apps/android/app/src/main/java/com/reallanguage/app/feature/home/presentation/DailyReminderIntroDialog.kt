package com.reallanguage.app.feature.home.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.core.designsystem.RlImmersiveDialogWindow
import com.reallanguage.app.feature.settings.presentation.FirstStepsAction
import com.reallanguage.app.feature.settings.presentation.FirstStepsInk
import com.reallanguage.app.feature.settings.presentation.FirstStepsPaper
import com.reallanguage.app.feature.settings.presentation.firstStepsIcon

@Composable
fun DailyReminderIntroDialog(
    state: DailyReminderIntroUiState,
    onAction: (DailyReminderIntroAction) -> Unit,
) {
    if (!state.visible) return
    Dialog(
        onDismissRequest = { if (!state.saving) onAction(DailyReminderIntroAction.NotNowRequested) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        RlImmersiveDialogWindow()
        DailyReminderIntroContent(state, onAction)
    }
}

@Composable
internal fun DailyReminderIntroContent(
    state: DailyReminderIntroUiState,
    onAction: (DailyReminderIntroAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val later = { onAction(DailyReminderIntroAction.NotNowRequested) }
    val slogan = stringResource(R.string.daily_reminder_slogan)
    FirstStepsPaper(
        title = stringResource(R.string.daily_reminder_page_title),
        art = R.drawable.rl_daily_reminder_calendar_collage_v2,
        modifier = modifier.testTag("daily-reminder-sheet"),
        fieldsModifier = Modifier.testTag("daily-reminder-main-panel"),
        caption = buildAnnotatedString {
            withStyle(SpanStyle(color = FirstStepsInk.Rust, fontWeight = FontWeight.SemiBold)) {
                append(slogan.substringBefore('\n'))
            }
            append('\n')
            append(slogan.substringAfter('\n'))
        },
        footer = { u ->
            FirstStepsAction(stringResource(R.string.settings_back), u, later,
                Modifier.testTag("daily-reminder-back"), enabled = !state.saving, back = true)
            Spacer(Modifier.weight(1f))
            FirstStepsAction(stringResource(R.string.daily_reminder_intro_not_now), u, later,
                Modifier.testTag("daily-reminder-not-now"), enabled = !state.saving, primary = false)
            FirstStepsAction(stringResource(if (state.error != null) R.string.diary_retry else R.string.daily_reminder_intro_enable),
                u, { onAction(if (state.error != null) DailyReminderIntroAction.RetryRequested
                    else DailyReminderIntroAction.EnableRequested) },
                Modifier.testTag("daily-reminder-enable"), enabled = !state.saving,
                icon = ReminderBell, iconModifier = Modifier.testTag("daily-reminder-notification-marker"))
        },
    ) { u ->
        val copy = stringResource(R.string.daily_reminder_intro_explanation)
        val size = (u.value * 1.96f).coerceAtLeast(15f).sp
        val gap = u * if (u <= 7.4.dp) 1.3f else 1.85f
        if (state.error != null) {
            Text(stringResource(R.string.daily_reminder_intro_failed), color = FirstStepsInk.Rust,
                fontSize = size, lineHeight = size * 1.45f)
            Spacer(Modifier.height(gap))
        }
        val heading = copy.substringBefore('\n')
        Text(buildAnnotatedString {
            append(heading)
            addStyle(SpanStyle(fontFamily = RlFont.Brand), 0, heading.substringBefore(' ').length)
            val start = heading.indexOf("最多提醒一次")
            if (start >= 0) addStyle(SpanStyle(color = FirstStepsInk.Rust, fontWeight = FontWeight.Bold),
                start, start + "最多提醒一次".length)
        }, fontSize = size * 1.23f, lineHeight = size * 2.03f, fontWeight = FontWeight.SemiBold)
        Text(copy.substringAfter('\n'), fontSize = size, lineHeight = size * 1.65f)
        Spacer(Modifier.height(gap))
        ReminderTimeline(u)
        Spacer(Modifier.height(gap))
        HorizontalDivider(thickness = .8.dp, color = FirstStepsInk.Rule)
        Row(Modifier.fillMaxWidth().padding(top = u * 1.45f).testTag("daily-reminder-permission-note"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u)) {
            Icon(ReminderPermission, null, Modifier.size(u * 2), tint = FirstStepsInk.Blue)
            val noteSize = (u.value * 1.55f).coerceAtLeast(if (u <= 7.4.dp) 12f else 13f).sp
            Text(stringResource(R.string.daily_reminder_intro_permission_timing) + "。你可以随时在设置中关闭。",
                Modifier.weight(1f).testTag("daily-reminder-settings-assurance"), color = FirstStepsInk.Soft,
                fontSize = noteSize, lineHeight = noteSize * 1.55f)
        }
    }
}

@Composable
private fun ReminderTimeline(u: Dp) {
    val size = (u.value * 1.58f).coerceAtLeast(13f)
    val iconSize = (size * 2.1f).dp
    Box(Modifier.fillMaxWidth().padding(horizontal = u * 4).testTag("daily-reminder-timeline")) {
        Canvas(Modifier.matchParentSize()) {
            val y = iconSize.toPx() / 2f
            drawLine(Color(0xFFA49A86), Offset(this.size.width / 6, y), Offset(this.size.width * 5 / 6, y),
                strokeWidth = .8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
        }
        Row(Modifier.fillMaxWidth()) {
            ReminderMoments.forEach { (icon, label, time) ->
                Column(Modifier.weight(1f).testTag("daily-reminder-time"),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * .7f)) {
                    Icon(icon, null, Modifier.background(Color(0xFFFCFAF3)).padding(horizontal = u)
                        .size(iconSize).testTag("daily-reminder-$time-icon"), tint = FirstStepsInk.Olive)
                    Text(label, fontSize = size.sp, lineHeight = size.sp * 1.3f)
                }
            }
        }
    }
}

private val ReminderBell = firstStepsIcon("Bell",
    "M12 3V2m-8 16h16c-2-2-2-5-2-8a6 6 0 0 0-12 0c0 3 0 6-2 8Zm6 3q2 2 4 0")
private val ReminderPermission = firstStepsIcon("Permission", "m12 2 8 3v6q0 7-8 11-8-4-8-11V5Zm-4 9 3 3 5-5")
private val ReminderMoments = listOf(
    Triple(firstStepsIcon("Morning",
        "M6 15a6 6 0 1 1 12 0M3 15h18M6 19h12M12 3v2M4 7l1.6 1.6M20 7l-1.6 1.6", 1.55f), "早晨", "morning"),
    Triple(firstStepsIcon("Daytime",
        "M6.7 12a5.3 5.3 0 1 0 10.6 0a5.3 5.3 0 1 0-10.6 0ZM12 1v2m0 18v2M1 12h2m18 0h2M4 4l1.6 1.6m12.8 12.8L20 20M4 20l1.6-1.6M18.4 5.6 20 4",
        1.55f), "白天", "daytime"),
    Triple(firstStepsIcon("Evening",
        "M10 3A9 9 0 1 0 21 14 9 9 0 0 1 10 3ZM18 3v5m2.5-2.5h-5", 1.55f), "晚上", "evening"),
)
