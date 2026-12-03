package app.localmind.assistant.ui.chat.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import app.localmind.assistant.data.bubble.BadgeColors
import app.localmind.assistant.domain.bubble.BubbleOutcome
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.theme.TraderGold
import kotlinx.coroutines.launch
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.76) "Float as a bubble": asks for notifications the first time (bubbles come through them),
 * floats the tutor's bubble, and says what to do when Android has bubbles switched off.
 * (1.78) Shared by the chat's ⋯ and Learn's tutor cards: [float] floats the tutor whose id it's
 * given. With a [snackbar] the message offers Android's setting; without one (Learn) it says so
 * in the app's message line and opens the setting itself.
 */
@Composable
fun rememberFloatAsBubble(
    snackbar: SnackbarHostState?,
    float: (personaId: String, colors: BadgeColors) -> BubbleOutcome?
): (personaId: String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = P.Accent.toArgb()
    val soft = P.AccentSoft.toArgb()
    var waiting by remember { mutableStateOf<String?>(null) }

    fun openSettings(action: String) = runCatching {
        context.startActivity(Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    fun say(message: String, settings: String?) {
        if (snackbar == null) {
            AppMessages.show(message, long = true)
            settings?.let(::openSettings)
            return
        }
        scope.launch {
            val result = snackbar.showSnackbar(message, actionLabel = settings?.let { "Turn on" })
            if (result == SnackbarResult.ActionPerformed && settings != null) openSettings(settings)
        }
    }

    fun floatNow(personaId: String) {
        // The badge as the app draws it: the Trader's Au in gold, the rest in moss.
        val text = if (personaId == BuiltInPersonas.TRADER.id) TraderGold.toArgb() else accent
        when (float(personaId, BadgeColors(text, soft))) {
            null, BubbleOutcome.FLOATING -> Unit
            BubbleOutcome.IN_SHADE -> say("It's in your notifications: tap its bubble button to float it.", null)
            BubbleOutcome.BUBBLES_OFF -> say("Bubbles are off for SlothLlama.", Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS)
            BubbleOutcome.NOTIFICATIONS_OFF -> say("Bubbles need SlothLlama's notifications, which are off.", Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val personaId = waiting
        waiting = null
        if (granted && personaId != null) floatNow(personaId)
        else if (!granted) say("Bubbles need SlothLlama's notifications.", Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    }

    return { personaId ->
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) floatNow(personaId)
        else {
            waiting = personaId
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
