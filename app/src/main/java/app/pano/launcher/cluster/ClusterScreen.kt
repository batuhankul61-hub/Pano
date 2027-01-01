package app.pano.launcher.cluster

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.ClusterGuide
import app.pano.launcher.navigation.ClusterNav
import app.pano.launcher.navigation.NavHub
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.Settings
import app.pano.launcher.ui.LiveMap
import app.pano.launcher.ui.hasLocationPermission
import app.pano.launcher.ui.navSpeedLimit
import app.pano.launcher.ui.rememberMapControls
import app.pano.launcher.ui.theme.DarkPano
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.PanoColors
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import kotlinx.coroutines.delay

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
 * Sürücü göstergesi: arkada eğik sürüş haritası, önünde seçili Pano temasının görünümü ([ClusterSkin]): hız, vites,
 * navigasyonda yön, yoksa çalan müzik. Batarya ve menzil BYD'nin alt çubuğunda olduğu için burada yok.
 * [liveSpeed] ise hız yalnızca [ClusterMap.speed]'den (doğrudan araç; okunamazsa "—"), değilse (deneme/önizleme)
 * [VehicleHub]'dan gelir.
 * Renkler seçili temadan ([LocalPano]); bilinmeyen değer "—" olarak kalır, uydurulmaz.
 */
@Composable
fun ClusterScreen(grid: Boolean = false, liveSpeed: Boolean = false, sampleSpeed: Int? = null, sampleLimit: Int? = null, previewPackage: Boolean = false) {
    // Gösterge her zaman gece görünümünde: gündüz hâli olan temalarda (Ufuk, Sade) BYD'nin koyu katmanları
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
            ClusterCanvas(colors, liveSpeed, sampleSpeed, sampleLimit, previewPackage)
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

@Composable
private fun ClusterCanvas(colors: PanoColors, liveSpeed: Boolean, sampleSpeed: Int?, sampleLimit: Int?, previewPackage: Boolean) {
    val hub by VehicleHub.state.collectAsState()
    val busSpeed by ClusterMap.speed.collectAsState()
    val speed = if (liveSpeed) busSpeed else hub.speedKmh
    val notices by ClusterMap.notices.collectAsState()
    val own by PanoNav.state.collectAsState()
    val other by NavHub.state.collectAsState()
    val music by MediaHub.state.collectAsState()
    val theme = LocalStyle.current.look
    // Paket kuruluysa temayı BYD'nin gösterge yazılımı çizer; burada yalnızca altındaki harita kalır.
    val packaged by ClusterPackage.active.collectAsState()
    val mapOnly = previewPackage || (liveSpeed && packaged)
    val frame = if (mapOnly) packageFrame(theme) else clusterFrame(theme)
    val context = LocalContext.current
    val granted = remember { hasLocationPermission(context) }
    val controls = rememberMapControls()

    Box(Modifier.fillMaxSize()) {
        // Harita tüm göstergeyi kaplar: eğik, gidiş yönüne dönük sürüş görünümü. Araç, temanın harita bölgesinde durur.
        LiveMap(
            Modifier.fillMaxSize(), dark = true, showLocation = granted,
            bottomInset = (480 - frame.bottom) / 480f, endInset = (CANVAS_W - frame.right) / CANVAS_W,
            horizon = true, startInset = frame.left / CANVAS_W, puckScale = 0.35f, cityFallback = true,
        )
        val zoom = clusterZoom(speed, Settings.state.value.clusterZoom)
        // Navigasyon aşaması ya da rota değişince kamera kendi sabit yakınlığına dönüyor; istenen yakınlık yeniden uygulanır
        // (zaten oradaysa bir şey yapmaz).
        LaunchedEffect(zoom, controls.hasLocation) {
            while (true) {
                controls.setTrackingZoom(zoom)
                delay(2_000)
            }
        }
        // Stil gelene kadar harita açık renk boş zemin; göstergede parlamasın.
        if (liveSpeed) LaunchedEffect(controls.ready) { if (controls.ready) ClusterMap.mapReady() }
        if (!controls.ready) Box(Modifier.fillMaxSize().background(colors.background))
        val data = if (sampleSpeed != null) sample(sampleSpeed, sampleLimit)
        else ClusterData(speed, hub.gear, ClusterNav.guideOf(own, other), music?.title, music?.artist, navSpeedLimit())
        if (!mapOnly) ClusterSkin(theme, data, colors)
        // OpenStreetMap lisansı gereği veri kaynağı görünür kalmalı; yalnızca kullanıcı kendi aracında kapatabilir (`clusterCredit`).
        val credit = "© OpenFreeMap © OpenMapTiles © OpenStreetMap"
        // Gösterge paketinde harita iki yandaki kadranların arasında kalıyor: yazı ortada, aracın hemen altında
        // durur. Sağda kadran örtüyordu, daha aşağıda (y 340'tan sonra) paket haritayı karartıyor.
        if (LocalStyle.current.clusterCredit) Text(credit, color = Color(0xB3FFFFFF), fontSize = 10.sp, lineHeight = 12.sp, textAlign = if (mapOnly) TextAlign.Center else TextAlign.End,
            modifier = Modifier.offset((if (mapOnly) (frame.left + frame.right) / 2 - 130 else SAFE_END - 268).dp, (frame.bottom - if (mapOnly) 44 else 18).dp).width(260.dp))
        // Göstergeyi kapatmayan ikaz (tanınmayan kod): her temada aynı yerde, okunur zeminde tek satır.
        val note = if (liveSpeed) notices.firstOrNull()?.let { if (notices.size > 1) "${it.label} (+${notices.size - 1})" else it.label } else null
        if (!mapOnly) when {
            sampleSpeed != null -> Tag("Örnek veri", colors.secondary)
            note != null -> Tag(note, Color(0xFFFFC447))
            hub.isPreview -> Tag("Önizleme · araç verisi yok", colors.secondary)
        }
    }
}

/** Tasarım önizlemesinin örnek değerleri; araçta kullanılmaz. */
private fun sample(speed: Int, limit: Int?) = ClusterData(speed, Gear.D, ClusterGuide(icon = 3, distance = "350 m", distanceM = 350, road = "Örnek Cadde"), "Örnek Şarkı", "Örnek Sanatçı", limit)

/** Güvenli alanın hemen üstündeki kısa bilgi satırı (BYD'nin üst bandının altında, simgelerinin solunda). */
@Composable
private fun Tag(text: String, color: Color) {
    Text(text, color = color, fontSize = 16.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.offset(SAFE_START.dp, 73.dp).widthIn(max = 480.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xCC000000)).padding(horizontal = 6.dp))
}

/** AutoNavi manevra kodundan ok (ClusterNav.iconOf ile aynı kodlar). 0 = bilinmiyor, ok çizilmez. */
@Composable
internal fun ManeuverArrow(code: Int, color: Color, modifier: Modifier) {
    val angle = when (code) {
        4 -> -45f; 5 -> 45f; 6 -> -135f; 7 -> 135f; 9 -> 0f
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
            code == 2 || code == 3 -> scale(if (code == 2) -1f else 1f, 1f) { // sola / sağa: alttan gelip kıvrılan ok
                val p = Path().apply {
                    moveTo(s * 0.24f, s * 0.88f); lineTo(s * 0.24f, s * 0.54f)
                    quadraticTo(s * 0.24f, s * 0.34f, s * 0.44f, s * 0.34f); lineTo(s * 0.84f, s * 0.34f)
                }
                val head = Path().apply { moveTo(s * 0.64f, s * 0.12f); lineTo(s * 0.86f, s * 0.34f); lineTo(s * 0.64f, s * 0.56f) }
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
