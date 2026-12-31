package app.pano.launcher.assistant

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.VisualTheme
import app.pano.launcher.ui.AlloyKeyOnBrush
import app.pano.launcher.ui.AlloyKeyShape
import app.pano.launcher.ui.AlloyPanelShape
import app.pano.launcher.ui.Gold
import app.pano.launcher.ui.HyperKeyBrush
import app.pano.launcher.ui.HyperPanelShape
import app.pano.launcher.ui.HyperRed
import app.pano.launcher.ui.HyperSlant
import app.pano.launcher.ui.PanoramaLight
import app.pano.launcher.ui.SlantShape
import app.pano.launcher.ui.TileBrush
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano

/**
 * Asistan göstergesinin temaya göre değişen kısmı. İskelet (simge, başlık, tek satır, kapat düğmesi ve
 * ölçüleri) her temada aynıdır ([AssistantOverlay]); burada yalnızca köşe, zemin, kenar, renk ve geçiş var.
 */
internal class AssistantSkin(
    val shape: Shape,
    /** Opak: arkadaki kartların yazısı metne karışmasın. */
    val fill: Brush,
    val edge: BorderStroke,
    /** Durum simgesinin ve kapat düğmesinin biçimi. */
    val orb: Shape,
    val key: Shape,
    val keyFill: Brush,
    val keyEdge: BorderStroke?,
    val listen: Color, val think: Color, val speak: Color, val fail: Color,
    val enter: EnterTransition, val exit: ExitTransition,
    /** Eğik ya da kesik kenar içeriğe değmesin diye yan boşluk. */
    val side: Dp = 28.dp,
    /** Zeminin üstüne çizilen süs; [Color] o anki durumun rengi. */
    val decor: DrawScope.(Color) -> Unit = {},
)

private val RiseIn = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 3 }
private val RiseOut = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 3 }
/** Eğik kenarlı temalar: panel kenarın yönünde kayarak gelir. */
private val SweepIn = fadeIn(tween(140)) + slideInHorizontally(tween(220)) { -it / 6 }
private val SweepOut = fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { it / 6 }

@Composable
internal fun assistantSkin(): AssistantSkin {
    val c = LocalPano.current
    val look = LocalStyle.current.look
    val plainKey = SolidColor(c.text.copy(alpha = 0.10f))
    return when (look) {
        VisualTheme.Horizon -> AssistantSkin(
            RoundedCornerShape(28.dp), Brush.verticalGradient(listOf(Color(0xFF203650), Color(0xFF0B1826))), BorderStroke(1.dp, c.hairline),
            CircleShape, CircleShape, plainKey, null,
            listen = Color(0xFFFFB47A), think = Color(0xFFC3B0FF), speak = Color(0xFF8FE0BE), fail = Color(0xFFFF6B5E),
            enter = RiseIn, exit = RiseOut,
            // Panelin altında ufuk çizgisi gibi sönen ışık.
            decor = { color -> drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color.copy(alpha = 0.8f), Color.Transparent)), Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) },
        )
        VisualTheme.Panorama -> AssistantSkin(
            SlantShape, Brush.linearGradient(listOf(Color(0xFF0D1D35), Color(0xFF060D1A))),
            BorderStroke(1.5.dp, Brush.verticalGradient(listOf(Color(0xCC4E9AE0), Color(0x40406C9C)))),
            SlantShape, SlantShape, TileBrush, BorderStroke(1.dp, c.hairline),
            listen = Color(0xFF57C7FF), think = Color(0xFF9A8CFF), speak = Color(0xFF5BE0C0), fail = Color(0xFFFF5A4F),
            enter = SweepIn, exit = SweepOut, side = 56.dp,
            decor = { color -> drawRect(Brush.horizontalGradient(listOf(Color.Transparent, PanoramaLight, color, Color.Transparent)), Offset(0f, 0f), Size(size.width, 3.dp.toPx())) },
        )
        VisualTheme.HyperX -> AssistantSkin(
            HyperPanelShape, Brush.verticalGradient(listOf(Color(0xFF1B1C23), Color(0xFF0B0B0F))),
            BorderStroke(2.dp, Brush.horizontalGradient(0f to HyperRed, 0.35f to Color(0xFF6E0415), 1f to c.hairline)),
            HyperSlant, HyperSlant, HyperKeyBrush, BorderStroke(2.dp, c.hairline),
            // Vurgu zaten kırmızı: hata kehribar ki dinlemeyle karışmasın.
            listen = HyperRed, think = Color(0xFFABADB8), speak = Color(0xFFF7F7F9), fail = Color(0xFFFFB020),
            enter = SweepIn, exit = SweepOut, side = 36.dp,
            decor = { color -> drawRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent), endX = size.width * 0.4f)) },
        )
        VisualTheme.Alloy -> AssistantSkin(
            // Grafit: alttaki kızıl levhalardan ayrılsın.
            AlloyPanelShape, Brush.verticalGradient(listOf(Color(0xFF2E2728), Color(0xFF171213), Color(0xFF0D0A0B))),
            BorderStroke(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFE0A0), Gold, Color(0xFF7A5420)))),
            CutCornerShape(topEnd = 18.dp, bottomStart = 18.dp), AlloyKeyShape, AlloyKeyOnBrush, BorderStroke(1.5.dp, Gold.copy(alpha = 0.6f)),
            listen = Gold, think = Color(0xFFC9B6AE), speak = Color(0xFFFFF0D0), fail = Color(0xFFFF8A5C),
            // İki yana açılan levha.
            enter = fadeIn(tween(120)) + expandHorizontally(tween(240), androidx.compose.ui.Alignment.CenterHorizontally),
            exit = fadeOut(tween(160)) + shrinkHorizontally(tween(200), androidx.compose.ui.Alignment.CenterHorizontally),
            side = 40.dp,
        )
        VisualTheme.Titan -> AssistantSkin(
            RoundedCornerShape(4.dp), Brush.verticalGradient(listOf(Color(0xFF2B333A), Color(0xFF1C2227))), BorderStroke(1.dp, Color(0xFF47535C)),
            RoundedCornerShape(4.dp), RoundedCornerShape(4.dp), SolidColor(c.raised), BorderStroke(1.dp, c.hairline),
            listen = Color(0xFFA5E1FF), think = Color(0xFFB0BBC3), speak = Color(0xFFF1F5F7), fail = Color(0xFFFF8A70),
            enter = fadeIn(tween(120)) + expandVertically(tween(200), androidx.compose.ui.Alignment.Bottom),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180), androidx.compose.ui.Alignment.Bottom),
            // Üst kenarda hız cetvelindeki gibi ölçüm çizgileri.
            decor = { color ->
                val step = 20.dp.toPx()
                var x = step
                var i = 1
                while (x < size.width) {
                    val long = i % 5 == 0
                    drawRect(if (long) color.copy(alpha = 0.8f) else Color(0xFF5B6871), Offset(x, 0f), Size(1.5.dp.toPx(), (if (long) 12 else 7).dp.toPx()))
                    x += step; i++
                }
            },
        )
        VisualTheme.Cift -> AssistantSkin(
            RoundedCornerShape(28.dp), Brush.verticalGradient(listOf(Color(0xF5141D44), Color(0xF50A1028))), BorderStroke(1.dp, c.hairline),
            CircleShape, CircleShape, SolidColor(c.raised), null,
            listen = Color(0xFF7FA6FF), think = c.secondary, speak = Color(0xFFB58CFF), fail = Color(0xFFFF7A7A), enter = RiseIn, exit = RiseOut,
        )
        VisualTheme.Clear -> AssistantSkin(
            RoundedCornerShape(32.dp), SolidColor(c.card), BorderStroke(1.5.dp, c.hairline),
            CircleShape, CircleShape, SolidColor(c.raised), null,
            listen = c.accent ?: c.text, think = c.secondary, speak = if (c.isDark) Color(0xFF3DDC68) else Color(0xFF007A2B),
            fail = if (c.isDark) Color(0xFFFF5A4D) else Color(0xFFC40012), enter = RiseIn, exit = RiseOut,
        )
        VisualTheme.CarPlay -> AssistantSkin(
            RoundedCornerShape(40.dp),
            Brush.verticalGradient(if (c.isDark) listOf(Color(0xFF35353B), Color(0xFF1C1C20)) else listOf(Color(0xFFFFFFFF), Color(0xFFF0F0F5))),
            BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (c.isDark) 0.30f else 0.9f), Color.White.copy(alpha = 0.05f)))),
            CircleShape, CircleShape, plainKey, null,
            listen = Accent.Blue, think = Color(0xFFBF5AF2), speak = Accent.Green, fail = Accent.Red, enter = RiseIn, exit = RiseOut,
        )
        VisualTheme.Ufuk, VisualTheme.Classic -> AssistantSkin(
            RoundedCornerShape(if (look == VisualTheme.Classic) 36.dp else 32.dp), SolidColor(c.card), BorderStroke(1.dp, c.hairline),
            CircleShape, CircleShape, plainKey, null,
            listen = Accent.Blue, think = Color(0xFFBF5AF2), speak = Accent.Green, fail = Accent.Red, enter = RiseIn, exit = RiseOut,
        )
    }
}
