package app.localmind.assistant

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.localmind.assistant.ui.theme.OledColors
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.LightColors
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (2.27) The screen check: the real app, started on the JVM (Robolectric) with an empty phone's
 * data, opened on each page in turn. A page that throws while it's drawn fails its test, so a crash
 * like 2.19's (every field with a label, Settings among them) stops the release instead of
 * reaching the tablet. Each page is also saved as a picture (build/outputs/roborazzi/screens/).
 *
 * Pages open through a debug-only intent (MainActivity.ACTION_SCREEN_CHECK); release builds
 * have no such way in. Only with -PdevicePreviews (CI's "screens" job).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1138dp-h711dp-land-360dpi")
class ScreenCheckSidewaysPages(private val screen: String) {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun opens() = openAndShoot(compose, screen, "sideways")

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any>> = MainActivity.screenCheckTargets().map { arrayOf<Any>(it) }
    }
}

/** The same pages upright, where the bar replaces the rail and two-pane pages fold into one. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h891dp-port-xxhdpi")
class ScreenCheckUprightPages(private val screen: String) {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun opens() = openAndShoot(compose, screen, "upright")

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any>> = MainActivity.screenCheckTargets().map { arrayOf<Any>(it) }
    }
}

/** (2.95.10) And on the tablet upright: too narrow for two panes, too wide to be a phone. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w711dp-h1138dp-port-360dpi")
class ScreenCheckTabletUprightPages(private val screen: String) {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun opens() = openAndShoot(compose, screen, "tablet-upright")

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any>> = MainActivity.screenCheckTargets().map { arrayOf<Any>(it) }
    }
}

private fun openAndShoot(
    compose: androidx.compose.ui.test.junit4.ComposeTestRule,
    screen: String,
    way: String
) {
    val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        .setAction(MainActivity.ACTION_SCREEN_CHECK)
        .putExtra(MainActivity.EXTRA_TARGET, screen)
    // The clock moves only when told to, so a page with an endless animation (a spinner, a pulse)
    // still settles: three seconds of frames, each followed by layout and drawing.
    compose.mainClock.autoAdvance = false
    ActivityScenario.launch<MainActivity>(intent).use {
        // A crash while composing, measuring or drawing surfaces here and fails the test.
        repeat(3) {
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
        // The picture is a bonus: a page with a dialog or menu up has two roots, which isn't a
        // crash, so only the assertion is let go. Anything else still fails the test.
        try {
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/screens/$way/${screen.lowercase()}.png")
        } catch (e: AssertionError) {
            println("Screen check: no picture of $screen ($way): ${e.message?.lineSequence()?.firstOrNull()}")
        }
    }
}

/**
 * (2.27) The theme's text styles where Material blends them: a field's label rises from bodyLarge
 * to bodySmall when the field is focused or filled (2.19's crash). Both kinds of field, both themes,
 * resting, focused and filled.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenCheckFields {

    @get:Rule
    val compose = createComposeRule()

    private fun fields(dark: Boolean) {
        compose.setContent {
            SlothTheme(if (dark) OledColors else LightColors) {
                var a by remember { mutableStateOf("") }
                var b by remember { mutableStateOf("") }
                Column {
                    OutlinedTextField(a, { a = it }, label = { Text("Outlined") }, modifier = Modifier.testTag("outlined"))
                    TextField(b, { b = it }, label = { Text("Filled") }, modifier = Modifier.testTag("filled"))
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("outlined").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("outlined").performTextInput("typed")
        compose.onNodeWithTag("filled").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("filled").performTextInput("typed")
        compose.waitForIdle()
    }

    @Test
    fun labelsRiseInBlack() = fields(dark = true)

    @Test
    fun labelsRiseInWhite() = fields(dark = false)
}
