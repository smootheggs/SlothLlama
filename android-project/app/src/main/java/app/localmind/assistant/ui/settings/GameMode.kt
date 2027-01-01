package app.localmind.assistant.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.localmind.assistant.ui.common.AppMessages

/**
 * (3.0.3) Lenovo's Legion tablets keep a list of games of their own, add apps to it by guessing, and open their game
 * panel and performance mode over whatever is on it. The app says in its manifest that it's for productivity; the
 * list itself is Lenovo's, and no app can read or change it, so this says where its switch is and opens Settings.
 */
internal object GameMode {
    fun onThisDevice(maker: String = Build.MANUFACTURER): Boolean = maker.equals("lenovo", ignoreCase = true)

    const val TITLE = "Stop game mode opening"
    const val WHERE = "If Lenovo's game panel or performance mode opens with SlothLlama, it's on the tablet's own list of games. " +
        "Tap for the tablet's Settings, then Legion assistant (or Game Assistant), Manage my games, and switch SlothLlama off. " +
        "Replies may be a little slower without it."
}

@Composable
internal fun GameModeRow() {
    val context = LocalContext.current
    LinkRow(GameMode.TITLE, GameMode.WHERE) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            AppMessages.show("The tablet's Settings couldn't be opened from here")
        }
    }
}
