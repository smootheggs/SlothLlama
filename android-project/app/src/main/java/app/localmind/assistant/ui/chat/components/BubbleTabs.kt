package app.localmind.assistant.ui.chat.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.bubble.BubbleTab
import app.localmind.assistant.ui.ink.InkIcons
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.82) The tabs along the top of a bubble: the chosen one in moss, underlined. (1.87) The icon
 * sits above its name, so five tabs fit a phone's bubble. (2.20) The row is [tabs], your choice
 * and order; [onChoose] adds the button at the end that opens the choice.
 */
@Composable
fun BubbleTabs(tabs: List<BubbleTab>, chosen: BubbleTab, onPick: (BubbleTab) -> Unit, onChoose: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            tabs.forEach { t ->
                val on = t == chosen
                Column(
                    Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button) { onPick(t) }
                        .semantics { role = Role.Tab; selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Column(
                        Modifier.heightIn(min = 49.dp).padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                    ) {
                        Icon(iconOf(t), contentDescription = null, tint = if (on) P.Accent else P.Muted, modifier = Modifier.size(18.dp))
                        Text(
                            t.label, color = if (on) P.Accent else P.Muted, maxLines = 1,
                            style = SlothType.Small.copy(fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                        )
                    }
                    Box(Modifier.width(40.dp).height(3.dp).background(if (on) P.Accent else P.Canvas, SlothShapes.Tag))
                }
            }
            if (onChoose != null) {
                VerticalDivider(color = P.Border, modifier = Modifier.fillMaxHeight())
                IconButton(onClick = onChoose, modifier = Modifier.width(48.dp).fillMaxHeight()) {
                    Icon(Icons.Outlined.Tune, contentDescription = "Choose the bubble's tabs", tint = P.Faint, modifier = Modifier.size(20.dp))
                }
            }
        }
        HorizontalDivider(color = P.Border)
    }
}

private fun iconOf(t: BubbleTab): ImageVector = when (t) {
    BubbleTab.CHAT -> Icons.Outlined.ChatBubbleOutline
    BubbleTab.NOTE -> Icons.Outlined.EditNote
    BubbleTab.LOOK_UP -> Icons.Outlined.Search
    BubbleTab.WRITE -> InkIcons.Pen
    BubbleTab.TONES -> Icons.Outlined.GridView
    BubbleTab.PHOTO -> Icons.Outlined.PhotoCamera
}
