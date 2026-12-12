package id.gayuh.musehub.studio.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object MuseIcons {
    private fun strokeIcon(name: String, block: androidx.compose.ui.graphics.vector.ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    private fun androidx.compose.ui.graphics.vector.ImageVector.Builder.strokePath(pathData: String) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero
        ) {
            // Parsed manually via helper methods below
        }
    }

    val Globe: ImageVector = strokeIcon("Globe") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(12f, 2f); arcTo(10f, 10f, 0f, true, true, 11.99f, 2f); close()
            moveTo(2f, 12f); lineTo(22f, 12f)
            moveTo(12f, 2f); curveTo(14.5f, 5f, 15.8f, 8.5f, 15.8f, 12f); curveTo(15.8f, 15.5f, 14.5f, 19f, 12f, 22f)
            moveTo(12f, 2f); curveTo(9.5f, 5f, 8.2f, 8.5f, 8.2f, 12f); curveTo(8.2f, 15.5f, 9.5f, 19f, 12f, 22f)
        }
    }

    val BridgeArrows: ImageVector = strokeIcon("BridgeArrows") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(4f, 8f); lineTo(20f, 8f); moveTo(16f, 4f); lineTo(20f, 8f); lineTo(16f, 12f)
            moveTo(20f, 16f); lineTo(4f, 16f); moveTo(8f, 12f); lineTo(4f, 16f); lineTo(8f, 20f)
        }
    }

    val Sparkles: ImageVector = strokeIcon("Sparkles") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(12f, 3f); lineTo(14.2f, 9.8f); lineTo(21f, 12f); lineTo(14.2f, 14.2f); lineTo(12f, 21f)
            lineTo(9.8f, 14.2f); lineTo(3f, 12f); lineTo(9.8f, 9.8f); close()
        }
    }

    val Play: ImageVector = strokeIcon("Play") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close()
        }
    }

    val Trash: ImageVector = strokeIcon("Trash") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
            moveTo(6f, 7f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 7f)
        }
    }

    val Menu: ImageVector = strokeIcon("Menu") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(4f, 17f); lineTo(20f, 17f)
        }
    }

    val Refresh: ImageVector = strokeIcon("Refresh") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(20f, 11f); arcTo(8f, 8f, 0f, true, false, 18.3f, 16.3f)
            moveTo(20f, 4f); lineTo(20f, 11f); lineTo(13f, 11f)
        }
    }

    val Back: ImageVector = strokeIcon("Back") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
        }
    }

    val Plus: ImageVector = strokeIcon("Plus") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val Close: ImageVector = strokeIcon("Close") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val ChevronUp: ImageVector = strokeIcon("ChevronUp") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f)
        }
    }

    val BrainGraph: ImageVector = strokeIcon("BrainGraph") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(6f, 6f); lineTo(18f, 6f); lineTo(12f, 18f); close()
            moveTo(6f, 18f); lineTo(18f, 18f)
        }
    }

    val TasksKanban: ImageVector = strokeIcon("TasksKanban") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(9f, 5f); lineTo(9f, 19f)
            moveTo(15f, 5f); lineTo(15f, 19f)
        }
    }

    val NotesDoc: ImageVector = strokeIcon("NotesDoc") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(6f, 3f); lineTo(15f, 3f); lineTo(19f, 7f); lineTo(19f, 21f); lineTo(6f, 21f); close()
            moveTo(9f, 12f); lineTo(16f, 12f)
            moveTo(9f, 16f); lineTo(14f, 16f)
        }
    }

    val Users: ImageVector = strokeIcon("Users") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(9f, 11f); arcTo(3f, 3f, 0f, true, true, 8.99f, 11f)
            moveTo(4f, 20f); curveTo(4f, 16.5f, 6.5f, 15f, 9f, 15f); curveTo(11.5f, 15f, 14f, 16.5f, 14f, 20f)
            moveTo(15f, 15.5f); curveTo(17.5f, 15.5f, 20f, 16.8f, 20f, 20f)
        }
    }

    val Lock: ImageVector = strokeIcon("Lock") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(5f, 11f); lineTo(19f, 11f); lineTo(19f, 20f); lineTo(5f, 20f); close()
            moveTo(8f, 11f); lineTo(8f, 7f); arcTo(4f, 4f, 0f, true, true, 16f, 7f); lineTo(16f, 11f)
        }
    }

    val Search: ImageVector = strokeIcon("Search") {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
            moveTo(11f, 4f); arcTo(7f, 7f, 0f, true, true, 10.99f, 4f); close()
            moveTo(16.2f, 16.2f); lineTo(20.5f, 20.5f)
        }
    }
}
