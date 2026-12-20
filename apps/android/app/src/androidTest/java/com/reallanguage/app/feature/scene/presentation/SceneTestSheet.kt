package com.reallanguage.app.feature.scene.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.presentation.ExerciseHint
import com.reallanguage.app.feature.learning.presentation.TutorHost
import org.junit.Before
import org.junit.Rule

/** Limit density overrides to the component under test. Never change the tester's device settings. */
abstract class SceneSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun landscapeSceneWindow() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
    }

    fun show(short: Boolean = false, screen: @Composable () -> Unit) {
        compose.setContent {
            if (short) {
                CompositionLocalProvider(LocalDensity provides Density(2f, 2f)) {
                    Box(Modifier.requiredSize(640.dp, 360.dp)) { SceneTestSheet(screen) }
                }
            } else SceneTestSheet(screen)
        }
    }
}

@Composable
internal fun SceneTestSheet(screen: @Composable () -> Unit) {
    RlTheme {
        TutorHost("scene", ExerciseHint("选个最近想用英语聊的话题吧。"), integrated = true) {
            screen()
        }
    }
}
