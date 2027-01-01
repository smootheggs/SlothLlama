package app.localmind.assistant.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import app.localmind.assistant.ui.theme.SlothPalette as P

/** (2.99) Asks for your fingerprint or PIN with Android's own sheet, then goes on. Nothing is asked while it's open already. */
class Unlocker internal constructor(private val context: Context, private val scope: CoroutineScope) {
    fun unlock(title: String, then: () -> Unit) {
        if (Locks.isOpen) return then()
        val activity = activityOf(context) ?: return
        scope.launch {
            val step = try {
                withContext(Dispatchers.IO) { Locks.begin() }
            } catch (e: Exception) {
                AppMessages.show(e.message ?: "That can't be opened on this device.", long = true)
                return@launch
            }
            BiometricPrompt.Builder(activity).setTitle(title)
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL).build()
                .authenticate(BiometricPrompt.CryptoObject(step.cipher), CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        scope.launch {
                            runCatching { withContext(Dispatchers.Default) { Locks.finish(step) } }
                                .onSuccess { then() }
                                .onFailure { AppMessages.show("It didn't open: ${it.message ?: it.javaClass.simpleName}", long = true) }
                        }
                    }

                    override fun onAuthenticationError(code: Int, words: CharSequence?) {
                        // Closed by you: nothing to say.
                        if (code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) AppMessages.show(words?.toString() ?: "That didn't work.", long = true)
                    }
                })
        }
    }

    private tailrec fun activityOf(c: Context?): Activity? = when (c) {
        is Activity -> c
        is ContextWrapper -> activityOf(c.baseContext)
        else -> null
    }
}

@Composable
fun rememberUnlocker(): Unlocker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) { Unlocker(context, scope) }
}

/**
 * Before something is locked: the first time, what a lock does and how it could be lost; after that, straight to
 * your finger. [onLock] runs once it's you.
 */
@Composable
fun LockQuestion(word: String, onDismiss: () -> Unit, onLock: () -> Unit) {
    val locks by Locks.status.collectAsStateWithLifecycle()
    val sealed by Sealed.status.collectAsStateWithLifecycle()
    val unlocker = rememberUnlocker()
    val can = sealed.everything
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Elevated,
        title = { Text(if (can) "Lock this $word?" else "Seal everything first", color = P.Text, style = SlothType.Heading) },
        text = {
            Text(
                when {
                    !can -> "Locks are kept on top of sealing: turn it on in Settings → Sealed on this tablet, restart, then lock what you like."
                    locks.ready -> "It opens only with your fingerprint or this device's PIN, and leaves search" + (if (word == "note") " and your other devices." else ".")
                    else -> "It opens only with your fingerprint or this device's PIN, and leaves search" + (if (word == "note") ". It stays on this device and goes from your others." else ".") +
                        "\n\nA copy of the key is kept for backups, so a locked $word can come back from one, or if you take the screen lock off. You can change that in Settings → Sealed on this tablet."
                },
                color = P.Muted, style = SlothType.Body
            )
        },
        confirmButton = {
            if (can) TextButton(onClick = { unlocker.unlock("Lock this $word") { onDismiss(); onLock() } }) { Text("Lock", color = P.Accent, style = SlothType.Body) }
            else TextButton(onClick = onDismiss) { Text("OK", color = P.Accent, style = SlothType.Body) }
        },
        dismissButton = { if (can) TextButton(onClick = onDismiss) { Text("Cancel", color = P.Muted, style = SlothType.Body) } }
    )
}

/** Over something locked that's open: that it is, when it locks again, and Lock now. */
@Composable
fun LockStrip(onLockNow: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(P.Card).heightIn(min = 44.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Outlined.LockOpen, contentDescription = null, tint = P.Warning, modifier = Modifier.size(16.dp))
        Text("Open. Locks a minute after you leave", color = P.Muted, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        SlothLink("Lock now", onClick = onLockNow)
    }
}

/** A locked item in a list: its title (or not, as you've set), and nothing of what's in it. */
@Composable
fun LockedCard(item: Locks.Item, locks: Locks.Status, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(SlothShapes.Card).background(if (selected) P.AccentSoft else P.Card).border(1.dp, if (selected) P.Accent else P.Border, SlothShapes.Card)
            .clickable(role = Role.Button, onClickLabel = "Open", onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (locks.open) Icons.Outlined.LockOpen else Icons.Outlined.Lock, contentDescription = null, tint = P.Warning, modifier = Modifier.size(16.dp))
            Text(locks.titleOf(item), color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            (if (locks.open) "Open for now" else "Locked") + " · " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.at)),
            color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
