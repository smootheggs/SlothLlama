package app.localmind.assistant.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * Flat top bar for secondary screens: back arrow, title, optional actions, hairline below. (2.87)
 * [beside] sits right after the arrow, for a way to move about inside the page (Write's binder).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlothTopBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    beside: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column {
        TopAppBar(
            title = {
                Column {
                    Text(
                        title, color = P.Text, lineHeight = 24.sp, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(subtitle, color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            navigationIcon = {
                Row {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = P.Text)
                    }
                    beside?.invoke()
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = P.Canvas)
        )
        HorizontalDivider(color = P.Border)
    }
}
