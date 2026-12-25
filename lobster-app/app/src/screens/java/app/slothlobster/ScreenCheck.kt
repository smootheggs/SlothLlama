package app.slothlobster

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.slothlobster.ui.LobsterTheme
import app.slothlobster.ui.OledSea
import app.slothlobster.ui.WhiteSea
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (1.33) The screen check: the real Lobster, started on the JVM (Robolectric) with no data, opened
 * on each page (the five tabs, Settings, Search everything). A page that throws while it's drawn
 * fails its test, and CI holds the release. Each page is saved as a picture
 * (build/outputs/roborazzi/screens/). Pages open through a debug-only intent
 * (MainActivity.ACTION_SCREEN_CHECK). Only with -PscreenCheck (CI's "screens" job).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-xhdpi")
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

private fun openAndShoot(compose: ComposeTestRule, screen: String, way: String) {
    val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        .setAction(MainActivity.ACTION_SCREEN_CHECK)
        .putExtra(MainActivity.EXTRA_SCREEN, screen)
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

/** A field's label rising from bodyLarge to bodySmall, in both themes (the 1.31 crash). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenCheckFields {

    @get:Rule
    val compose = createComposeRule()

    private fun field(dark: Boolean) {
        compose.setContent {
            LobsterTheme(if (dark) OledSea else WhiteSea) {
                var a by remember { mutableStateOf("") }
                Column { OutlinedTextField(a, { a = it }, label = { Text("Name") }, modifier = Modifier.testTag("field")) }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("field").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("field").performTextInput("typed")
        compose.waitForIdle()
    }

    @Test
    fun labelRisesInBlack() = field(dark = true)

    @Test
    fun labelRisesInWhite() = field(dark = false)
}
