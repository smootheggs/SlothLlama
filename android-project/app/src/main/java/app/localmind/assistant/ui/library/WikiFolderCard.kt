package app.localmind.assistant.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.QuietButton

/**
 * (1.98) SlothLlama's Wikipedia folder: where Kiwix files go so Android lets Kiwix open them, how
 * to put one there, and a look for one just moved in. Uninstalling the app deletes the folder,
 * so it says so.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WikiFolderCard(
    folder: String,
    termux: String,
    busy: Boolean,
    onLookAgain: () -> Unit,
    onPick: () -> Unit,
    onCopied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(P.Card).border(1.dp, P.Border, shape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = P.Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("SlothLlama's Wikipedia folder", color = P.Text, style = SlothType.Heading)
        }
        Text(
            "Kiwix files live here, where Android lets SlothLlama read them directly. Put a .zim file in it " +
                "with Files or Termux and it joins the list the next time you open the Library.",
            color = P.Muted, style = SlothType.Small
        )
        Text(
            folder, color = P.Text, style = SlothType.Data,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(P.Elevated).padding(12.dp)
        )
        Text(
            "Files: library.kiwix.org. \"mini\" keeps each article's opening and facts; \"nopic\" keeps whole articles without pictures.",
            color = P.Faint, style = SlothType.Small
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledButton("Look again", enabled = !busy, onClick = onLookAgain)
            QuietButton("Copy the Termux command") {
                clipboard.setText(AnnotatedString(termux))
                onCopied()
            }
            QuietButton("Pick a file", onClick = onPick)
        }
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = P.Warning, modifier = Modifier.size(18.dp).padding(top = 1.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Updates leave this folder alone. Uninstalling SlothLlama deletes it, and the files in it.",
                color = P.Muted, style = SlothType.Small
            )
        }
    }
}
