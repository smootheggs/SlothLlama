package app.localmind.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.bubble.BadgeColors
import app.localmind.assistant.data.bubble.ChatBubbles
import app.localmind.assistant.domain.bubble.BubbleOutcome
import app.localmind.assistant.ui.theme.AppearanceStore
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.resolveColors
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * (2.36) The icon's "Bubble" shortcut: floats SlothLlama's own bubble (the sloth, opening on a
 * quick note), or puts it away when it's already out, without opening the app. Nothing shows
 * unless something's in the way (notifications or bubbles off), when a short note says what to
 * turn on. Not exported: only the app's own shortcut opens it.
 */
@AndroidEntryPoint
class BubbleToggleActivity : ComponentActivity() {

    @Inject lateinit var bubbles: ChatBubbles
    @Inject lateinit var appearance: AppearanceStore

    /** What's in the way, and the settings page that fixes it. */
    private data class Problem(val text: String, val settings: String?)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && bubbles.toolkitFloating()) {
            bubbles.putToolkitAway()
            finish()
            return
        }
        setContent {
            val mode by appearance.mode.collectAsStateWithLifecycle()
            SlothTheme(resolveColors(mode)) {
                val colors = BadgeColors(P.Accent.toArgb(), P.AccentSoft.toArgb())
                var problem by remember { mutableStateOf<Problem?>(null) }

                fun floatNow() {
                    problem = when (bubbles.floatToolkit(colors)) {
                        BubbleOutcome.FLOATING -> { finish(); null }
                        BubbleOutcome.IN_SHADE -> Problem("It's in your notifications: tap its bubble button to float it. Allowing all of SlothLlama's chats to bubble floats it straight away next time.", Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS)
                        BubbleOutcome.BUBBLES_OFF -> Problem("Bubbles are off for SlothLlama.", Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS)
                        BubbleOutcome.NOTIFICATIONS_OFF -> Problem("Bubbles need SlothLlama's notifications, which are off.", Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    }
                }

                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) floatNow()
                    else problem = Problem("Bubbles need SlothLlama's notifications.", Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                }

                LaunchedEffect(Unit) {
                    val asked = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    if (asked) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else floatNow()
                }

                problem?.let { p ->
                    AlertDialog(
                        onDismissRequest = { finish() },
                        containerColor = P.Card,
                        title = { Text("The bubble", color = P.Text, style = SlothType.Title) },
                        text = { Text(p.text, color = P.Muted, style = SlothType.Body) },
                        confirmButton = {
                            if (p.settings != null) TextButton(onClick = {
                                runCatching {
                                    startActivity(Intent(p.settings).putExtra(Settings.EXTRA_APP_PACKAGE, packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                                finish()
                            }) { Text(if (p.settings == Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS) "Bubble settings" else "Turn on", color = P.Accent) }
                        },
                        dismissButton = { TextButton(onClick = { finish() }) { Text("Not now", color = P.Muted) } }
                    )
                }
            }
        }
    }
}
