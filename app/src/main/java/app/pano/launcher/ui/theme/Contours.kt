package app.pano.launcher.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Kıyı İzolini'nin imzası: araç sütununun arkasında eş yükselti çizgileri. Başka temada bir şey çizmez. */
fun Modifier.themeContours(c: PanoColors): Modifier =
    if (c.contours) drawBehind { drawContours(c.text, c.accent ?: c.text) } else this

/** Motif (tasarım: Gemini). Çizgiler üst ve alt kenara yaslanır; hız rakamının bölgesi temiz kalır. */
private fun DrawScope.drawContours(line: Color, accent: Color) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
    val contour = line.copy(alpha = 0.16f)

    val path = Path().apply {
        moveTo(0f, h * 0.14f)
        cubicTo(w * 0.30f, h * 0.09f, w * 0.65f, h * 0.21f, w, h * 0.13f)
        moveTo(0f, h * 0.22f)
        cubicTo(w * 0.35f, h * 0.18f, w * 0.60f, h * 0.28f, w, h * 0.21f)
        moveTo(0f, h * 0.78f)
        cubicTo(w * 0.28f, h * 0.72f, w * 0.68f, h * 0.85f, w, h * 0.77f)
        moveTo(0f, h * 0.87f)
        cubicTo(w * 0.32f, h * 0.82f, w * 0.62f, h * 0.92f, w, h * 0.86f)
    }
    drawPath(path, contour, style = stroke)

    val accentPath = Path().apply {
        moveTo(0f, h * 0.18f)
        cubicTo(w * 0.32f, h * 0.14f, w * 0.62f, h * 0.24f, w, h * 0.17f)
    }
    drawPath(accentPath, accent.copy(alpha = 0.22f), style = stroke)

    // Dış kenarda tek ince kalibrasyon çizgisi.
    drawLine(contour, Offset(w * 0.92f, h * 0.12f), Offset(w * 0.92f, h * 0.88f), 1.dp.toPx(), StrokeCap.Round)
}
