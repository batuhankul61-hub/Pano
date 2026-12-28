package app.pano.launcher.cluster

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.ClusterGuide
import app.pano.launcher.navigation.ClusterNav
import app.pano.launcher.navigation.NavHub
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.settings.Settings
import app.pano.launcher.ui.LiveMap
import app.pano.launcher.ui.hasLocationPermission
import app.pano.launcher.ui.rememberMapControls
import app.pano.launcher.ui.theme.DarkPano
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.PanoColors
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Göstergenin tasarım tuvali: BYD sanal ekranı 1280×480 piksel. Ölçüler bu tuvale göre yazılır. */
private const val CANVAS_W = 1280f

/**
 * BYD katmanlarının örtmediği alan (tuval birimi). Pano açıkken göstergenin ızgaralı fotoğraflarından ölçüldü (26.12.2026, ±10):
 * - üst bant (sol üstte "km/h", saat, High D ECO, sıcaklık, AD) y 0–50, tam genişlik; altında simgeler (müzik, şarkı adı, far)
 *   x 590–800, y 55–90; sağ üstte "30"/direksiyon simgeleri x 1110–1215, y 50–90;
 * - hız sınırı x 955–1015, y 85–145;
 * - sürüş destek kutusu (yarı saydam) x 850–1225, y 148–368;
 * - alt bant (kW, batarya/menzil, ODO) y 377'den aşağısı, tam genişlik;
 * - sol kenarda park sensörü simgesi x 0–40, y 300–340 (vites yazısının dibine giriyordu).
 * BYD'nin kendi hızı Pano açıkken gizleniyor: hızı yalnızca Pano gösteriyor.
 */
private const val SAFE_START = 64
private const val SAFE_TOP = 95
private const val SAFE_END = 850
private const val SAFE_BOTTOM = 372

/**
 * Sürücü göstergesi: arkada tüm ekranı kaplayan, kenarları zemine karışan eğik sürüş haritası; solda hız ve vites,
 * haritanın üstünde navigasyonda yön kartı, yoksa çalan müzik. Batarya ve menzil
 * BYD'nin alt çubuğunda olduğu için burada yok.
 * [liveSpeed] ise hız yalnızca [ClusterMap.speed]'den (doğrudan araç; okunamazsa "—"), değilse (deneme/önizleme)
 * [VehicleHub]'dan gelir.
 * Renkler seçili temadan ([LocalPano]); bilinmeyen değer "—" olarak kalır, uydurulmaz.
 */
@Composable
fun ClusterScreen(grid: Boolean = false, liveSpeed: Boolean = false) {
    // Gösterge her zaman gece görünümünde: gündüz hâli olan temalarda (Ufuk, CarPlay, Klasik) BYD'nin koyu katmanları
    // açık zeminde yamalı duruyordu.
    val colors = LocalPano.current.let { if (it.isDark) it else DarkPano }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        // Gerçek piksel genişliği ne olursa olsun tuval 1280 birim: yoğunluk buna göre ayarlanır.
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        CompositionLocalProvider(
            LocalDensity provides Density(widthPx / CANVAS_W, fontScale = 1f),
            LocalPano provides colors,
            LocalTextStyle provides LocalTextStyle.current.copy(color = colors.text),
        ) {
            ClusterCanvas(colors, liveSpeed)
            if (grid) CalibrationGrid()
        }
    }
}

/**
 * Ölçüm ızgarası (yalnızca deneme, `izgara` ile): BYD'nin üstüne çizdiği katmanlar ekran görüntüsünde çıkmıyor,
 * yalnızca göstergenin fotoğrafında görünüyor. Her 40 birimde ince, her 160'ta kalın çizgi ve koordinat; güvenli alan sarı.
 */
@Composable
private fun CalibrationGrid() {
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width / CANVAS_W
        for (x in 0..1280 step 40) {
            val major = x % 160 == 0
            drawLine(if (major) Color(0xCCFFFFFF) else Color(0x55FFFFFF), Offset(x * u, 0f), Offset(x * u, size.height), if (major) 2f else 1f)
        }
        for (y in 0..480 step 40) {
            val major = y % 160 == 0
            drawLine(if (major) Color(0xCCFFFFFF) else Color(0x55FFFFFF), Offset(0f, y * u), Offset(size.width, y * u), if (major) 2f else 1f)
        }
        drawRect(Color(0xFFFFD000), Offset(SAFE_START * u, SAFE_TOP * u),
            androidx.compose.ui.geometry.Size((SAFE_END - SAFE_START) * u, (SAFE_BOTTOM - SAFE_TOP) * u), style = Stroke(3f))
    }
    // Koordinat yazıları: x üstte ve ortada, y solda ve ortada; katmanın altında kalan yazı da başka yerde okunur.
    for (x in 0 until 1280 step 80) for (y in listOf(4, 204, 444)) {
        Text("$x", color = Color(0xFF7CF7FF), fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = (x + 3).dp, top = y.dp))
    }
    for (y in 40 until 480 step 40) for (x in listOf(4, 604, 1224)) {
        Text("$y", color = Color(0xFFFF9CF0), fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = x.dp, top = (y + 2).dp))
    }
}

/** Göstergedeki yakınlık ayarının sınırı (yarım kademe). */
internal const val CLUSTER_ZOOM_MAX = 4

/** Hıza göre yakınlık (yavaşta yakın, hızlıyken daha uzağı gösterir) + kullanıcının ayarı ([steps] yarım kademe). */
internal fun clusterZoom(speedKmh: Int?, steps: Int): Double {
    val base = when {
        speedKmh == null -> 16.6
        speedKmh < 30 -> 17.0
        speedKmh < 60 -> 16.6
        speedKmh < 90 -> 15.8
        else -> 15.0
    }
    return base + steps.coerceIn(-CLUSTER_ZOOM_MAX, CLUSTER_ZOOM_MAX) * 0.5
}

/** Haritanın görünür kısmının sol kenarı (hız bloğunun sağı); araç bununla [SAFE_END] arasının ortasında durur. */
private const val MAP_START = 350

@Composable
private fun ClusterCanvas(colors: PanoColors, liveSpeed: Boolean) {
    val hub by VehicleHub.state.collectAsState()
    val busSpeed by ClusterMap.speed.collectAsState()
    val vehicle = if (liveSpeed) hub.copy(speedKmh = busSpeed) else hub
    val notices by ClusterMap.notices.collectAsState()
    val own by PanoNav.state.collectAsState()
    val other by NavHub.state.collectAsState()
    val music by MediaHub.state.collectAsState()
    val guide = ClusterNav.guideOf(own, other)
    val accent = colors.accent ?: colors.text
    val context = LocalContext.current
    val granted = remember { hasLocationPermission(context) }
    val controls = rememberMapControls()
    val base = baseColor(colors)

    Box(Modifier.fillMaxSize().background(backdrop(colors))) {
        // Harita tüm göstergeyi kaplar: eğik, gidiş yönüne dönük sürüş görünümü (Gece Ufku kamerası). Araç hız bloğu ile
        // BYD'nin sağdaki sürüş destek kutusu arasında, alt çubuğun üstünde durur.
        LiveMap(
            Modifier.fillMaxSize(), dark = true, showLocation = granted,
            bottomInset = (480 - SAFE_BOTTOM) / 480f, endInset = (CANVAS_W - SAFE_END) / CANVAS_W,
            horizon = true, startInset = MAP_START / CANVAS_W, puckScale = 0.35f, cityFallback = true,
        )
        val zoom = clusterZoom(vehicle.speedKmh, Settings.state.value.clusterZoom)
        // Navigasyon aşaması ya da rota değişince kamera kendi sabit yakınlığına dönüyor; istenen yakınlık yeniden uygulanır
        // (zaten oradaysa bir şey yapmaz).
        LaunchedEffect(zoom, controls.hasLocation) {
            while (true) {
                controls.setTrackingZoom(zoom)
                delay(2_000)
            }
        }
        // Stil gelene kadar harita açık renk boş zemin; göstergede parlamasın.
        if (!controls.ready) Box(Modifier.fillMaxSize().background(base))
        EdgeFade(base)
        ThemeDecor(colors, accent)
        // BYD göstergesi kendi katmanlarını her zaman bizim ekranımızın üstüne çiziyor (araçta 26.12.2026 görüldü):
        // üst şerit, alt batarya/menzil çubuğu, sağda sürüş destek kutusu. Yazılar yalnızca [SAFE] alanında durur;
        // menzil ve batarya BYD'nin alt çubuğunda zaten var, burada tekrarlanmaz.
        Box(Modifier.fillMaxSize().padding(start = SAFE_START.dp, top = SAFE_TOP.dp, end = (CANVAS_W - SAFE_END).dp, bottom = (480 - SAFE_BOTTOM).dp)) {
            SpeedBlock(vehicle, colors, accent, Modifier.align(Alignment.CenterStart).width(290.dp))
            // Göstergeyi kapatmayan ikaz (tanınmayan kod): hız bloğunun altında tek satır.
            if (liveSpeed) notices.firstOrNull()?.let { n ->
                Text(if (notices.size > 1) "${n.label} (+${notices.size - 1})" else n.label, color = Color(0xFFFFC447), fontSize = 18.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).width(480.dp))
            }
            Box(Modifier.fillMaxSize().padding(start = (MAP_START - SAFE_START).dp)) {
                // Araç haritanın alt ortasında; yön kartı da şarkı da sol üstte, onu örtmez.
                if (guide != null) {
                    MapGuide(guide, accent, Modifier.align(Alignment.TopStart))
                } else music?.let { m ->
                    Column(Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(14.dp)).background(Color(0xB3000000))
                        .padding(horizontal = 14.dp, vertical = 8.dp).width(300.dp)) {
                        Text(m.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (m.artist.isNotBlank()) Text(m.artist, color = Color(0xFFB0B0B8), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // OpenStreetMap lisansı gereği veri kaynağı görünür kalmalı.
                Text("© OpenFreeMap © OpenMapTiles © OpenStreetMap", color = Color(0x99FFFFFF), fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
        if (vehicle.isPreview) {
            Text("Önizleme · araç verisi yok", color = colors.tertiary, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = SAFE_START.dp, top = (SAFE_BOTTOM - 26).dp))
        }
    }
}

/** Haritanın kenarlarının karıştığı renk: zeminin en koyu tonu. */
private fun baseColor(colors: PanoColors): Color = when {
    colors.horizon -> Color(0xFF0B1020)
    colors.panorama -> Color(0xFF02040A)
    colors.hyper -> Color(0xFF0A0A0C)
    colors.alloy -> Color(0xFF0A0607)
    colors.titan -> Color(0xFF0E1215)
    else -> colors.background
}

/**
 * Haritayı zemine kaynaştırır: solda hız bloğunun arkası koyu (okunsun), üstte ve altta BYD şeritlerinin altı,
 * sağda sürüş destek kutusunun altı hafifçe kararır. Kutu ya da çerçeve yok.
 */
@Composable
private fun EdgeFade(base: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width / CANVAS_W // tuval birimi → piksel
        drawRect(Brush.horizontalGradient(
            0f to base, (250 * u / size.width) to base.copy(alpha = 0.92f), (MAP_START * u / size.width) to base.copy(alpha = 0.55f),
            ((MAP_START + 120) * u / size.width) to Color.Transparent,
        ))
        // Sağda BYD'nin yarı saydam sürüş destek kutusu var; altındaki harita kutuyu bulandırmasın.
        drawRect(Brush.horizontalGradient(
            ((SAFE_END - 60) * u / size.width) to Color.Transparent, ((SAFE_END + 20) * u / size.width) to base.copy(alpha = 0.9f), 1f to base,
        ))
        drawRect(Brush.verticalGradient(
            0f to base.copy(alpha = 0.9f), (SAFE_TOP / 480f) to base.copy(alpha = 0.35f), ((SAFE_TOP + 70) / 480f) to Color.Transparent,
        ))
        drawRect(Brush.verticalGradient(
            ((SAFE_BOTTOM - 50) / 480f) to Color.Transparent, (SAFE_BOTTOM / 480f) to base.copy(alpha = 0.6f), 1f to base,
        ))
    }
}

/** Temanın zemini: kendi kimliği olan temalarda koyu degrade, diğerlerinde düz. */
private fun backdrop(colors: PanoColors): Brush {
    val a = colors.accent
    return when {
        colors.horizon && a != null -> Brush.verticalGradient(listOf(Color(0xFF0B1020), Color(0xFF1A1830), a.copy(alpha = 0.18f)))
        colors.panorama -> Brush.verticalGradient(listOf(Color(0xFF02040A), Color(0xFF07101E)))
        colors.hyper -> Brush.verticalGradient(listOf(Color(0xFF141416), Color(0xFF0A0A0C)))
        colors.alloy -> Brush.verticalGradient(listOf(Color(0xFF1A0D0E), Color(0xFF0A0607)))
        colors.titan -> Brush.verticalGradient(listOf(Color(0xFF1A2126), Color(0xFF0E1215)))
        else -> Brush.verticalGradient(listOf(colors.background, colors.background))
    }
}

/**
 * Temaya özgü süs. Üst (y 0–50) ve alt (y 377'den aşağı) BYD bantlarının altında kalanı görünmediği için süsler
 * güvenli alanın kenarlarında: Panoramik'te üstte mavi ışık çizgisi, HyperX'te eğik kırmızı yarık, Gece Ufku'nda ufuk
 * çizgisi, Kızıl Alaşım'da hız bloğunun yanında altın pah, Titan'da altta ölçüm çentikleri. Ufuk / CarPlay / Klasik sade.
 */
@Composable
private fun ThemeDecor(colors: PanoColors, accent: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width / CANVAS_W
        when {
            colors.panorama -> {
                val y = (SAFE_TOP - 6) * u
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent)), Offset(0f, y), size.copy(height = 2 * u))
                drawRect(Brush.verticalGradient(listOf(accent.copy(alpha = 0.10f), Color.Transparent), startY = y, endY = y + 40 * u),
                    Offset(0f, y + 2 * u), size.copy(height = 40 * u))
            }
            colors.hyper -> {
                val w = 46 * u; val skew = size.height * 0.40f; val cx = 330 * u
                val path = Path().apply {
                    moveTo(cx - w / 2 + skew / 2, 0f); lineTo(cx + w / 2 + skew / 2, 0f)
                    lineTo(cx + w / 2 - skew / 2, size.height); lineTo(cx - w / 2 - skew / 2, size.height); close()
                }
                drawPath(path, Brush.horizontalGradient(listOf(accent.copy(alpha = 0f), accent.copy(alpha = 0.35f), accent.copy(alpha = 0f)), startX = cx - w * 2, endX = cx + w * 2))
            }
            colors.horizon -> {
                val y = (SAFE_BOTTOM + 2) * u
                drawLine(Brush.horizontalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.7f), Color.Transparent)), Offset(0f, y), Offset(size.width, y), 2 * u)
            }
            colors.alloy -> {
                // Hız bloğunun sağında eğik altın pah: üstte ve altta kısa kırık.
                val x = (MAP_START - 10) * u; val top = (SAFE_TOP + 20) * u; val bottom = (SAFE_BOTTOM - 20) * u; val k = 18 * u
                val path = Path().apply { moveTo(x - k, top); lineTo(x, top + k); lineTo(x, bottom - k); lineTo(x - k, bottom) }
                drawPath(path, Brush.verticalGradient(listOf(accent.copy(alpha = 0f), accent.copy(alpha = 0.75f), accent.copy(alpha = 0f)), startY = top, endY = bottom),
                    style = Stroke(width = 2.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            colors.titan -> {
                // Alt kenarda ölçüm çentikleri: her 20 birimde kısa, her 100'de uzun.
                val y = (SAFE_BOTTOM + 2) * u
                for (x in SAFE_START..SAFE_END step 20) {
                    val long = x % 100 == 0
                    drawLine(if (long) accent.copy(alpha = 0.55f) else colors.tertiary.copy(alpha = 0.5f),
                        Offset(x * u, y), Offset(x * u, y - (if (long) 10 else 5) * u), 1.5f * u)
                }
            }
        }
    }
}

@Composable
private fun SpeedBlock(v: VehicleState, colors: PanoColors, accent: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v.speedKmh?.toString() ?: "—", color = colors.text, fontSize = 128.sp, fontWeight = colors.speedWeight, lineHeight = 128.sp)
            Text("km/sa", color = colors.secondary, fontSize = 26.sp, modifier = Modifier.padding(start = 10.dp, bottom = 22.dp))
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Gear.entries.forEach { g ->
                val on = v.gear == g
                Text(g.name, fontSize = 34.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) accent else colors.tertiary)
            }
        }
    }
}

/** Haritanın köşesindeki yön kartı: ok, mesafe, sokak. */
@Composable
private fun MapGuide(g: ClusterGuide, accent: Color, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xE6000000)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ManeuverArrow(g.icon, accent, Modifier.size(64.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(g.distance, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (g.road.isNotBlank()) Text(g.road, color = Color(0xFFB0B0B8), fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(260.dp))
        }
    }
}

/** AutoNavi manevra kodundan ok (ClusterNav.iconOf ile aynı kodlar). 0 = bilinmiyor, ok çizilmez. */
@Composable
private fun ManeuverArrow(code: Int, color: Color, modifier: Modifier) {
    val angle = when (code) {
        2 -> -90f; 3 -> 90f; 4 -> -45f; 5 -> 45f; 6 -> -135f; 7 -> 135f; 9 -> 0f
        else -> null
    }
    Canvas(modifier) {
        val s = size.minDimension; val stroke = Stroke(width = s * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when {
            angle != null -> rotate(angle) {
                val p = Path().apply { moveTo(s / 2, s * 0.85f); lineTo(s / 2, s * 0.18f) }
                val head = Path().apply { moveTo(s * 0.28f, s * 0.38f); lineTo(s / 2, s * 0.16f); lineTo(s * 0.72f, s * 0.38f) }
                drawPath(p, color, style = stroke); drawPath(head, color, style = stroke)
            }
            code == 8 || code == 19 -> { // U dönüşü
                val p = Path().apply {
                    moveTo(s * 0.62f, s * 0.85f); lineTo(s * 0.62f, s * 0.40f)
                    cubicTo(s * 0.62f, s * 0.12f, s * 0.30f, s * 0.12f, s * 0.30f, s * 0.40f); lineTo(s * 0.30f, s * 0.62f)
                }
                val head = Path().apply { moveTo(s * 0.14f, s * 0.48f); lineTo(s * 0.30f, s * 0.66f); lineTo(s * 0.46f, s * 0.48f) }
                drawPath(p, color, style = stroke); drawPath(head, color, style = stroke)
            }
            code == 11 || code == 12 -> { // dönel kavşak
                drawCircle(color, radius = s * 0.22f, center = Offset(s / 2, s * 0.45f), style = stroke)
                drawLine(color, Offset(s / 2, s * 0.67f), Offset(s / 2, s * 0.92f), stroke.width, StrokeCap.Round)
            }
            code == 15 -> drawCircle(color, radius = s * 0.18f, center = Offset(s / 2, s / 2)) // varış
        }
    }
}
