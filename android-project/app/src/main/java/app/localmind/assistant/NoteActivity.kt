package app.localmind.assistant

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.bubble.ChatBubbles
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.dictionary.DictionaryViewModel
import app.localmind.assistant.ui.dictionary.LookUpPane
import app.localmind.assistant.ui.notes.QuickNotePane
import app.localmind.assistant.ui.notes.QuickNoteViewModel
import app.localmind.assistant.ui.pinyin.SyllableSheet
import app.localmind.assistant.ui.theme.AppearanceStore
import app.localmind.assistant.ui.theme.SlothPalette
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.resolveColors
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * (1.83) "Note in SlothLlama" in other apps' text-selection menu: a quick note over the page with
 * the selected words as its quote and what you're reading as its source. It only fills the note
 * in; nothing is kept until you tap Save. Closed without saving, the words wait as the bubble's
 * draft. It works with bubbles off, and opens in its own task so the reading app stays behind it.
 */
@AndroidEntryPoint
class NoteActivity : ComponentActivity() {

    @Inject lateinit var appearance: AppearanceStore

    private val notes: QuickNoteViewModel by viewModels()
    private val dictionary: DictionaryViewModel by viewModels()

    /** The selected words, short enough to look up. */
    private var picked: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Read once: on a rotation the quote is already in the draft.
        val selected = selection(intent)
        picked = selected?.takeIf { it.length <= LOOK_UP_MAX }
        if (savedInstanceState == null) selected?.let(notes::pasteQuote)
        val openNotes: (String?) -> Unit = { id ->
            ChatBubbles.openApp(this, ChatBubbles.openNotesIntent(this, id))
            finish()
        }
        setContent {
            val mode by appearance.mode.collectAsStateWithLifecycle()
            val privacyScreen by appearance.privacyScreen.collectAsStateWithLifecycle()
            DisposableEffect(privacyScreen) {
                if (privacyScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose { }
            }
            BackHandler { finish() }
            SlothTheme(resolveColors(mode)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    // Tapping outside the card closes it, as a dialog would.
                    Box(
                        Modifier.matchParentSize().background(Color.Black.copy(alpha = SCRIM))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() }
                            .semantics { contentDescription = "Close the note" }
                    )
                    Column(
                        Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(SHEET_HEIGHT)
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(SlothPalette.Canvas)
                            // Taps on the card stay on the card (without making it one button).
                            .pointerInput(Unit) { detectTapGestures { } }
                            .navigationBarsPadding()
                    ) {
                        // (1.84) Note, or Look up the selected words (Chinese is looked up as it is).
                        var lookingUp by rememberSaveable { mutableStateOf(false) }
                        var tones by remember { mutableStateOf<Pair<String, Int>?>(null) }
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SlothChip("Note", on = !lookingUp) { lookingUp = false }
                                SlothChip("Look up", on = lookingUp) {
                                    if (!lookingUp && dictionary.query.value.isBlank()) picked?.let(dictionary::onQueryChange)
                                    lookingUp = true
                                }
                            }
                            IconButton(onClick = { finish() }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close; what you wrote waits as a draft", tint = SlothPalette.Muted, modifier = Modifier.size(20.dp))
                            }
                        }
                        if (lookingUp) {
                            LookUpPane(
                                dictionary,
                                onAddToNote = { line -> notes.appendText(line); lookingUp = false },
                                onTones = { syllable, tone -> tones = syllable to tone },
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        } else {
                            QuickNotePane(
                                notes, onOpenNotes = openNotes, showLatest = false,
                                onSaved = { finish() },
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        }
                        tones?.let { (syllable, tone) -> SyllableSheet(syllable = syllable, tone = tone, onDismiss = { tones = null }) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val selected = selection(intent)
        picked = selected?.takeIf { it.length <= LOOK_UP_MAX }
        selected?.let(notes::pasteQuote)
    }

    private companion object {
        const val SCRIM = 0.55f
        const val SHEET_HEIGHT = 0.85f
        /** Longer selections are passages to quote, not words to look up. */
        const val LOOK_UP_MAX = 40
    }

    /** The selected text, as plain text and cut to a quote's length. */
    private fun selection(intent: Intent?): String? =
        intent?.takeIf { it.action == Intent.ACTION_PROCESS_TEXT }
            ?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}
