package app.pano.launcher.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.VisualTheme
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.ui.theme.onActiveColor

/**
 * Düzeni her temada aynı kalan parçaların (müzik kartı, uygulamaların üstündeki alt şerit ve onun
 * açılır kartları) temaya göre değişen kısmı: köşe, zemin, kenar, renk ve geçiş. Ölçü ve sıra burada yok.
 */
internal class ControlSkin(
    // Düğmeler
    val key: Shape,
    val keyFill: Brush, val keyEdge: BorderStroke?,
    val onFill: Brush, val onEdge: BorderStroke?, val onInk: Color,
    // Müzik kartı: kapak, oynat düğmesi ve ilerleme çubuğu
    val art: Shape, val artEdge: BorderStroke?, val artEmpty: Brush,
    val play: Shape, val playFill: Brush, val playEdge: BorderStroke?, val playInk: Color,
    val source: Shape,
    val track: Shape, val trackFill: Brush,
    // Alt şerit
    val bar: Brush, val barItem: Brush?, val barTop: DrawScope.() -> Unit, val divider: Color,
    // Şeridin üstünde açılan kartlar
    val card: Shape, val cardFill: Brush, val cardEdge: BorderStroke,
    val cardIn: EnterTransition, val cardOut: ExitTransition,
    /** Parça değişince yazının geçişi; sıradaki parça bu yönden gelir. */
    val textIn: EnterTransition, val textOut: ExitTransition,
)

private val UpIn = fadeIn(tween(UfukMotionMs / 2)) + slideInVertically(tween(UfukMotionMs)) { it }
private val UpOut = fadeOut(tween(UfukMotionMs)) + slideOutVertically(tween(UfukMotionMs)) { it }
/** Eğik kenarlı temalar yandan kayar. */
private val SideIn = fadeIn(tween(UfukMotionMs / 2)) + slideInHorizontally(tween(UfukMotionMs)) { -it / 8 }
private val SideOut = fadeOut(tween(UfukMotionMs / 2)) + slideOutHorizontally(tween(UfukMotionMs)) { it / 8 }
private val SoftIn = fadeIn(tween(UfukMotionMs))
private val SoftOut = fadeOut(tween(UfukMotionMs / 2))

/** Üst kenarda ortası parlak, uçları sönen ışık çizgisi. */
private fun glowLine(color: Color, faint: Color): DrawScope.() -> Unit = {
    drawRect(faint, size = Size(size.width, 1.dp.toPx()))
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color, Color.Transparent)), size = Size(size.width, 3.dp.toPx()))
}

@Composable
internal fun controlSkin(): ControlSkin {
    val c = LocalPano.current
    val look = LocalStyle.current.look
    val accent = activeColor()
    return when (look) {
        VisualTheme.Horizon -> ControlSkin(
            key = RoundedCornerShape(24.dp), keyFill = SolidColor(c.raised), keyEdge = null,
            onFill = Brush.verticalGradient(listOf(accent.copy(alpha = 0.10f), accent.copy(alpha = 0.32f))), onEdge = null, onInk = accent,
            art = RoundedCornerShape(24.dp), artEdge = BorderStroke(1.dp, c.hairline),
            artEmpty = Brush.verticalGradient(listOf(Color(0xFF16293D), Color(0xFF5A4358), Color(0xFFE39A6B))),
            play = CircleShape, playFill = Brush.verticalGradient(listOf(Color(0xFFFFC898), Color(0xFFF29A5C))), playEdge = null, playInk = Color(0xFF1A0F06),
            source = CircleShape,
            track = RoundedCornerShape(6.dp), trackFill = Brush.horizontalGradient(listOf(Color(0xFFB98A8E), accent)),
            bar = Brush.verticalGradient(listOf(Color(0xFF101F31), Color(0xFF040810))), barItem = null,
            barTop = glowLine(accent, Color(0xFF2B3E52)), divider = Color(0xFF33475C),
            card = RoundedCornerShape(28.dp), cardFill = Brush.verticalGradient(listOf(Color(0xFF17293D), Color(0xFF0B1826))), cardEdge = BorderStroke(1.5.dp, Color(0xFF3A5068)),
            cardIn = UpIn, cardOut = UpOut, textIn = SoftIn, textOut = SoftOut,
        )
        VisualTheme.Panorama -> ControlSkin(
            key = SlantShape, keyFill = TileBrush, keyEdge = BorderStroke(1.dp, c.hairline),
            onFill = TileOnBrush, onEdge = BorderStroke(1.5.dp, accent), onInk = Color.White,
            art = RoundedCornerShape(8.dp), artEdge = BorderStroke(1.5.dp, Color(0x994E9AE0)),
            artEmpty = Brush.linearGradient(listOf(Color(0xFF1A4A78), Color(0xFF0A1424))),
            play = SlantShape, playFill = TileOnBrush, playEdge = BorderStroke(2.dp, accent), playInk = Color.White,
            source = SlantShape,
            track = SlantShape, trackFill = Brush.horizontalGradient(listOf(Color(0xFF2F8DFF), accent)),
            bar = Brush.verticalGradient(listOf(Color(0xFF060D19), Color(0xFF010204))), barItem = null,
            barTop = glowLine(PanoramaLight, Color(0xFF1D3A5C)), divider = Color(0xFF274466),
            card = RoundedCornerShape(8.dp), cardFill = Brush.linearGradient(listOf(Color(0xFF0D1D35), Color(0xFF060D1A))),
            cardEdge = BorderStroke(1.5.dp, Brush.verticalGradient(listOf(Color(0xFF3E7AB4), Color(0xFF1D3049)))),
            cardIn = SideIn, cardOut = SideOut, textIn = SideIn, textOut = SideOut,
        )
        VisualTheme.HyperX -> ControlSkin(
            key = HyperKeyShape, keyFill = HyperKeyBrush, keyEdge = BorderStroke(2.dp, c.hairline),
            onFill = HyperRedBrush, onEdge = BorderStroke(2.dp, Color(0xFFFF3D55)), onInk = Color.White,
            art = CutCornerShape(topStart = 28.dp, bottomEnd = 28.dp), artEdge = BorderStroke(2.dp, HyperRed),
            artEmpty = Brush.linearGradient(listOf(Color(0xFF6E0415), Color(0xFF111217))),
            play = HyperKeyShape, playFill = HyperRedBrush, playEdge = BorderStroke(2.dp, Color(0xFFFF3D55)), playInk = Color.White,
            source = HyperSlant,
            track = HyperSlant, trackFill = HyperRedBrush,
            bar = Brush.verticalGradient(listOf(Color(0xFF17181E), Color(0xFF060608))), barItem = HyperKeyBrush,
            barTop = {
                drawRect(Brush.horizontalGradient(0f to HyperRed, 0.5f to Color(0xFF6E0415), 1f to Color(0xFF3D3F4A)), size = Size(size.width, 3.dp.toPx()))
            },
            divider = Color(0xFF3D3F4A),
            card = HyperPanelShape, cardFill = Brush.verticalGradient(listOf(Color(0xFF1B1C23), Color(0xFF0B0B0F))),
            cardEdge = BorderStroke(2.dp, Brush.horizontalGradient(0f to HyperRed, 0.35f to Color(0xFF6E0415), 1f to Color(0xFF3D3F4A))),
            cardIn = SideIn, cardOut = SideOut, textIn = SideIn, textOut = SideOut,
        )
        VisualTheme.Alloy -> ControlSkin(
            key = AlloyKeyShape, keyFill = AlloyKeyBrush, keyEdge = BorderStroke(1.5.dp, Gold.copy(alpha = 0.35f)),
            onFill = AlloyKeyOnBrush, onEdge = BorderStroke(1.5.dp, Gold), onInk = Color(0xFFFFE0A0),
            art = CutCornerShape(topEnd = 32.dp, bottomStart = 32.dp),
            artEdge = BorderStroke(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFE0A0), Gold, Color(0xFF7A5420)))),
            artEmpty = AlloyKeyOnBrush,
            play = CutCornerShape(topEnd = 24.dp, bottomStart = 24.dp), playFill = Brush.verticalGradient(listOf(Color(0xFFFFE0A0), Gold, Color(0xFFB07C34))),
            playEdge = null, playInk = Color(0xFF1E1204),
            source = AlloyKeyShape,
            track = CutCornerShape(3.dp), trackFill = Brush.horizontalGradient(listOf(Color(0xFFB07C34), Color(0xFFFFE0A0))),
            bar = Brush.verticalGradient(listOf(Color(0xFF2A2324), Color(0xFF0C0708))), barItem = null,
            barTop = {
                drawRect(Brush.horizontalGradient(listOf(Color(0xFF7A5420), Gold, Color(0xFFFFE0A0), Gold, Color(0xFF7A5420))), size = Size(size.width, 3.dp.toPx()))
            },
            divider = Color(0xFF6B4C22),
            card = AlloyPanelShape, cardFill = Brush.verticalGradient(listOf(Color(0xFF2A2324), Color(0xFF120D0E))),
            cardEdge = BorderStroke(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFE0A0), Gold, Color(0xFF7A5420)))),
            // Ortadan iki yana açılan levha.
            cardIn = fadeIn(tween(UfukMotionMs / 2)) + expandHorizontally(tween(UfukMotionMs), Alignment.CenterHorizontally),
            cardOut = fadeOut(tween(UfukMotionMs)) + shrinkHorizontally(tween(UfukMotionMs), Alignment.CenterHorizontally),
            textIn = SoftIn, textOut = SoftOut,
        )
        VisualTheme.Titan -> ControlSkin(
            key = RoundedCornerShape(4.dp), keyFill = SolidColor(c.raised), keyEdge = BorderStroke(1.dp, c.hairline),
            onFill = TitanSelected, onEdge = BorderStroke(1.dp, accent), onInk = accent,
            art = RoundedCornerShape(4.dp), artEdge = BorderStroke(1.dp, Color(0xFF5B6871)),
            artEmpty = Brush.linearGradient(listOf(Color(0xFF3A4852), Color(0xFF1A2025))),
            play = RoundedCornerShape(4.dp), playFill = SolidColor(accent), playEdge = null, playInk = Color(0xFF0B1A22),
            source = RoundedCornerShape(4.dp),
            track = RoundedCornerShape(1.dp), trackFill = SolidColor(accent),
            bar = Brush.verticalGradient(listOf(Color(0xFF2B333A), Color(0xFF151A1E))), barItem = null,
            // Hız cetvelindeki ölçüm çizgileri; her beşincisi uzun.
            barTop = {
                drawRect(Color(0xFF47535C), size = Size(size.width, 1.dp.toPx()))
                val step = 20.dp.toPx()
                var x = step
                var i = 1
                while (x < size.width) {
                    val long = i % 5 == 0
                    drawRect(if (long) accent.copy(alpha = 0.7f) else Color(0xFF5B6871), Offset(x, 0f), Size(1.5.dp.toPx(), (if (long) 8 else 4).dp.toPx()))
                    x += step; i++
                }
            },
            divider = Color(0xFF47535C),
            card = RoundedCornerShape(4.dp), cardFill = Brush.verticalGradient(listOf(Color(0xFF2B333A), Color(0xFF1C2227))), cardEdge = BorderStroke(1.dp, Color(0xFF5B6871)),
            cardIn = fadeIn(tween(UfukMotionMs / 2)) + expandVertically(tween(UfukMotionMs), Alignment.Bottom),
            cardOut = fadeOut(tween(UfukMotionMs)) + shrinkVertically(tween(UfukMotionMs), Alignment.Bottom),
            textIn = fadeIn(tween(UfukMotionMs / 2)) + slideInVertically(tween(UfukMotionMs)) { it / 4 },
            textOut = fadeOut(tween(UfukMotionMs / 2)) + slideOutVertically(tween(UfukMotionMs)) { -it / 4 },
        )
        VisualTheme.Cift -> ControlSkin(
            key = RoundedCornerShape(24.dp), keyFill = SolidColor(Color.White.copy(alpha = 0.10f)), keyEdge = null,
            onFill = SolidColor(Color.White.copy(alpha = 0.22f)), onEdge = null, onInk = Color.White,
            art = RoundedCornerShape(24.dp), artEdge = null,
            artEmpty = Brush.verticalGradient(listOf(Color(0xFF14235C), Color(0xFF6E8AE0), Color(0xFF8E93D6), Color(0xFF1D2560))),
            play = CircleShape, playFill = SolidColor(Color.White), playEdge = null, playInk = Color(0xFF0A1230),
            source = CircleShape,
            track = RoundedCornerShape(6.dp), trackFill = SolidColor(Color.White),
            bar = Brush.verticalGradient(listOf(Color(0xFF111A3C), Color(0xFF060A1C))), barItem = null,
            barTop = { drawRect(Color.White.copy(alpha = 0.14f), size = Size(size.width, 1.dp.toPx())) }, divider = Color.White.copy(alpha = 0.18f),
            card = RoundedCornerShape(28.dp), cardFill = Brush.verticalGradient(listOf(Color(0xFF141D44), Color(0xFF0A1028))), cardEdge = BorderStroke(1.dp, c.hairline),
            cardIn = UpIn, cardOut = UpOut, textIn = SoftIn, textOut = SoftOut,
        )
        VisualTheme.Clear -> {
            val chip = SolidColor(c.raised)
            ControlSkin(
                key = CircleShape, keyFill = chip, keyEdge = null,
                onFill = SolidColor(accent), onEdge = null, onInk = onActiveColor(),
                art = RoundedCornerShape(24.dp), artEdge = null, artEmpty = chip,
                play = CircleShape, playFill = chip, playEdge = null, playInk = c.text,
                source = CircleShape,
                track = RoundedCornerShape(6.dp), trackFill = SolidColor(accent),
                bar = SolidColor(c.background), barItem = null,
                barTop = { drawRect(c.hairline, size = Size(size.width, 1.5.dp.toPx())) }, divider = c.hairline,
                card = RoundedCornerShape(32.dp), cardFill = SolidColor(c.card), cardEdge = BorderStroke(1.5.dp, c.hairline),
                cardIn = UpIn, cardOut = UpOut, textIn = SoftIn, textOut = SoftOut,
            )
        }
        // Renksiz temalar: yuvarlak, sade; önceki görünümleri.
        VisualTheme.Ufuk, VisualTheme.CarPlay, VisualTheme.Classic -> {
            val edge = if (c.isDark) Color(0xFF3A3A3F) else Color(0xFFB8B8C0)
            val chip = SolidColor(c.text.copy(alpha = if (c.isDark) 0.12f else 0.07f))
            ControlSkin(
                key = CircleShape, keyFill = chip, keyEdge = null,
                onFill = SolidColor(accent), onEdge = null, onInk = onActiveColor(),
                art = RoundedCornerShape(28.dp), artEdge = null, artEmpty = Brush.linearGradient(listOf(Color(0xFFFF6482), Color(0xFFBF5AF2))),
                play = CircleShape, playFill = chip, playEdge = null, playInk = c.text,
                source = CircleShape,
                track = RoundedCornerShape(6.dp), trackFill = SolidColor(c.text),
                bar = SolidColor(c.bar ?: if (c.isDark) Color(0xFF0A0A0B) else Color(0xFFE6E6EB)), barItem = null,
                barTop = { drawRect(edge, size = Size(size.width, 3.dp.toPx())) }, divider = edge,
                card = RoundedCornerShape(28.dp), cardFill = SolidColor(c.card), cardEdge = BorderStroke(2.dp, edge),
                cardIn = UpIn, cardOut = UpOut, textIn = SoftIn, textOut = SoftOut,
            )
        }
    }
}
