package app.localmind.assistant.ui.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.domain.model.Conversation

@Composable
fun RenameConversationDialog(
    conversation: Conversation,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(conversation.title) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        title = {
            Text(
                text = "Rename conversation",
                color = P.Text,
                lineHeight = 24.sp, fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = P.Accent,
                    unfocusedBorderColor = P.Control,
                    focusedTextColor = P.Text,
                    unfocusedTextColor = P.Text
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = P.Accent,
                    contentColor = P.OnAccent
                )
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = P.Muted)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DeleteConversationDialog(
    conversation: Conversation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        title = {
            Text(
                text = "Delete conversation?",
                color = P.Text,
                lineHeight = 24.sp, fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Text(
                text = "Are you sure you want to delete \"${conversation.title}\"? This action cannot be undone.",
                color = P.Muted,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = P.Danger,
                    contentColor = Color.White
                )
            ) {
                Text("Delete", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = P.Muted)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ClearAllConversationsDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        title = {
            Text(
                text = "Delete all conversations?",
                color = P.Text,
                lineHeight = 24.sp, fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Text(
                text = "This will permanently delete all conversations and message history from your device. Model weights and personas will not be affected.",
                color = P.Muted,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = P.Danger,
                    contentColor = Color.White
                )
            ) {
                Text("Delete All", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = P.Muted)
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * (2.33) What the model keeps of a long chat's older messages: the summary it reads instead of
 * them. "Forget it" sets the summary aside: the next reply reads the full history (as far as it
 * fits), and if the chat is still long, a fresh summary is written from the messages after it.
 */
@Composable
fun FoldedSummaryDialog(
    summary: String,
    onForget: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        title = { Text("The start of this chat, in short", color = P.Text, style = app.localmind.assistant.ui.theme.SlothType.Title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "The model reads this instead of the oldest messages, which no longer fit its memory. " +
                        "The messages themselves stay in the chat.",
                    color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Small
                )
                Spacer(Modifier.height(12.dp))
                Text(summary, color = P.Text, style = app.localmind.assistant.ui.theme.SlothType.Body)
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = P.Accent, contentColor = P.OnAccent)
            ) { Text("Done", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onForget, colors = ButtonDefaults.textButtonColors(contentColor = P.Muted)) {
                Text("Forget it")
            }
        }
    )
}
