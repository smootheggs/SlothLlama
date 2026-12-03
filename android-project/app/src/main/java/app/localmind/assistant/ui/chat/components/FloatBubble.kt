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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import app.localmind.assistant.data.bubble.BadgeColors
import app.localmind.assistant.domain.bubble.BubbleOutcome
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.ui.chat.ChatViewModel
import app.localmind.assistant.ui.theme.TraderGold
import kotlinx.coroutines.launch
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.76) "Float as a bubble": asks for notifications the first time (bubbles come through them),
 * floats the open chat, and says what to do when Android has bubbles switched off.
 */
@Composable
fun rememberFloatAsBubble(viewModel: ChatViewModel, snackbar: SnackbarHostState): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = P.Accent.toArgb()
    val soft = P.AccentSoft.toArgb()

    fun openSettings(action: String) = runCatching {
        context.startActivity(Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    fun float() {
        // The badge as the app draws it: the Trader's Au in gold, the rest in moss.
        val trader = viewModel.uiState.value.activePersona.id == BuiltInPersonas.TRADER.id
        val outcome = viewModel.floatAsBubble(BadgeColors(if (trader) TraderGold.toArgb() else accent, soft)) ?: return
        val (message, settings) = when (outcome) {
            BubbleOutcome.FLOATING -> return
            BubbleOutcome.IN_SHADE -> "It's in your notifications: tap its bubble button to float it." to null
            BubbleOutcome.BUBBLES_OFF -> "Bubbles are off for SlothLlama." to Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS
            BubbleOutcome.NOTIFICATIONS_OFF -> "Bubbles need SlothLlama's notifications, which are off." to Settings.ACTION_APP_NOTIFICATION_SETTINGS
        }
        scope.launch {
            val result = snackbar.showSnackbar(message, actionLabel = settings?.let { "Turn on" })
            if (result == SnackbarResult.ActionPerformed && settings != null) openSettings(settings)
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) float()
        else scope.launch {
            val result = snackbar.showSnackbar("Bubbles need SlothLlama's notifications.", actionLabel = "Settings")
            if (result == SnackbarResult.ActionPerformed) openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        }
    }

    return {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) float()
        else permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
