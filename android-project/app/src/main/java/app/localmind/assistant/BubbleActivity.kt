package app.localmind.assistant

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.bubble.ChatBubbles
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.ui.chat.BUBBLE_CONVERSATION
import app.localmind.assistant.ui.chat.ChatScreen
import app.localmind.assistant.ui.chat.components.LocalChineseScale
import app.localmind.assistant.ui.theme.AppearanceStore
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.resolveColors
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * (1.76) One chat, floating over other apps in an Android bubble. Not exported: only the bubble's
 * own notification can open it. The chat is the app's, so it shares the model and the history;
 * the model rests until you send, so the app behind isn't pushed out of memory just by opening it.
 */
@AndroidEntryPoint
class BubbleActivity : ComponentActivity() {

    @Inject lateinit var appearance: AppearanceStore
    @Inject lateinit var chineseStyleStore: ChineseStyleStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val conversationId = ChatBubbles.conversationIdOf(intent)
        if (conversationId == null) {
            finish()
            return
        }
        // The chat view model reads which chat from its saved state, which starts from these
        // extras: set here from the checked id, over anything else that came in.
        intent.putExtra(BUBBLE_CONVERSATION, conversationId)
        enableEdgeToEdge()
        val openInApp = {
            startActivity(ChatBubbles.openInAppIntent(this, conversationId))
        }
        setContent {
            val mode by appearance.mode.collectAsStateWithLifecycle()
            val privacyScreen by appearance.privacyScreen.collectAsStateWithLifecycle()
            val chineseStyle by chineseStyleStore.style.collectAsStateWithLifecycle()
            // The privacy screen covers the bubble too: no screenshots or recordings of it.
            DisposableEffect(privacyScreen) {
                if (privacyScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose { }
            }
            SlothTheme(resolveColors(mode)) {
                CompositionLocalProvider(LocalChineseScale provides chineseStyle.charScale) {
                    ChatScreen(
                        viewModel = hiltViewModel(),
                        onOpenPersonas = openInApp,
                        onOpenModels = openInApp,
                        onOpenSettings = openInApp,
                        onOpenFlashcards = openInApp,
                        onOpenInApp = openInApp
                    )
                }
            }
        }
    }
}
