package app.pano.launcher.cluster

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.navigation.ClusterGuide
import app.pano.launcher.settings.VisualTheme
import app.pano.launcher.ui.theme.PanoColors
import app.pano.launcher.vehicle.Gear

/*
 * Göstergenin temaya göre görünümü (tasarım: Gemini, Batuhan'ın onayladığı sekiz taslak, 28.12.2026).
 * Taslaklardaki örnek yol sahnesinin yerinde canlı harita var. Batarya, menzil, güç, saat, sıcaklık ve hız sınırı
 * BYD'nin üstte kalan katmanlarında zaten yazdığı için tekrarlanmaz. Yazılar güvenli alanda kalır (ClusterScreen, SAFE):
 * x 64–850, y 95–372. Ölçüler 1280×480 tuvalinedir.
 */

/**
 * Göstergede gösterilecek her şey; bilinmeyen değer null. [limit] Pano rotasının hız sınırı: yazılmaz (sınırı BYD
 * katmanı gösteriyor), yalnızca aşılınca hız kırmızı olur.
 */
internal class ClusterData(
    val speed: Int?, val gear: Gear?, val guide: ClusterGuide?, val title: String?, val artist: String?, val limit: Int? = null,
) {
    val over: Boolean get() = speed != null && limit != null && speed > limit
}

/** Hız sınırı aşılınca rakamın rengi; bütün temalarda aynı. */
private val OverSpeed = Color(0xFFFF5A4D)

/** Haritada aracın durduğu bölge: [left]–[right] arasının ortası, [bottom]'ın üstü. */
internal class ClusterFrame(val left: Int, val right: Int = 850, val bottom: Int = 372)

/**
 * Gösterge paketi etkinken araç oku göstergenin tam ortasında (x 640) durur; paketteki temaların harita açıklığı buna göredir.
 * Sağdaki küçük sürüş destek penceresi x 850'den sonra başlar. BYD ortada bir sayfa açarsa (uyarı, menü) o sayfa haritanın üstünü örter.
 */
internal fun packageFrame(theme: VisualTheme) = ClusterFrame(430, bottom = if (theme == VisualTheme.Alloy) 235 else 372)

internal fun clusterFrame(theme: VisualTheme): ClusterFrame = when (theme) {
    VisualTheme.Ufuk -> ClusterFrame(270)
    VisualTheme.Horizon -> ClusterFrame(330)
    VisualTheme.Panorama -> ClusterFrame(440)
    VisualTheme.HyperX -> ClusterFrame(520)
    VisualTheme.Alloy -> ClusterFrame(64, bottom = 205)
    VisualTheme.Titan -> ClusterFrame(400)
    VisualTheme.CarPlay -> ClusterFrame(352)
    VisualTheme.Clear -> ClusterFrame(430)
    VisualTheme.Cift -> ClusterFrame(430)
    VisualTheme.Classic -> ClusterFrame(590)
}

@Composable
internal fun ClusterSkin(theme: VisualTheme, d: ClusterData, c: PanoColors) {
    val a = c.accent ?: c.text
    when (theme) {
        VisualTheme.Ufuk -> UfukSkin(d, c)
        VisualTheme.Horizon -> HorizonSkin(d, c, a)
        VisualTheme.Panorama -> PanoramaSkin(d, c, a)
        VisualTheme.HyperX -> HyperSkin(d, c, a)
        VisualTheme.Alloy -> AlloySkin(d, c, a)
        VisualTheme.Titan -> TitanSkin(d, c, a)
        VisualTheme.CarPlay -> CarPlaySkin(d, c)
        // Asıl görünümü gösterge paketindeki "Çift Kadran"; paket yoksa kutusuz sade düzen.
        VisualTheme.Clear, VisualTheme.Cift -> ClearSkin(d, c, a)
        VisualTheme.Classic -> ClassicSkin(d, c)
    }
}

// ---- Ortak parçalar ----

private fun Modifier.at(x: Int, y: Int) = offset(x.dp, y.dp)

/** Tuval birimiyle (1280×480) çizim. */
@Composable
private fun Art(draw: DrawScope.() -> Unit) = Canvas(Modifier.fillMaxSize()) {
    scale(size.width / 1280f, pivot = Offset.Zero) { draw() }
}

private fun poly(vararg p: Pair<Number, Number>) = Path().apply {
    p.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x.toFloat(), y.toFloat()) else lineTo(x.toFloat(), y.toFloat()) }
    close()
}

/** Yuvarlak çerçevenin dışını [brush] ile kapatır: altındaki harita yalnızca pencerede görünür. */
private fun DrawScope.windowMask(r: Rect, radius: Float, brush: Brush) {
    val path = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(0f, 0f, 1280f, 480f)); addRoundRect(RoundRect(r, CornerRadius(radius)))
    }
    drawPath(path, brush)
}

@Composable
private fun Speed(d: ClusterData, c: PanoColors, size: Int, weight: FontWeight, unit: Color, modifier: Modifier, below: Boolean = false) {
    val number: @Composable () -> Unit = {
        Text(d.speed?.toString() ?: "—", color = if (d.over) OverSpeed else c.text, fontSize = size.sp, lineHeight = size.sp, fontWeight = weight, maxLines = 1, softWrap = false)
    }
    if (below) Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        number(); Text("km/sa", color = unit, fontSize = 20.sp, lineHeight = 22.sp)
    } else Row(modifier, verticalAlignment = Alignment.Bottom) {
        number(); Text("km/sa", color = unit, fontSize = 22.sp, maxLines = 1, softWrap = false,
            modifier = Modifier.padding(start = 10.dp, bottom = (size * 0.16f).dp))
    }
}

@Composable
private fun Gears(d: ClusterData, on: Color, off: Color, size: TextUnit, gap: Int, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
        Gear.entries.forEach { g ->
            val active = d.gear == g
            Text(g.name, color = if (active) on else off, fontSize = size, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

/** Yön varsa ok, mesafe ve sokak; yoksa çalan müzik; o da yoksa [empty] (null ise hiçbir şey). */
@Composable
private fun Info(
    d: ClusterData, c: PanoColors, arrow: Color, distance: Color, width: Int, modifier: Modifier,
    size: Int = 36, weight: FontWeight = FontWeight.SemiBold, sub: Color = c.secondary, empty: String? = null,
) {
    val g = d.guide
    when {
        g != null -> Row(modifier.width(width.dp), verticalAlignment = Alignment.CenterVertically) {
            if (g.icon != 0) ManeuverArrow(g.icon, arrow, Modifier.padding(end = 10.dp).size((size * 1.35f).dp))
            Column {
                Text(g.distance, color = distance, fontSize = size.sp, lineHeight = (size + 4).sp, fontWeight = weight, maxLines = 1, softWrap = false)
                if (g.road.isNotBlank()) Text(g.road, color = sub, fontSize = 18.sp, lineHeight = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        d.title != null -> Column(modifier.width(width.dp)) {
            Text(d.title, color = c.text, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!d.artist.isNullOrBlank()) Text(d.artist, color = sub, fontSize = 18.sp, lineHeight = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        empty != null -> Text(empty, color = c.secondary, fontSize = 20.sp, modifier = modifier.width(width.dp))
    }
}

/** Haritanın kenarlarını zemine karıştırır: sol [solid]'e kadar kapalı, [clear]'da açık; BYD katmanlarının altı koyu. */
private fun DrawScope.fade(base: Color, solid: Int, clear: Int, top: Float = 0.9f) {
    val all = Size(1280f, 480f)
    drawRect(Brush.horizontalGradient(0f to base, solid / 1280f to base.copy(alpha = 0.9f), clear / 1280f to Color.Transparent, startX = 0f, endX = 1280f), size = all)
    drawRect(Brush.horizontalGradient(790 / 1280f to Color.Transparent, 870 / 1280f to base.copy(alpha = 0.9f), 1f to base, startX = 0f, endX = 1280f), size = all)
    drawRect(Brush.verticalGradient(0f to base.copy(alpha = top), 0.2f to base.copy(alpha = top * 0.4f), 0.35f to Color.Transparent, startY = 0f, endY = 480f), size = all)
    drawRect(Brush.verticalGradient(0.68f to Color.Transparent, 0.78f to base.copy(alpha = 0.7f), 1f to base, startY = 0f, endY = 480f), size = all)
}

// ---- Temalar ----

/** Ufuk: sade siyah; hız haritanın üstünde ortada, vites ve yön solda. */
@Composable
private fun UfukSkin(d: ClusterData, c: PanoColors) {
    Art {
        fade(c.background, 200, 400)
        // Hızın arkası: harita çizgileri rakamı bölmesin.
        drawRect(Brush.radialGradient(listOf(c.background.copy(alpha = 0.85f), Color.Transparent), Offset(560f, 145f), 210f), Offset(350f, 0f), Size(420f, 360f))
    }
    Gears(d, c.text, c.tertiary, 28.sp, 18, Modifier.at(64, 100))
    Info(d, c, c.text, c.text, 230, Modifier.at(64, 160))
    Box(Modifier.at(400, 90).width(320.dp), contentAlignment = Alignment.TopCenter) { Speed(d, c, 104, FontWeight.Light, c.secondary, Modifier) }
}

/** Gece Ufku: ufukta gün batımı ve şehir silueti, tek sıcak vurgu. */
@Composable
private fun HorizonSkin(d: ClusterData, c: PanoColors, a: Color) {
    val base = Color(0xFF0B1020)
    Art {
        fade(base, 230, 460)
        val y = 96f
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1020), Color(0xFF2A2433), a.copy(alpha = 0.55f)), 0f, y), size = Size(1280f, y))
        drawRect(Brush.verticalGradient(listOf(a.copy(alpha = 0.35f), Color.Transparent), y, y + 60), Offset(0f, y), Size(1280f, 60f))
        // Sabit siluet; gerçek binaları göstermez, süs.
        val w = intArrayOf(46, 30, 62, 38, 54, 26, 70, 34); val h = intArrayOf(12, 22, 9, 28, 15, 34, 11, 20)
        var x = 0f; var i = 0
        while (x < 1280f) { drawRect(base, Offset(x, y - h[i % 8]), Size(w[i % 8].toFloat(), h[i % 8].toFloat())); x += w[i % 8] + 8; i++ }
        drawRect(Brush.horizontalGradient(listOf(base, base.copy(alpha = 0.6f), Color.Transparent), 0f, 420f), size = Size(420f, 480f))
    }
    Speed(d, c, 112, FontWeight.Light, c.secondary, Modifier.at(64, 118))
    Gears(d, a, c.tertiary, 30.sp, 20, Modifier.at(66, 250))
    if (d.guide != null || d.title != null) Box(Modifier.at(560, 112).clip(RoundedCornerShape(18.dp)).background(c.glass).padding(14.dp, 8.dp)) {
        Info(d, c, a, a, 260, Modifier)
    }
}

/** Panoramik: eğik cam kolon, mavi ışık kenarları, üstte yön çentiği. */
@Composable
private fun PanoramaSkin(d: ClusterData, c: PanoColors, a: Color) {
    val info = d.guide != null || d.title != null
    Art {
        fade(Color(0xFF02040A), 250, 470)
        val panel = poly(250 to 0, 510 to 0, 330 to 480, 30 to 480)
        drawPath(panel, Brush.verticalGradient(listOf(Color(0xF20A1424), Color(0xF214253C), Color(0xF2070D18)), 0f, 480f))
        drawLine(Brush.verticalGradient(listOf(Color.Transparent, a, a.copy(alpha = 0.2f)), 0f, 480f), Offset(510f, 0f), Offset(330f, 480f), 3f)
        drawLine(Brush.verticalGradient(listOf(Color.Transparent, a.copy(alpha = 0.7f), Color.Transparent), 0f, 480f), Offset(250f, 0f), Offset(30f, 480f), 2f)
        if (info) {
            val notch = Path().apply { moveTo(470f, 92f); lineTo(520f, 92f); lineTo(556f, 164f); lineTo(806f, 164f); lineTo(842f, 92f); lineTo(1280f, 92f) }
            drawPath(poly(520 to 92, 842 to 92, 806 to 164, 556 to 164), Color(0xF20A1424))
            drawPath(notch, a.copy(alpha = 0.75f), style = Stroke(2f))
        }
        val tab = poly(128 to 306, 372 to 306, 352 to 358, 104 to 358)
        drawPath(tab, a.copy(alpha = 0.10f)); drawPath(tab, a.copy(alpha = 0.6f), style = Stroke(1.5f))
    }
    Box(Modifier.at(144, 142).width(260.dp), contentAlignment = Alignment.TopCenter) { Speed(d, c, 112, FontWeight.Bold, c.secondary, Modifier, below = true) }
    Box(Modifier.at(110, 312).width(256.dp), contentAlignment = Alignment.TopCenter) { Gears(d, a, c.secondary, 30.sp, 26, Modifier) }
    Info(d, c, a, c.text, 226, Modifier.at(572, 98), size = 32)
}

/** HyperX: karbon panel, kırmızı enerji yarığı, tuş gibi vitesler, eğik kırmızı yön bayrağı. */
@Composable
private fun HyperSkin(d: ClusterData, c: PanoColors, a: Color) {
    Art {
        fade(Color(0xFF0A0A0C), 300, 560)
        // Eğik yarık: panelle haritanın sınırı.
        drawPath(poly(548 to 0, 610 to 0, 420 to 480, 358 to 480), Brush.horizontalGradient(listOf(Color(0xFF5A0712), a, Color(0xFF5A0712)), 370f, 600f))
        drawLine(Color(0xFFFFC9CF), Offset(579f, 0f), Offset(389f, 480f), 2.5f)
        val panel = poly(0 to 92, 372 to 92, 446 to 160, 446 to 238, 396 to 372, 0 to 372)
        drawPath(panel, Brush.verticalGradient(listOf(Color(0xFF1D1E25), Color(0xFF0E0E12)), 92f, 372f))
        drawPath(panel, c.hairline, style = Stroke(2f))
        drawRect(a, Offset(200f, 90f), Size(150f, 5f))
        Gear.entries.forEachIndexed { i, g ->
            val x = 64f + i * 78
            val key = poly(x + 14 to 306, x + 70 to 306, x + 56 to 358, x to 358)
            if (d.gear == g) drawPath(key, a) else { drawPath(key, c.raised); drawPath(key, c.hairline, style = Stroke(1.5f)) }
        }
        if (d.guide != null) drawPath(poly(604 to 98, 850 to 98, 850 to 172, 576 to 172), a)
        else if (d.title != null) drawPath(poly(604 to 98, 850 to 98, 850 to 172, 576 to 172), Color(0xF2141519))
    }
    Speed(d, c, 122, FontWeight.Bold, a, Modifier.at(64, 140))
    Gear.entries.forEachIndexed { i, g ->
        Text(g.name, color = if (d.gear == g) Color.White else c.secondary, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.at(64 + i * 78, 315).width(70.dp))
    }
    Info(d, c, Color.White, Color.White, 224, Modifier.at(616, 104), size = 32, weight = FontWeight.Bold, sub = Color(0xE6FFFFFF))
}

/** Kızıl Alaşım: altta birbirine geçen levhalar; ortada hız, solda yön, sağda müzik. */
@Composable
private fun AlloySkin(d: ClusterData, c: PanoColors, a: Color) {
    Art {
        fade(Color(0xFF0A0607), 40, 160)
        drawRect(Color(0xFF0A0607), Offset(0f, 372f), Size(1280f, 108f))
        val red = Brush.verticalGradient(listOf(Color(0xFF8E1622), Color(0xFF4D0A12)), 236f, 372f)
        val left = poly(84 to 238, 330 to 238, 292 to 372, 58 to 372, 58 to 264)
        val right = poly(584 to 238, 830 to 238, 856 to 264, 856 to 372, 622 to 372)
        val gold = Brush.verticalGradient(listOf(a, a.copy(alpha = 0.35f)), 200f, 372f)
        listOf(left, right).forEach { drawPath(it, red); drawPath(it, gold, style = Stroke(2f)) }
        val center = poly(346 to 198, 568 to 198, 624 to 372, 290 to 372)
        drawPath(center, Brush.verticalGradient(listOf(Color(0xFF2E2829), Color(0xFF141011)), 198f, 372f))
        drawPath(center, gold, style = Stroke(3f))
    }
    Box(Modifier.at(327, 206).width(260.dp), contentAlignment = Alignment.TopCenter) { Gears(d, a, c.tertiary, 26.sp, 20, Modifier) }
    Box(Modifier.at(307, 238).width(300.dp), contentAlignment = Alignment.TopCenter) { Speed(d, c, 92, FontWeight.Bold, a, Modifier, below = true) }
    val route = ClusterData(d.speed, d.gear, d.guide, null, null, d.limit)
    val music = ClusterData(d.speed, d.gear, null, d.title, d.artist, d.limit)
    Info(route, c, a, c.text, 214, Modifier.at(78, 274), size = 34, empty = "Rota yok")
    Info(music, c, a, c.text, 204, Modifier.at(632, 280), sub = a, empty = "Müzik yok")
}

/** Titan: solda hız cetveli, haritada ölçüm köşeleri, buz mavisi vurgu. */
@Composable
private fun TitanSkin(d: ClusterData, c: PanoColors, a: Color) {
    val top = 104f; val bottom = 362f; val max = 160f
    fun yOf(v: Float) = bottom - (bottom - top) * (v / max).coerceIn(0f, 1f)
    Art {
        fade(Color(0xFF0E1215), 330, 500)
        for (v in 0..160 step 5) {
            val major = v % 20 == 0
            drawLine(if (major) c.secondary else c.hairline, Offset(108f, yOf(v.toFloat())), Offset(if (major) 128f else 118f, yOf(v.toFloat())), 1.5f)
        }
        d.speed?.let { s ->
            val y = yOf(s.toFloat())
            val mark = if (d.over) OverSpeed else a
            drawLine(mark, Offset(106f, bottom), Offset(106f, y), 4f)
            drawPath(poly(132 to y, 146 to y - 9, 146 to y + 9), mark)
        }
        // Harita çerçevesi: yalnızca köşeler.
        val l = 392f; val r = 848f; val t = 98f; val b = 370f; val k = 24f
        for ((x, dx) in listOf(l to k, r to -k)) for ((y, dy) in listOf(t to k, b to -k)) {
            drawLine(a.copy(alpha = 0.7f), Offset(x, y), Offset(x + dx, y), 2f); drawLine(a.copy(alpha = 0.7f), Offset(x, y), Offset(x, y + dy), 2f)
        }
    }
    for (v in 0..160 step 40) Text("$v", color = c.secondary, fontSize = 15.sp, lineHeight = 18.sp, textAlign = TextAlign.End,
        modifier = Modifier.at(64, (yOf(v.toFloat()) - 9).toInt()).width(36.dp))
    Gears(d, a, c.tertiary, 28.sp, 22, Modifier.at(166, 106))
    Speed(d, c, 108, FontWeight.Light, a, Modifier.at(160, 172))
    if (d.guide != null || d.title != null) Box(Modifier.at(410, 112).background(c.glass).padding(12.dp, 6.dp)) {
        Info(d, c, a, a, 270, Modifier, size = 34, weight = FontWeight.Medium)
    }
}

/** CarPlay: renkli duvar kâğıdı, camlı hız kartı, yuvarlak harita penceresi, yüzen yön hapı. */
@Composable
private fun CarPlaySkin(d: ClusterData, c: PanoColors) {
    Art {
        val wall = Brush.linearGradient(listOf(Color(0xFF16357F), Color(0xFF1B1A55), Color(0xFF32105C), Color(0xFF14061F)), Offset.Zero, Offset(1280f, 480f))
        val window = Rect(352f, 97f, 850f, 371f)
        windowMask(window, 26f, wall)
        drawRoundRect(Color(0x40FFFFFF), window.topLeft, window.size, CornerRadius(26f), style = Stroke(1.5f))
        drawRoundRect(Color(0x26FFFFFF), Offset(64f, 97f), Size(272f, 274f), CornerRadius(26f))
        drawRoundRect(Color(0x40FFFFFF), Offset(64f, 97f), Size(272f, 274f), CornerRadius(26f), style = Stroke(1.5f))
    }
    Box(Modifier.at(64, 128).width(272.dp), contentAlignment = Alignment.TopCenter) { Speed(d, c, 118, FontWeight.SemiBold, Color(0xCCFFFFFF), Modifier, below = true) }
    Row(Modifier.at(84, 308).clip(RoundedCornerShape(24.dp)).background(Color(0x33000000)).padding(4.dp)) {
        Gear.entries.forEach { g ->
            val on = d.gear == g
            Box(Modifier.size(56.dp, 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) Color(0xFF0A84FF) else Color.Transparent), contentAlignment = Alignment.Center) {
                Text(g.name, color = if (on) Color.White else Color(0xB3FFFFFF), fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (d.guide != null || d.title != null) Row(Modifier.at(368, 110).clip(RoundedCornerShape(20.dp)).background(Color(0xE6252345))
        .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(20.dp)).padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Info(d, c, Color(0xFF4DA3FF), Color.White, 260, Modifier, size = 34, sub = Color(0xCCFFFFFF))
    }
}

/** Sade: solda düz zemin üstünde büyük, ince hız; altında vites ve yön. */
@Composable
private fun ClearSkin(d: ClusterData, c: PanoColors, a: Color) {
    Art { fade(c.background, 380, 480) }
    Speed(d, c, 140, FontWeight.Light, c.secondary, Modifier.at(64, 100))
    Gears(d, a, c.tertiary, 34.sp, 26, Modifier.at(68, 258))
    Info(d, c, a, c.text, 330, Modifier.at(64, 312), size = 40, sub = c.secondary)
}

/** Klasik: siyah zemin, koyu kartlar; ortada ince hız, solda yön/müzik, sağda harita kartı. */
@Composable
private fun ClassicSkin(d: ClusterData, c: PanoColors) {
    Art {
        val window = Rect(590f, 97f, 850f, 371f)
        windowMask(window, 22f, Brush.verticalGradient(listOf(Color.Black, Color.Black)))
        drawRoundRect(c.hairline, window.topLeft, window.size, CornerRadius(22f), style = Stroke(1.5f))
        drawRoundRect(c.card, Offset(64f, 97f), Size(240f, 274f), CornerRadius(22f))
        drawRoundRect(c.hairline, Offset(64f, 97f), Size(240f, 274f), CornerRadius(22f), style = Stroke(1.5f))
    }
    Box(Modifier.at(64, 97).size(240.dp, 274.dp), contentAlignment = Alignment.Center) {
        Info(d, c, c.text, c.text, 204, Modifier.widthIn(max = 204.dp), size = 34, empty = "Rota yok")
    }
    Box(Modifier.at(304, 122).width(286.dp), contentAlignment = Alignment.TopCenter) { Speed(d, c, 120, FontWeight.Light, c.secondary, Modifier, below = true) }
    Box(Modifier.at(304, 304).width(286.dp), contentAlignment = Alignment.TopCenter) { Gears(d, c.text, c.tertiary, 32.sp, 24, Modifier) }
}
