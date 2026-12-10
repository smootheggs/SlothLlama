package app.slothlobster.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Line icons drawn like the mockups (24-unit grid, 1.7 strokes, round ends). */
object LobsterIcons {
    private fun line(name: String, vararg paths: String, width: Float = 1.7f): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) {
            builder.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    /** A filled shape, for a chosen state (a favourite's star). */
    private fun solid(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
            .build()

    private const val STAR = "M12 4l2.4 5 5.4.6-4 3.7 1.1 5.4L12 16l-4.9 2.7 1.1-5.4-4-3.7 5.4-.6z"

    private const val RING3 = "M9,12a3,3 0 1,0 6,0a3,3 0 1,0 -6,0"

    val Deck = line("deck", "M3 18h18M5 18l2-8h10l2 8M9 10V6h6v4")
    val Orders = line("orders", "M6 5h12a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M4 7l8 6 8-6")
    val Watch = line("watch", "M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z", RING3)
    val Log = line("log", "M6 3h9l4 4v14H6z", "M9 11h7M9 15h7")
    // A gear (the old rays read as a brightness icon).
    val Settings = line(
        "settings",
        "M10.3 4.3c.4-1.8 3-1.8 3.4 0a1.7 1.7 0 0 0 2.6 1.1c1.5-.9 3.3.8 2.4 2.4a1.7 1.7 0 0 0 1 2.5c1.8.4 1.8 3 0 3.4a1.7 1.7 0 0 0-1 2.6c.9 1.5-.9 3.3-2.4 2.4a1.7 1.7 0 0 0-2.6 1c-.4 1.8-3 1.8-3.4 0a1.7 1.7 0 0 0-2.6-1c-1.5.9-3.3-.9-2.4-2.4a1.7 1.7 0 0 0-1-2.6c-1.8-.4-1.8-3 0-3.4a1.7 1.7 0 0 0 1-2.5c-.9-1.6.9-3.3 2.4-2.4a1.7 1.7 0 0 0 2.6-1.1z",
        RING3
    )
    val Pause = line("pause", "M8 5v14M16 5v14", width = 1.9f)
    val Inbox = line("inbox", "M4 13h4l1.5 3h5L16 13h4", "M4 13l2-8h12l2 8v6H4z")
    val Clock = line("clock", "M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0", "M12 7v5l3 3")
    val Globe = line("globe", "M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0", "M3 12h18", "M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18")
    val Search = line("search", "M4,10a6,6 0 1,0 12,0a6,6 0 1,0 -12,0", "M20 20l-5.5-5.5")
    val News = line("news", "M5 5h11v14H6a1 1 0 0 1-1-1z", "M16 9h3v9a1 1 0 0 1-1 1h-2", "M8 9h5M8 13h5M8 16h3")
    val Repeat = line("repeat", "M4 12V9a3 3 0 0 1 3-3h11M15 3l3 3-3 3", "M20 12v3a3 3 0 0 1-3 3H6M9 21l-3-3 3-3")
    val Chevron = line("chevron", "M9 6l6 6-6 6", width = 1.8f)
    val Back = line("back", "M15 5l-7 7 7 7", width = 1.8f)
    val Plus = line("plus", "M12 5v14M5 12h14", width = 1.8f)
    val Lock = line("lock", "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z", "M8 11V7a4 4 0 0 1 8 0v4")
    val Check = line("check", "M5 12l5 5 9-10", width = 2f)
    val Close = line("close", "M6 6l12 12M18 6L6 18", width = 1.8f)
    val Refresh = line("refresh", "M20 11a8 8 0 1 0-2.3 5.7", "M20 4v7h-7")
    val Info = line("info", "M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0", "M12 8v5M12 16h.01")
    val Trash = line("trash", "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")
    val Folder = line("folder", "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Paste = line("paste", "M9 4h6v3H9z", "M15 5h2a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h2")
    val Send = line("send", "M4 12l16-8-6 16-2.5-6.5z", "M11.5 13.5L20 4")
    // (1.21) The radio.
    val Radio = line("radio", "M4 9h16a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1z", "M7 9l10-5", "M7,14.5a2,2 0 1,0 4,0a2,2 0 1,0 -4,0", "M15 13h3M15 16h3")
    val Play = line("play", "M8 5.5v13l10.5-6.5z", width = 1.9f)
    val Next = line("next", "M6 6v12l8.5-6z", "M18 6v12", width = 1.8f)
    val Previous = line("previous", "M18 6v12l-8.5-6z", "M6 6v12", width = 1.8f)
    val Stop = line("stop", "M7 7h10v10H7z", width = 1.8f)
    val Star = line("star", STAR)
    val StarFilled = solid("star-filled", STAR)
    val Moon = line("moon", "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z")
    val Alarm = line("alarm", "M5,13a7,7 0 1,0 14,0a7,7 0 1,0 -14,0", "M12 9.5V13l2.5 2", "M4 5l3-2M20 5l-3-2")
    val Link = line("link", "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1", "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1")
}
