package com.reallanguage.app.feature.settings.presentation

import android.app.TimePickerDialog
import com.reallanguage.app.core.app.EntryPreferences
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mic
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import com.reallanguage.app.core.designsystem.EditorialFont
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.scale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.ui.platform.LocalDensity
import com.reallanguage.app.feature.billing.presentation.BillingAction
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlAlertDialog
import com.reallanguage.app.core.designsystem.RlPrimaryButton
import com.reallanguage.app.core.designsystem.RlShape
import com.reallanguage.app.core.designsystem.RlSpace
import java.time.LocalTime
import java.util.Locale
import com.reallanguage.app.feature.settings.domain.SettingsSaveProgress
import com.reallanguage.app.feature.learning.presentation.PracticeArrangement
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SubsequentSettingsScreen(
    state: SubsequentSettingsUiState,
    onAction: (SubsequentSettingsAction) -> Unit,
    modifier: Modifier = Modifier,
    onReminderEnableRequested: (() -> Unit)? = null,
    reminderSchedulingMessage: String? = null,
    practiceCounts: Map<String, Int>? = null,
    onPracticeCountChange: (String, Int) -> Unit = { _, _ -> },
    practiceChanged: Boolean = false,
    openPracticeSettings: Boolean = false,
    entryPreferences: EntryPreferences = EntryPreferences(),
    entryChanged: Boolean = false,
    onEntryChange: (EntryPreferences) -> Unit = {},
    onPracticeRetry: (() -> Unit)? = null,
    initialGroup: Int? = null,
    onGroupSelected: (Int) -> Unit = {},
) {
    var showUnsaved by remember { mutableStateOf(false) }
    val dirty = state.changed || practiceChanged || entryChanged
    val canSave = dirty && !state.saving && !state.loading && state.draft != null &&
        state.error != SubsequentSettingsError.VERSION_CONFLICT
    val requestReturn: () -> Unit = {
        if (!state.saving) {
            if (dirty) showUnsaved = true else onAction(SubsequentSettingsAction.ReturnRequested)
        }
    }
    BackHandler(onBack = requestReturn)
    if (showUnsaved) RlAlertDialog(
        onDismissRequest = { showUnsaved = false },
        title = { Text("保存修改？") },
        text = {
            Text(if (state.error == SubsequentSettingsError.VERSION_CONFLICT)
                stringResource(R.string.settings_version_conflict) else "当前设置尚未保存。")
        },
        confirmButton = { TextButton(enabled = canSave, onClick = { showUnsaved = false; onAction(SubsequentSettingsAction.SaveRequested) }) { Text("保存并返回") } },
        dismissButton = { Row { TextButton(onClick = { showUnsaved = false }) { Text("继续编辑") }; TextButton(onClick = { showUnsaved = false; onAction(SubsequentSettingsAction.ReturnRequested) }) { Text("放弃修改") } } },
    )
    val scrollState = rememberScrollState()
    var selectedGroup by rememberSaveable(openPracticeSettings) {
        mutableStateOf(initialGroup ?: if (openPracticeSettings) 3 else 4)
    }
    LaunchedEffect(selectedGroup) { scrollState.scrollTo(0) }
    val navigationEnabled = !state.loading && state.draft != null && !state.saving
    SubsequentSettingsFrame(
        modifier = modifier,
        scrollState = scrollState,
        onBack = requestReturn,
        backEnabled = !state.saving,
        navigation = { horizontal ->
            SubsequentSettingsNavigation(selectedGroup, navigationEnabled, horizontal) { index ->
                selectedGroup = index
                onGroupSelected(index)
            }
        },
        note = {},
        footer = {
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(color = RlColor.Border.copy(alpha = .5f), modifier = Modifier.padding(bottom = 6.dp))
                SettingsSaveStatus(state)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    Button(
                        enabled = canSave,
                        onClick = { onAction(SubsequentSettingsAction.SaveRequested) },
                        modifier = Modifier.width(156.dp).heightIn(min = 36.dp).testTag("subsequent-settings-save"), shape = RlShape.Small,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFAD583A)),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)) {
                        Text(stringResource(R.string.subsequent_settings_save), fontFamily = EditorialFont.Serif, fontSize = 15.sp, fontWeight = FontWeight.Normal)
                    }
                }
            }
        },    ) {
                when {
                    state.loading -> Text(stringResource(R.string.subsequent_settings_loading))
                    state.draft == null -> {
                        Text(stringResource(R.string.subsequent_settings_load_failed), color = MaterialTheme.colorScheme.error)
                        RlPrimaryButton(
                            text = stringResource(R.string.diary_retry),
                            enabled = true,
                            onClick = { onAction(SubsequentSettingsAction.RetryRequested) },
                        )
                    }
                    else -> CompositionLocalProvider(LocalSettingsEditorialPaper provides true, LocalContentColor provides RlColor.Ink) {
                        val typography = MaterialTheme.typography
                        MaterialTheme(typography = typography.copy(
                            titleMedium = typography.titleMedium.copy(fontFamily = EditorialFont.Serif, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
                            titleLarge = typography.titleLarge.copy(fontFamily = EditorialFont.Serif, fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
                            bodyMedium = typography.bodyMedium.copy(fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp),
                            bodyLarge = typography.bodyLarge.copy(fontFamily = EditorialFont.Serif, fontSize = 15.sp, lineHeight = 22.sp),
                            bodySmall = typography.bodySmall.copy(fontFamily = EditorialFont.Serif, fontSize = 12.sp, lineHeight = 18.sp),
                        )) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                            val initial = InitialSettingsUiState(draft = state.draft, submitting = state.saving || state.error == SubsequentSettingsError.VERSION_CONFLICT)
                            val bridge: (InitialSettingsAction) -> Unit = { action -> action.toSubsequent()?.let(onAction) }
                            when (selectedGroup) {
                                4 -> LanguageDefaults(entryPreferences, !initial.submitting, onEntryChange)
                                5 -> QuickRecordingDefault(entryPreferences, !initial.submitting, onEntryChange)
                                0 -> {
                                    EditorialExpressionBasics(initial, bridge)
                                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text("•", color = RlColor.ActionVivid)
                                        Text("补充表达偏好（选填）", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    }
                                    OutlinedTextField(value = state.draft.styleReference, onValueChange = { onAction(SubsequentSettingsAction.StyleReferenceChanged(it)) },
                                        enabled = !initial.submitting, modifier = Modifier.fillMaxWidth().height(84.dp).testTag("settings-style-reference"),
                                        minLines = 2, maxLines = 6, shape = RlShape.Small,
                                        placeholder = { Text("例如：清楚、自然、直接，像同事间交流一样。", fontFamily = EditorialFont.Serif, fontSize = 14.sp) },
                                        textStyle = TextStyle(fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp, color = RlColor.Ink),
                                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = RlColor.Border, focusedBorderColor = SettingsOlive,
                                            unfocusedContainerColor = Color.Transparent, focusedContainerColor = Color.Transparent))
                                }
                                1 -> EditorialVoiceSettings(initial, bridge)
                                2 -> ReminderPreferences(state, onAction, onReminderEnableRequested, reminderSchedulingMessage)
                                3 -> PracticePreferences(practiceCounts, onPracticeCountChange, onPracticeRetry, enabled = !initial.submitting)
                            }

                        }
                        }
                    }
                }
    }
}

@Composable
private fun SubsequentSettingsNavigation(selectedGroup: Int, enabled: Boolean, horizontal: Boolean, onSelected: (Int) -> Unit) {
    val labels = listOf("表达偏好", "朗读声音", "学习提醒", "练习设置", "翻译语言", "快捷录音")
    val ordered = listOf(4, 5, 0, 1, 2, 3).map { IndexedValue(it, labels[it]) }
    val fontScale = LocalDensity.current.fontScale
    val itemHeight = maxOf(34.dp, (22 * fontScale + 12).dp)
    @Composable fun Item(index: Int, label: String, modifier: Modifier) {
            Box(modifier.heightIn(min = itemHeight).settingsPaper(if (selectedGroup == index) SettingsOlive else SettingsPaper).testTag("subsequent-settings-navigation-$index")
                .selectable(selected = selectedGroup == index, enabled = enabled, role = Role.Tab, onClick = { onSelected(index) })) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(when (index) {
                        4 -> Icons.Outlined.Language
                        5 -> Icons.Outlined.Mic
                        0 -> Icons.Outlined.Edit
                        1 -> Icons.Outlined.Headphones
                        2 -> Icons.Outlined.NotificationsNone
                        else -> Icons.Outlined.Tune
                    }, null,
                        Modifier.size(20.dp), tint = if (selectedGroup == index) RlColor.OnPrimary else RlColor.Ink)
                    Text(label, color = if (selectedGroup == index) RlColor.OnPrimary else RlColor.Ink,
                        fontFamily = EditorialFont.Serif, fontSize = 16.sp, lineHeight = 22.sp)
                }
            }
    }
    val navigationModifier = Modifier.fillMaxWidth().testTag("subsequent-settings-navigation")
    if (horizontal) {
        BoxWithConstraints(navigationModifier) {
            val tabsPerRow = if (maxWidth >= (54 + 64 * fontScale).dp * 3 + 12.dp) 3 else 2
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ordered.chunked(tabsPerRow).forEach { tabs ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tabs.forEach { (index, label) -> Item(index, label, Modifier.weight(1f)) }
                    }
                }
            }
        }
    } else {
        Column(navigationModifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ordered.forEach { (index, label) -> Item(index, label, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun PracticePreferences(
    counts: Map<String, Int>?,
    onCountChanged: (String, Int) -> Unit,
    retry: (() -> Unit)?,
    enabled: Boolean,
) {
    if (retry != null) {
        androidx.compose.material3.TextButton(onClick = retry, enabled = enabled) {
            Text("无法读取练习安排，点此重试", color = RlColor.Ink)
        }
    } else if (counts == null) {
        Text("正在读取练习安排…", color = RlColor.TextSecondary)
    } else {
        PracticeArrangement(counts, enabled, onCountChanged,
            modifier = Modifier.fillMaxWidth().testTag("settings-practice-counts"))
    }
}

@Composable
private fun ReminderPreferences(
    state: SubsequentSettingsUiState,
    onAction: (SubsequentSettingsAction) -> Unit,
    onReminderEnableRequested: (() -> Unit)?,
    reminderSchedulingMessage: String?,
) {
    val draft = state.reminderDraft ?: return
    val editable = !state.saving && state.error != SubsequentSettingsError.VERSION_CONFLICT
    val context = LocalContext.current
    val label = stringResource(R.string.settings_daily_reminder)
    val timeLabel = stringResource(R.string.settings_reminder_time)
    val time = String.format(Locale.ROOT, "%02d:%02d", draft.time.hour, draft.time.minute)
    var showTimePicker by remember { mutableStateOf(false) }
    if (showTimePicker && editable) ReminderWheelTimeDialog(draft.time,
        onDismiss = { showTimePicker = false },
        onConfirm = { onAction(SubsequentSettingsAction.ReminderTimeChanged(it)); showTimePicker = false })
    Box(Modifier.fillMaxWidth().testTag("settings-daily-reminder")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(RlSpace.Space8),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RlSpace.Space16)) {
                Text("•", color = RlColor.ActionVivid)
                Text(label, Modifier.weight(1f), color = RlColor.Ink, style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = draft.enabled,
                    onCheckedChange = { enabled ->
                        if (enabled && onReminderEnableRequested != null) onReminderEnableRequested()
                        else onAction(SubsequentSettingsAction.ReminderEnabledChanged(enabled))
                    },
                    enabled = editable,
                    modifier = Modifier.scale(.8f).testTag("settings-reminder-enabled").semantics { contentDescription = label },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = RlColor.Surface,
                        checkedTrackColor = SettingsSelected,
                        uncheckedThumbColor = RlColor.TextSecondary,
                        uncheckedTrackColor = RlColor.PaperWarm,
                        uncheckedBorderColor = RlColor.Border,
                    ),
                )
            }
            HorizontalDivider(color = RlColor.Border.copy(alpha = .55f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RlSpace.Space16)) {
                Text("•", color = RlColor.ActionVivid)
                Text(timeLabel, Modifier.weight(1f), color = RlColor.Ink, style = MaterialTheme.typography.bodyLarge)
                TextButton(
                    enabled = editable,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings-reminder-time")
                        .semantics { contentDescription = "$timeLabel $time" },
                    onClick = { showTimePicker = true },
                ) { Text("$time  ›", color = RlColor.Ink, style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

@Composable
private fun SettingsSaveStatus(state: SubsequentSettingsUiState) {
    if (state.error != SubsequentSettingsError.SAVE_FAILED && state.error != SubsequentSettingsError.VERSION_CONFLICT) return
    val message = if (state.error == SubsequentSettingsError.VERSION_CONFLICT) R.string.settings_version_conflict
        else settingsSaveMessageResource(state.saveProgress, R.string.settings_save_failed)
    Text(stringResource(message),
        modifier = Modifier.fillMaxWidth().testTag("settings-save-status"),
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

internal fun settingsSaveMessageResource(progress: SettingsSaveProgress?, fallback: Int): Int = when {
        progress?.deviceSaved == false && progress.settingsSaved && progress.reminderSaved -> R.string.settings_device_save_failed
        progress?.partiallySaved == true && progress.settingsSaved -> R.string.settings_saved_reminder_unconfirmed
        progress?.reminderRequired == true && !progress.settingsRequired -> R.string.settings_reminder_save_unconfirmed
        progress?.reminderRequired == true && !progress.settingsSaved -> R.string.settings_mixed_save_unconfirmed
        else -> fallback
}

private fun InitialSettingsAction.toSubsequent(): SubsequentSettingsAction? = when (this) {
    is InitialSettingsAction.FormalityChanged -> SubsequentSettingsAction.FormalityChanged(level)
    is InitialSettingsAction.SlangChanged -> SubsequentSettingsAction.SlangChanged(enabled)
    is InitialSettingsAction.BasicVocabularyChanged -> SubsequentSettingsAction.BasicVocabularyChanged(vocabulary)
    is InitialSettingsAction.PurposeVocabularyChanged -> SubsequentSettingsAction.PurposeVocabularyChanged(vocabulary, selected)
    is InitialSettingsAction.StyleReferenceChanged -> SubsequentSettingsAction.StyleReferenceChanged(value)
    is InitialSettingsAction.VoiceChanged -> SubsequentSettingsAction.VoiceChanged(enabled)
    is InitialSettingsAction.AutoPlayChanged -> SubsequentSettingsAction.AutoPlayChanged(enabled)
    is InitialSettingsAction.SpeechSpeedChanged -> SubsequentSettingsAction.SpeechSpeedChanged(level)
    InitialSettingsAction.ContinueRequested,
    InitialSettingsAction.BackRequested,
    InitialSettingsAction.CompleteRequested -> null
}
