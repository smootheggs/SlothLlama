package app.localmind.assistant.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.localmind.assistant.ui.theme.LocalSlothColors
import app.localmind.assistant.ui.theme.SharedLook
import app.localmind.assistant.ui.theme.SlothTheme

/**
 * (2.4) A sheet floating over the whole app, rail included, as Claude's search does: the app
 * dims behind it, and a tap outside or Back closes it. Its page is drawn as on the rounded sheet
 * beside the rail (the theme's canvas is the sheet), so a full page (Search) fits unchanged. Used
 * on the tablet and a phone on its side; upright on a phone the page opens as a page.
 */
@Composable
fun FloatingSheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onClose)
    val colors = LocalSlothColors.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close",
                    onClick = onClose
                )
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 16.dp)
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight - 32.dp)
                .clip(RoundedCornerShape(SharedLook.SheetCorner))
                .background(colors.sheet)
        ) {
            SlothTheme(colors.inSheet(), content)
        }
    }
}
