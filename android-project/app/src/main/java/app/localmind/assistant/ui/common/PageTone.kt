package app.localmind.assistant.ui.common

import androidx.compose.ui.graphics.Color
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.ui.theme.LightColors
import app.localmind.assistant.ui.theme.OledColors
import app.localmind.assistant.ui.theme.SlothColors

/**
 * (2.82) A reading or writing page's own colour, whatever the app's: as the app, white, cream or
 * black. Write's page (2.77) and the Reader's (2.82, which until then had white or the app's)
 * share these.
 */
enum class PageTone(val label: String) {
    APP("As the app"), WHITE("White"), CREAM("Cream"), BLACK("Black");

    /** The page's colours, or null for the app's own. */
    fun colors(): SlothColors? = when (this) {
        APP -> null
        WHITE -> LightColors
        CREAM -> Color(Paper.CREAM.argb).let { c -> LightColors.copy(canvas = c, sheet = c) }
        BLACK -> OledColors
    }

    companion object {
        fun of(name: String?): PageTone? = entries.firstOrNull { it.name == name }
    }
}
