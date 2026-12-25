package app.slothlobster.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.slothlobster.mailbox.OrderKind

/*
 * (1.24) The writing box, one piece for the Deck's order box and the Orders form, the same design
 * as SlothLlama's chat box: the words on top in a raised box, then a row with Paste, the kind of
 * order and the white Send. Options a kind needs (papers, repeats) sit between the two.
 * (1.32) Its padding, the words' type and the grey Send-in-waiting come from SharedLook, so the
 * Lobster's box and SlothLlama's are the same to the point.
 */

/** The raised box with its corners and edge; [content] is the field, any options, then [WritingRow]. */
@Composable
fun WritingBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(SharedLook.WritingBoxCorner)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Sea.Raised)
            .border(1.dp, Sea.Border, shape)
            .padding(
                start = SharedLook.WritingPadStart, end = SharedLook.WritingPadEnd,
                top = SharedLook.WritingPadTop, bottom = SharedLook.WritingPadBottom
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

/** The words, with [hint] waiting in them while they're empty. */
@Composable
fun WritingField(text: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, label: String = "New order") {
    BasicTextField(
        value = text,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().padding(end = 8.dp).heightIn(min = 48.dp).semantics { contentDescription = label },
        textStyle = LobsterType.Writing.copy(color = Sea.Text),
        cursorBrush = SolidColor(Sea.Coral),
        maxLines = 6,
        decorationBox = { field ->
            Box {
                if (text.isEmpty()) Text(hint, color = Sea.Faint, style = LobsterType.Writing)
                field()
            }
        }
    )
}

/** The box's bottom row: Paste, the kind chip, and Send at the end. */
@Composable
fun WritingRow(
    text: String,
    onText: (String) -> Unit,
    kind: OrderKind,
    onKind: (OrderKind) -> Unit,
    ready: Boolean,
    onSend: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconButton(
            onClick = {
                val pasted = clipboard.getText()?.text.orEmpty().trim()
                if (pasted.isNotEmpty()) onText(if (text.isBlank()) pasted else text.trimEnd() + " " + pasted)
            },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(LobsterIcons.Paste, contentDescription = "Paste", tint = Sea.Muted, modifier = Modifier.size(20.dp))
        }
        KindChip(kind, onKind)
        Box(Modifier.weight(1f))
        SendCircle(ready, onSend)
    }
}

/**
 * Send: white on OLED black (black on White) when there's something to send. (1.32) Waiting, it's
 * the border grey with a faint arrow, as in SlothLlama's box: there, but plainly not ready.
 */
@Composable
fun SendCircle(ready: Boolean, onSend: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (ready) Sea.Inverse else Sea.Border)
            .clickable(enabled = ready, role = Role.Button, onClickLabel = "Send the order", onClick = onSend),
        contentAlignment = Alignment.Center
    ) {
        Icon(LobsterIcons.Send, contentDescription = "Send the order", tint = if (ready) Sea.OnInverse else Sea.Faint, modifier = Modifier.size(20.dp))
    }
}

/** The kind of order, as a chip that opens the five kinds with what each does (as the model chip in SlothLlama's box). */
@Composable
fun KindChip(kind: OrderKind, onPick: (OrderKind) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        // (1.32) A 44-point target around the 36-point pill, the same reach as SlothLlama's persona chip.
        Box(
            Modifier
                .heightIn(min = 44.dp)
                .clip(SharedLook.CornerRound)
                .clickable(role = Role.DropdownList, onClickLabel = "Choose the kind of order") { menuOpen = true },
            contentAlignment = Alignment.Center
        ) {
            Row(
                Modifier
                    .heightIn(min = 36.dp)
                    .clip(SharedLook.CornerRound)
                    .background(Sea.Card)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(kind.label, color = Sea.Text, style = LobsterType.Small.copy(fontWeight = FontWeight.Medium))
                Icon(LobsterIcons.Chevron, contentDescription = null, tint = Sea.Muted, modifier = Modifier.size(14.dp).rotate(90f))
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            ORDER_KINDS.forEach { k ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(k.label, color = Sea.Text, style = LobsterType.Body)
                            Text(k.hint, color = Sea.Faint, style = LobsterType.Small)
                        }
                    },
                    trailingIcon = if (k == kind) ({ Icon(LobsterIcons.Check, contentDescription = "Chosen", tint = Sea.Coral, modifier = Modifier.size(18.dp)) }) else null,
                    onClick = {
                        menuOpen = false
                        onPick(k)
                    }
                )
            }
        }
    }
}

/** The kinds you can order here (Ask needs a model, so it comes from SlothLlama). */
val ORDER_KINDS = listOf(OrderKind.RESEARCH, OrderKind.FETCH, OrderKind.WATCH, OrderKind.BRIEF, OrderKind.PAPERS)
