package com.reallanguage.app.feature.auth.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlSpace
import com.reallanguage.app.R

@Composable
fun AgeIneligibleScreen(
    onReturnToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shortLandscape = LocalConfiguration.current.screenHeightDp < 390
    AuthResponsivePage(modifier, sheetModifier = Modifier.testTag("age-paper-sheet"), illustration = { AgeEditorialIntro(it.testTag("age-editorial-intro")) }) { wide ->
      Column(Modifier.fillMaxWidth().offset(x = if (wide) (-23).dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.widthIn(max = 310.dp).fillMaxWidth().padding(top = if (wide && !shortLandscape) 52.dp else 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.weight(1f).height(.7.dp).background(RlColor.Border))
            Image(painterResource(R.drawable.rl_mustard_botanical_seal), null, Modifier.size(39.dp))
            Box(Modifier.weight(1f).height(.7.dp).background(RlColor.Border))
        }
        Text(stringResource(R.string.auth_age_ineligible), color = RlColor.Ink, fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif, fontWeight = FontWeight.Bold, fontSize = if (shortLandscape) 29.sp else if (wide) 36.sp else 34.sp, lineHeight = if (shortLandscape) 36.sp else if (wide) 46.sp else 44.sp)
        Image(com.reallanguage.app.core.designsystem.editorialUnderlinePainter(), null, Modifier.width(124.dp).height(8.dp), contentScale = ContentScale.FillBounds)
        Text(stringResource(R.string.auth_age_ineligible_explanation), color = RlColor.Ink, fontSize = 14.sp, lineHeight = 23.sp)
        Text(stringResource(R.string.auth_age_ineligible_follow_up), color = RlColor.TextSecondary, fontSize = 14.sp, lineHeight = 23.sp)
        EditorialRoundedAction(stringResource(R.string.auth_return_to_login), true, onReturnToLogin,
            Modifier.padding(top = if (wide && !shortLandscape) 16.dp else 4.dp).widthIn(max = 272.dp).fillMaxWidth().heightIn(min = 48.dp).testTag("age-return-action"))
      }
    }
}

@Composable
private fun AgeEditorialIntro(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        Image(
            painter = painterResource(R.drawable.rl_v73_age_collage),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .fillMaxHeight(.74f),
            contentScale = ContentScale.FillBounds,
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 24.dp, top = 24.dp),
        ) {
            Text(
                text = "RealLanguage",
                color = RlColor.Ink,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif,
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                ),
            )
            Image(
                painter = com.reallanguage.app.core.designsystem.editorialUnderlinePainter(),
                contentDescription = null,
                modifier = Modifier.padding(top = 5.dp).width(38.dp).height(5.dp),
                contentScale = ContentScale.FillBounds,
            )
        }
        Box(
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 24.dp, y = (-38).dp)
                .width(minOf(240.dp * fontScale, maxWidth * .85f)).height(238.dp * fontScale).testTag("age-admission-guide").graphicsLayer(rotationZ = -4f),
        ) {
            Image(
                painter = painterResource(R.drawable.rl_vertical_torn_paper_card),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
            Column(
                modifier = Modifier.align(Alignment.Center).padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RlSpace.Space8),
            ) {
                Text(
                    text = "ADMISSION GUIDE",
                    color = RlColor.TextSecondary,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 17.sp, letterSpacing = 1.sp),
                )
                Box(Modifier.width(146.dp).height(1.dp).background(RlColor.Border))
                Text(
                    text = "适用年龄",
                    color = RlColor.Ink,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif,
                        fontSize = 18.sp,
                        lineHeight = 25.sp,
                    ),
                )
                Text(
                    text = "14+",
                    color = RlColor.ActionVivid,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif,
                        fontSize = 68.sp,
                        lineHeight = 70.sp,
                    ),
                )
                Text(
                    text = "岁及以上",
                    color = RlColor.Ink,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif, fontSize = 17.sp, lineHeight = 24.sp),
                )
            }
            Image(
                painter = painterResource(R.drawable.rl_black_binder_clip),
                contentDescription = null,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = (-24).dp)
                    .width(60.dp).height(70.dp),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

enum class EmailVerificationStatus {
    WAITING,
    VERIFIED,
    FAILED,
    RESEND_COOLDOWN,
}

data class EmailVerificationUiState(
    val email: String,
    val status: EmailVerificationStatus,
    val resendCooldownSeconds: Int? = null,
    val resending: Boolean = false,
    val submitError: AuthSubmitError? = null,
)

sealed interface EmailVerificationAction {
    data object ResendRequested : EmailVerificationAction
    data object ChangeEmailRequested : EmailVerificationAction
}

sealed interface EmailVerificationEffect {
    data object OpenRegistration : EmailVerificationEffect
    data object CompleteRegistration : EmailVerificationEffect
}

@Composable
fun EmailVerificationScreen(
    state: EmailVerificationUiState,
    onAction: (EmailVerificationAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shortLandscape = LocalConfiguration.current.screenHeightDp < 390
    AuthResponsivePage(modifier, leftFraction = .41f, sheetModifier = Modifier.testTag("email-verification-paper-sheet"), sheetArtwork = { wide ->
        if (wide) {
            Image(painterResource(R.drawable.rl_email_paper_plane_path), null, Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 80.dp).width(96.dp).height(130.dp), contentScale = ContentScale.Fit)
            Image(painterResource(R.drawable.rl_email_dried_flower), null, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 15.dp).width(60.dp).height(150.dp), contentScale = ContentScale.Fit)
        }
    }, illustration = { EmailVerificationEditorial(state, it.testTag("email-verification-editorial")) }) { wide ->
      Column(Modifier.widthIn(max = 255.dp).fillMaxWidth().padding(top = if (wide && !shortLandscape) 28.dp else 0.dp).offset(x = if (wide) (-21).dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (wide) 0.dp else 10.dp)) {
        Image(painterResource(R.drawable.rl_email_postal_header), null, Modifier.width(105.dp).height(40.dp), contentScale = ContentScale.Fit)
        Text("验证你的邮箱", color = RlColor.Ink, fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif, fontWeight = FontWeight.Bold, fontSize = if (shortLandscape) 25.sp else if (wide) 30.sp else 27.sp, lineHeight = if (shortLandscape) 32.sp else if (wide) 40.sp else 36.sp)
        Image(com.reallanguage.app.core.designsystem.editorialUnderlinePainter(), null, Modifier.width(118.dp).height(7.dp), contentScale = ContentScale.FillBounds)
        Text(state.email, Modifier.padding(top = if (wide) 4.dp else 0.dp), color = RlColor.Ink, fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp)
        Text(state.status.primaryMessage(state.resendCooldownSeconds), color = state.status.messageColor(), fontSize = 13.sp, lineHeight = 22.sp)
        Box(Modifier.fillMaxWidth().padding(vertical = if (wide) 9.dp else 0.dp).height(.7.dp).background(RlColor.Border))
        Text("没有收到？你可以重新发送，或更换邮箱。", color = RlColor.TextSecondary, fontSize = 12.sp, lineHeight = 20.sp)
        state.submitError?.let { Text(it.message(), color = RlColor.Error) }
        EditorialRoundedAction(stringResource(R.string.auth_resend),
            state.status != EmailVerificationStatus.RESEND_COOLDOWN && state.status != EmailVerificationStatus.VERIFIED && !state.resending,
            { onAction(EmailVerificationAction.ResendRequested) }, Modifier.padding(top = if (wide) 11.dp else 0.dp).widthIn(max = 214.dp).fillMaxWidth().testTag("email-verification-resend"))
        TextButton({ onAction(EmailVerificationAction.ChangeEmailRequested) }, enabled = !state.resending, modifier = Modifier.testTag("email-verification-change-email")) {
            Text(stringResource(R.string.auth_change_email), color = RlColor.Ink, fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif, fontSize = 16.sp, lineHeight = 22.sp)
        }
      }
    }
}

@Composable
private fun EmailVerificationEditorial(
    state: EmailVerificationUiState,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        Image(
            painter = painterResource(R.drawable.rl_editorial_bottom_left_collage),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(.72f)
                .fillMaxHeight(.67f),
            contentScale = ContentScale.Fit,
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 24.dp, top = 23.dp),
        ) {
            Text(
                text = "RealLanguage",
                color = RlColor.Ink,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif,
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                ),
            )
            Image(
                painter = com.reallanguage.app.core.designsystem.editorialUnderlinePainter(),
                contentDescription = null,
                modifier = Modifier.padding(top = 5.dp).width(38.dp).height(5.dp),
                contentScale = ContentScale.FillBounds,
            )
            Text(
                text = "A new step\ntoward real fluency.",
                modifier = Modifier.padding(start = 24.dp, top = 18.dp),
                color = RlColor.Ink,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Cursive,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                ),
            )
            Image(
                painter = com.reallanguage.app.core.designsystem.editorialUnderlinePainter(),
                contentDescription = null,
                modifier = Modifier.padding(start = 24.dp, top = 2.dp).width(88.dp).height(6.dp),
                contentScale = ContentScale.FillBounds,
            )
        }
        Image(
            painter = painterResource(R.drawable.rl_email_envelope_collage),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomCenter).offset(x = 36.dp, y = (-29).dp)
                .width(326.dp).height(292.dp),
            contentScale = ContentScale.Fit,
        )
        EmailVerificationTicket(
            state = state,
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = if (fontScale > 1.35f || maxWidth > 500.dp) 0.dp else 79.dp, y = (-65).dp)
                .width(minOf(158.dp * fontScale, maxWidth * .70f)).height(118.dp * fontScale),
        )
    }
}

@Composable
private fun EmailVerificationTicket(
    state: EmailVerificationUiState,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        Image(
            painter = painterResource(R.drawable.rl_email_status_ticket),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer(rotationZ = 3f),
            contentScale = ContentScale.FillBounds,
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 24.dp, end = 12.dp, top = 28.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = RlColor.Ink,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = state.status.ticketTitle(),
                    modifier = Modifier.padding(start = 8.dp),
                    color = if (state.status == EmailVerificationStatus.FAILED) {
                        RlColor.Error
                    } else {
                        RlColor.ActionVivid
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = com.reallanguage.app.core.designsystem.EditorialFont.Serif,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    ),
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(RlColor.Border))
            Text(
                text = state.status.ticketDetail(state.resendCooldownSeconds),
                color = RlColor.TextSecondary,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 16.sp),
            )
        }
    }
}

private fun EmailVerificationStatus.ticketTitle(): String = when (this) {
    EmailVerificationStatus.WAITING -> "等待验证"
    EmailVerificationStatus.VERIFIED -> "验证完成"
    EmailVerificationStatus.FAILED -> "验证失败"
    EmailVerificationStatus.RESEND_COOLDOWN -> "等待重发"
}

private fun EmailVerificationStatus.ticketDetail(cooldownSeconds: Int?): String = when (this) {
    EmailVerificationStatus.WAITING -> "邮件已发送"
    EmailVerificationStatus.VERIFIED -> "邮箱已验证"
    EmailVerificationStatus.FAILED -> "请重新发送"
    EmailVerificationStatus.RESEND_COOLDOWN -> "${cooldownSeconds ?: 0} 秒后可重发"
}

private fun EmailVerificationStatus.primaryMessage(cooldownSeconds: Int?): String = when (this) {
    EmailVerificationStatus.WAITING -> "验证邮件已发送，请在邮件中完成验证。"
    EmailVerificationStatus.VERIFIED -> "邮箱已验证。"
    EmailVerificationStatus.FAILED -> "验证失败，请重新发送验证邮件。"
    EmailVerificationStatus.RESEND_COOLDOWN -> "${cooldownSeconds ?: 0} 秒后可重新发送"
}

private fun EmailVerificationStatus.messageColor() = when (this) {
    EmailVerificationStatus.FAILED -> RlColor.Error
    EmailVerificationStatus.VERIFIED -> RlColor.Secondary
    EmailVerificationStatus.WAITING,
    EmailVerificationStatus.RESEND_COOLDOWN,
    -> RlColor.TextSecondary
}
