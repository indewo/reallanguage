package com.reallanguage.app.feature.settings.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.app.DeskLanguage
import com.reallanguage.app.core.app.EntryPreferences
import com.reallanguage.app.core.designsystem.*

@Composable
internal fun LanguageDefaults(value: EntryPreferences, enabled: Boolean, change: (EntryPreferences) -> Unit) {
    var editingSource by remember { mutableStateOf<Boolean?>(null) }
    Text("默认翻译方向", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 6.dp))
    listOf(true, false).forEach { source ->
        HorizontalDivider(color = RlColor.Border.copy(alpha = .65f))
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (source) "原文语言" else "译文语言", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = { editingSource = source }, enabled = enabled, shape = RlShape.Small,
                modifier = Modifier.width(144.dp).testTag(if (source) "settings-source" else "settings-target"),
                contentPadding = PaddingValues(start = 12.dp, end = 6.dp),
                border = BorderStroke(1.dp, RlColor.Border)) {
                Text((if (source) value.source else value.target).label, Modifier.weight(1f),
                    fontFamily = EditorialFont.Serif, color = RlColor.Ink)
                Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tint = RlColor.Ink)
            }
        }
    }
    HorizontalDivider(color = RlColor.Border.copy(alpha = .65f))
    Text("在翻译页切换语言，不会改变这里的设置。", Modifier.padding(top = 10.dp),
        fontSize = 13.sp, color = RlColor.Ink.copy(alpha = .7f))
    editingSource?.let { source ->
        RlAlertDialog(onDismissRequest = { editingSource = null }, shape = RlShape.Small,
            containerColor = androidx.compose.ui.graphics.Color(0xfffcfaf6),
            title = { Text(if (source) "原文语言" else "译文语言", fontFamily = EditorialFont.Serif) },
            text = {
                Column {
                    DeskLanguage.entries.forEach { lang ->
                        val selected = lang == if (source) value.source else value.target
                        Row(Modifier.fillMaxWidth().clickable {
                            change(value.select(lang, source))
                            editingSource = null
                        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(lang.label, Modifier.weight(1f), fontFamily = EditorialFont.Serif, color = RlColor.Ink)
                            if (selected) Icon(Icons.Outlined.Check, "已选择", tint = SettingsOlive)
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { editingSource = null }) { Text("取消") } })
    }
}

@Composable
internal fun QuickRecordingDefault(value: EntryPreferences, enabled: Boolean, change: (EntryPreferences) -> Unit) {
    Image(painterResource(R.drawable.rl_practice_mic), null, Modifier.fillMaxWidth().height(70.dp))
    Row(Modifier.fillMaxWidth().testTag("settings-launch-record")
        .toggleable(value.quickRecord, enabled, Role.Switch) { change(value.copy(quickRecord = it)) },
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("打开应用时直接录音", style = MaterialTheme.typography.titleMedium)
            Text("录音结束后，可以转写成学习材料。", fontSize = 13.sp, color = RlColor.Ink.copy(alpha = .7f))
        }
        Switch(checked = value.quickRecord, onCheckedChange = null, enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = SettingsOlive,
                uncheckedTrackColor = androidx.compose.ui.graphics.Color(0xFFA99F8F),
                uncheckedThumbColor = androidx.compose.ui.graphics.Color.White,
                uncheckedBorderColor = androidx.compose.ui.graphics.Color.Transparent))
    }
    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = RlColor.Border.copy(alpha = .65f))
    Text("从后台切回应用时，继续上次的操作。", color = RlColor.Ink.copy(alpha = .7f), fontSize = 13.sp)
}
