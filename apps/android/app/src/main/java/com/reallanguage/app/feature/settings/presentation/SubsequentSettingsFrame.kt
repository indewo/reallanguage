package com.reallanguage.app.feature.settings.presentation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.reallanguage.app.core.designsystem.*

@Composable
internal fun SubsequentSettingsFrame(
    modifier: Modifier = Modifier,
    scrollState: ScrollState,
    onBack: () -> Unit,
    backEnabled: Boolean,
    navigation: @Composable (horizontal: Boolean) -> Unit,
    note: @Composable (Modifier) -> Unit,
    footer: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    RlPaperBackground(modifier, showCornerCollage = false) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 20.dp)) {
            val wide = maxWidth >= 560.dp
            val sidebarWidth = maxOf(152.dp, (54 + 64 * LocalDensity.current.fontScale).dp)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (maxHeight < 400.dp) 4.dp else 10.dp)) {
                EditorialPageHeader("设置", onBack, backEnabled = backEnabled)
                if (wide) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.width(sidebarWidth).fillMaxHeight().verticalScroll(rememberScrollState()).testTag("subsequent-settings-sidebar")) { navigation(false) }
                    Column(Modifier.weight(2f).fillMaxHeight()
                        .shadow(3.dp, RlShape.Small)
                        .background(Color(0xFFFCFAF6), RlShape.Small)
                        .border(1.dp, RlColor.Border.copy(alpha = .65f), RlShape.Small)
                        .padding(horizontal = 14.dp, vertical = 10.dp).verticalScroll(scrollState).testTag("subsequent-settings-paper"), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
                } else {
                    navigation(true)
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState).padding(12.dp).testTag("subsequent-settings-paper"), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
                }
                footer()

            }
        }
    }
}
