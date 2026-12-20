package com.reallanguage.app.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared ink marks for Chinese and bilingual selection. The entire sentence owns the toggle. */
@Composable
internal fun SentenceCheck(selected: Boolean, enabled: Boolean) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier.size(19.dp).then(
            if (selected) Modifier.background(RlColor.Secondary, shape)
            else Modifier.border(1.25.dp, RlColor.BorderStrong.copy(alpha = if (enabled) 1f else .4f), shape),
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Color.White)
    }
}

@Composable
internal fun SentenceSelectionCount(selected: Int, modifier: Modifier = Modifier) {
    Text(
        "已选 $selected/3",
        modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        color = if (selected > 0) RlColor.Secondary else RlColor.TextSecondary,
        fontFamily = EditorialFont.Serif, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp,
    )
}
