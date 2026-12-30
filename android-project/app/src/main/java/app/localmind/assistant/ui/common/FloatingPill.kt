package app.localmind.assistant.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.88, shared since 2.90) Full screen's floating bar: the tools that stay when everything else
 * goes, on the notepad and in the PDF reader. Elevated, outlined, round (DESIGN.md, "Full screen").
 */
@Composable
fun FloatingPill(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.clip(SlothShapes.Round).background(P.Elevated).border(1.dp, P.Control, SlothShapes.Round)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
        content = content
    )
}

/** A thin upright line between a [FloatingPill]'s groups. */
@Composable
fun PillDivider() = VerticalDivider(color = P.Border, modifier = Modifier.height(20.dp).padding(horizontal = 2.dp))
