package app.localmind.assistant.ui.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.localmind.assistant.data.lobster.OrderState
import app.localmind.assistant.ui.chat.LookUpView
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.25) A question sent to the Lobster from this chat: what was asked, how far it's got, and once
 * the findings are back, **Answer with these**, which asks the model with the findings attached.
 */
@Composable
fun LookUpCard(view: LookUpView, busy: Boolean, onAnswer: () -> Unit, onPutAway: () -> Unit) {
    val found = view.found
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = ChatColumnMaxWidth).fillMaxWidth().clip(SlothShapes.Card).background(P.Card)
                .border(1.dp, if (found != null) P.Accent else P.Border, SlothShapes.Card)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (found == null) CircularProgressIndicator(color = P.Lobster, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                else Icon(Icons.Outlined.TravelExplore, contentDescription = null, tint = P.Accent, modifier = Modifier.size(16.dp))
                Text(
                    when {
                        found != null -> "🦞 Back: ${found.sources.size} ${if (found.sources.size == 1) "source" else "sources"}"
                        view.state == OrderState.PICKED_UP -> "🦞 The Lobster is looking it up"
                        view.state == OrderState.DONE -> "🦞 Brought back, being read"
                        else -> "🦞 Waiting in the Lobster's mailbox"
                    },
                    color = if (found != null) P.Accent else P.Muted, style = SlothType.Small, modifier = Modifier.weight(1f)
                )
                SlothLink(if (found != null) "Not now" else "Put away", onClick = onPutAway)
            }
            Text(view.item.question, color = P.Text, style = SlothType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (found != null) {
                SlothButton("Answer with these", primary = true, enabled = !busy, onClick = onAnswer)
            }
        }
    }
}
