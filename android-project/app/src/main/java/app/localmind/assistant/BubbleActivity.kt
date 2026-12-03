package app.localmind.assistant

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.bubble.ChatBubbles
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.domain.bubble.BubbleTarget
import app.localmind.assistant.ui.chat.BUBBLE_CONVERSATION
import app.localmind.assistant.ui.chat.BUBBLE_TUTOR
import app.localmind.assistant.ui.chat.ChatViewModel
import app.localmind.assistant.ui.chat.ChatScreen
import app.localmind.assistant.ui.chat.components.LocalChineseScale
import app.localmind.assistant.ui.theme.AppearanceStore
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.resolveColors
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * (1.76) A chat floating over other apps in an Android bubble. Not exported: only the bubble's own
 * notification can open it. The chat is the app's, so it shares the model and the history; the
 * model rests until you send, so the app behind isn't pushed out of memory just by opening it.
 * (1.78) A tutor's bubble opens the chat you last had with it there, or a new one.
 */
@AndroidEntryPoint
class BubbleActivity : ComponentActivity() {

    @Inject lateinit var appearance: AppearanceStore
    @Inject lateinit var chineseStyleStore: ChineseStyleStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = ChatBubbles.targetOf(intent)
        if (target == null) {
            finish()
            return
        }
        // The chat view model reads what to open from its saved state, which starts from these
        // extras: set here from the checked id, over anything else that came in.
        intent.removeExtra(BUBBLE_CONVERSATION)
        intent.removeExtra(BUBBLE_TUTOR)
        when (target) {
            is BubbleTarget.Chat -> intent.putExtra(BUBBLE_CONVERSATION, target.conversationId)
            is BubbleTarget.Tutor -> intent.putExtra(BUBBLE_TUTOR, target.personaId)
        }
        enableEdgeToEdge()
        // Open in SlothLlama: the chat on screen, or a new chat with the tutor if none's started.
        val chat: ChatViewModel by viewModels()
        val openInApp = {
            val open = chat.uiState.value.activeConversationId
            startActivity(
                when {
                    open != null -> ChatBubbles.openChatIntent(this, open)
                    target is BubbleTarget.Tutor -> ChatBubbles.openTutorIntent(this, target.personaId)
                    else -> ChatBubbles.openChatIntent(this, (target as BubbleTarget.Chat).conversationId)
                }
            )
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
                        viewModel = chat,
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
