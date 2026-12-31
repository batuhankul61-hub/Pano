package app.pano.launcher.keyboard

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Parmağın izi; yalnızca çizim aşamasında okunur, klavye her noktada yeniden kurulmaz. */
internal class GlideTrail {
    val points = ArrayList<Offset>()
    private var version by mutableIntStateOf(0)
    fun changed() { version++ }
    fun observe() = version
}

/**
 * Harf satırlarını saran katman: parmak başladığı tuştan çıkınca dokunma kaydırmaya döner, tuşların olayları
 * tüketilir (tuş basılmış sayılmaz). Aynı tuşta kalan dokunma olduğu gibi tuşa gider.
 */
@OptIn(ExperimentalComposeUiApi::class) // historical: iki kare arasındaki ara noktalar
internal fun Modifier.glideTyping(enabled: Boolean, trail: GlideTrail, color: Color, onGlide: (FloatArray, FloatArray, Float) -> Unit): Modifier {
    if (!enabled) return this
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val w = size.width / KeyLayout.COLUMNS
            val h = size.height / KeyLayout.ROWS.toFloat()
            if (KeyLayout.at(down.position.x / w, down.position.y / w, h / w) == null) return@awaitEachGesture
            val path = trail.points
            path.clear()
            path += down.position
            var gliding = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.historical.forEach { path += it.position }
                    path += change.position
                    val moved = change.position - down.position
                    if (!gliding && (abs(moved.x) > w * 0.6f || abs(moved.y) > h * 0.6f)) gliding = true
                    if (gliding) {
                        event.changes.forEach { it.consume() }
                        trail.changed()
                    }
                    if (!change.pressed) {
                        if (gliding) onGlide(FloatArray(path.size) { path[it].x / w }, FloatArray(path.size) { path[it].y / w }, h / w)
                        break
                    }
                }
            } finally {
                path.clear()
                trail.changed()
            }
        }
    }.drawWithContent {
        drawContent()
        trail.observe()
        val points = trail.points
        val from = (points.size - 90).coerceAtLeast(0)
        // Kaydırma başlamadan (tek dokunuşta) iz çizilmez. Tek parça yol: saydam parçalar üst üste binince boncuk gibi duruyor.
        if (points.size > 2) {
            val path = Path().apply {
                moveTo(points[from].x, points[from].y)
                for (i in from + 1 until points.size) lineTo(points[i].x, points[i].y)
            }
            drawPath(path, color.copy(alpha = 0.55f), style = Stroke(10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
