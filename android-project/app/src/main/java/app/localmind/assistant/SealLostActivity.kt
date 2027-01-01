package app.localmind.assistant

import app.localmind.assistant.data.files.SealedDb
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.work.ListenableWorker
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import app.localmind.assistant.data.files.FileSealer
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.ui.theme.AppearanceStore
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.resolveColors
import java.io.File
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.97) All the app shows when your files are sealed and the key can't be opened ([Sealed.Mode.LOST]).
 * Nothing else of the app runs then: pages and overnight work would find empty stores and act on
 * them. Your files stay as they are; you can try again, or set them aside and restore a backup.
 */
class SealLostActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val mode = AppearanceStore(applicationContext).mode.value
        val why = Sealed.status.value.why
        setContent {
            SlothTheme(resolveColors(mode)) {
                SealLostPage(
                    why = why,
                    onRetry = { startAgain(this) },
                    onSetAside = {
                        val names = FileSealer.YOURS
                        Sealed.setAside(names.map { File(filesDir, it) } + SealedDb.sealedFiles(this), File(filesDir, "set-aside/${System.currentTimeMillis()}"))
                        startAgain(this)
                    }
                )
            }
        }
    }

    companion object {
        /** A new process: what this one found out about the key is kept to its end. */
        internal fun startAgain(context: Context) {
            val main = Intent(context, MainActivity::class.java)
            context.startActivity(Intent.makeRestartActivityTask(main.component))
            Runtime.getRuntime().exit(0)
        }

        /** Sends every way into the app (its icon, a bubble, a share) to this page while the key is lost. */
        fun guard(app: Application) = app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity is SealLostActivity) return
                activity.startActivity(Intent(activity, SealLostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                activity.finish()
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}

/** Overnight work while the key is lost: put off, whatever it was. */
object NothingRuns : WorkerFactory() {
    override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
        object : Worker(appContext, workerParameters) {
            override fun doWork(): Result = Result.retry()
        }
}

@Composable
fun SealLostPage(why: String?, onRetry: () -> Unit, onSetAside: () -> Unit) {
    var sure by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(P.Canvas).systemBarsPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Your files are sealed, and the key didn't open", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            Text(
                "The key is kept in this tablet's secure storage. Nothing has been changed or deleted, and SlothLlama " +
                    "won't save anything until the key opens, so your files stay as they are.",
                color = P.Muted, style = SlothType.Body
            )
            Text("Often it's only slow after a restart: try again, or restart the tablet first.", color = P.Muted, style = SlothType.Body)
            why?.let { Text("What the tablet said: $it", color = P.Faint, style = SlothType.Small) }
            Button(
                onClick = onRetry, shape = SlothShapes.Field, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = P.Accent, contentColor = P.OnAccent)
            ) { Text("Try again", style = SlothType.Label) }
            if (!sure) {
                TextButton(onClick = { sure = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Start from a backup instead", color = P.Muted, style = SlothType.Label)
                }
            } else {
                Text(
                    "The sealed files are set aside (kept, not deleted) and SlothLlama opens without them. Then restore your " +
                        "last backup in Settings → Backup. Library documents aren't in backups: import those again.",
                    color = P.Warning, style = SlothType.Body
                )
                TextButton(onClick = onSetAside, modifier = Modifier.fillMaxWidth()) {
                    Text("Set them aside and open", color = P.Warning, style = SlothType.Label)
                }
            }
        }
    }
}
