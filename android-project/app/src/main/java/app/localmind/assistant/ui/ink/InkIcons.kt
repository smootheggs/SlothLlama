package app.localmind.assistant.ui.ink

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.ShapeKind

/**
 * (2.21) The notepad's tool icons, drawn as outlines on a 24-unit grid like the app's other
 * icons (Material has no pencil, marker, highlighter or eraser). [androidx.compose.material3.Icon]
 * tints them.
 */
object InkIcons {
    private fun outline(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (d in paths) {
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return b.build()
    }

    val Pen: ImageVector by lazy { outline("pen", "M12 20h9", "M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z") }
    val Pencil: ImageVector by lazy { outline("pencil", "M4 20l4-1 11-11-3-3L5 16z", "M14 6l3 3") }
    val Brush: ImageVector by lazy { outline("brush", "M18 3l3 3-9 9-3-3z", "M9 12c-3 0-5 2-5 5 0 1-1 2-2 2 3 2 9 1 9-4") }
    val Marker: ImageVector by lazy { outline("marker", "M9 15l-4 4h6l1-1", "M14 4l6 6-8 8-6-6z") }
    val Highlighter: ImageVector by lazy { outline("highlighter", "M4 20h7", "M8 16l-2-2 9-9 4 4-9 9z") }
    val Eraser: ImageVector by lazy { outline("eraser", "M7 21h13", "M5 15l9-9 5 5-8 8H8z") }
    val Lasso: ImageVector by lazy { outline("lasso", "M5 9c0-4 14-6 14 0s-6 10-12 8", "M7 17c-2 1-2 3 0 4") }
    val Shapes: ImageVector by lazy { outline("shapes", "M4 4h9v9H4z", "M16 11.5a4.5 4.5 0 1 1 0 9a4.5 4.5 0 1 1 0-9z") }
    val Line: ImageVector by lazy { outline("line", "M5 19L19 5") }
    val Arrow: ImageVector by lazy { outline("arrow", "M5 19L19 5", "M10 5h9v9") }
    val Box: ImageVector by lazy { outline("box", "M4 6h16v12H4z") }
    val Oval: ImageVector by lazy { outline("oval", "M12 6c4.4 0 8 2.7 8 6s-3.6 6-8 6-8-2.7-8-6 3.6-6 8-6z") }

    fun of(tool: InkTool): ImageVector = when (tool) {
        InkTool.PEN -> Pen
        InkTool.PENCIL -> Pencil
        InkTool.BRUSH -> Brush
        InkTool.MARKER -> Marker
        InkTool.HIGHLIGHTER -> Highlighter
        InkTool.ERASER -> Eraser
        InkTool.SELECT -> Lasso
        InkTool.SHAPES -> Shapes
    }

    fun of(shape: ShapeKind): ImageVector = when (shape) {
        ShapeKind.LINE -> Line
        ShapeKind.ARROW -> Arrow
        ShapeKind.RECT -> Box
        ShapeKind.ELLIPSE -> Oval
    }
}
