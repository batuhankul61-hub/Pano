package app.pano.launcher.ui

import android.graphics.Bitmap
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.Launch
import app.pano.launcher.Screen
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.NavHub
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.NavSession
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.navigation.SavedPlaces
import app.pano.launcher.navigation.Shortcut
import app.pano.launcher.navigation.formatDistance
import app.pano.launcher.navigation.formatDuration
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.vehicle.ChargeState
import app.pano.launcher.vehicle.ClimateState
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.RegenLevel
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState
import app.pano.launcher.vehicle.decimal
import app.pano.launcher.weather.WeatherHub
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * HyperX (tasarım: Gemini, onaylı taslak): ekranı dikeyde kesen 22° eğik kırmızı enerji yarığı. Solunda
 * karbon zeminde dev italik hız, sağında koyu harita; üstte yamuk gösterge barı, yarığın üstüne binen
 * eğik müzik kartı, altta klavye tuşu gibi bir çubuk.
 *
 * Harita bütün alanın altındadır, sol bölme ve yarık onun üstüne çizilir; rota önizlenirken ikisi sola
 * çekilir. Dikeyde yarık yalnız üst bölmede kalır, harita onun altında tam enine uzanır.
 * Yarık durağandır: yalnızca açılışta ve araç yola çıkınca üzerinden bir kez ışık geçer.
 */

private val Tr: Locale = Locale.forLanguageTag("tr-TR")
internal fun trUpper(s: String): String = s.uppercase(Tr)

/** Kartların başladığı yer: açık kartta hız görünür kalır. */
internal val HyperColumnWidth = 540.dp
/** Üst barın kapladığı pay. */
internal val HyperTopHeight = 84.dp
internal val HyperBarHeight = 124.dp
internal val HyperPortraitBarHeight = 232.dp
/** Mesaj banner'ı yarığın sağından başlar; hız açıkta kalır. */
internal val HyperBannerStart = 660.dp

/** Dikeyde sol bölme ile yarığın bittiği yer. */
private val PortraitPanelHeight = 640.dp

internal val HyperRed = Color(0xFFF01F3A)
private val HotRed = Color(0xFFFF3D55)
private val DeepRed = Color(0xFF6E0415)
private val SteelLine = Color(0xFF3D3F4A)

internal val HyperKeyBrush = Brush.verticalGradient(listOf(Color(0xFF272932), Color(0xFF111217)))
internal val HyperRedBrush = Brush.verticalGradient(listOf(Color(0xFFFF3850), Color(0xFFB60820)))
private val HyperCardBrush = Brush.verticalGradient(listOf(Color(0xF71B1C23), Color(0xF70B0B0F)))

internal val HyperPanelShape = CutCornerShape(topStart = 30.dp, bottomEnd = 30.dp)
internal val HyperKeyShape = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)

/** İki kenarı da eğik; [slope] yükseklik başına yana kayma. */
private fun slanted(slope: Float) = GenericShape { s, _ ->
    val d = s.height * slope
    moveTo(d, 0f); lineTo(s.width, 0f); lineTo(s.width - d, s.height); lineTo(0f, s.height); close()
}
internal val HyperSlant = slanted(0.24f)

/** Açılan kartın kenarı: soldan kırmızı başlar, sağda griye söner. */
internal fun Modifier.hyperPanelEdge(): Modifier =
    border(2.dp, Brush.horizontalGradient(0f to HyperRed, 0.35f to DeepRed, 1f to SteelLine), HyperPanelShape)

// ───────────────────────── Zemin ve yarık ─────────────────────────

/** 22° eğim: her birim yükseklikte bu kadar sola. */
private const val RiftSlope = 0.404f
/** Yarığın orta çizgisinin alanın üst kenarını kestiği yer ve yarı genişliği. */
private val RiftTop = 892.dp
private val RiftTopPortrait = 806.dp
private val RiftHalf = 122.dp

/** Ana ekranın boyu; alt çubuk yarığı kaldığı yerden sürdürsün diye. */
private object HyperGeometry {
    var homeHeight by mutableIntStateOf(0)
    /** Rota önizlenirken yarık çekilir; alt çubukta da kesik bir parçası kalmasın. */
    var rift by mutableStateOf(true)
}

/** Karbon dokusu: 8×8 piksellik örgü, çok hafif. */
@Composable
internal fun rememberCarbon(): ShaderBrush = remember {
    val n = 8
    val px = IntArray(n * n) { i ->
        val x = i % n; val y = i / n
        val a = (x / 4 + y / 4) % 2 == 0
        val t = if (a) x % 4 else y % 4
        android.graphics.Color.argb(if (a) 20 - t * 4 else 9 - t * 2, 255, 255, 255)
    }
    ShaderBrush(ImageShader(Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** Yarığın parçacıkları: (yükseklik, ortadan sapma, boy, tür); tasarım birimi. Tür 0 beyaz, 1 kırmızı, 2 koyu. */
private val Shards = listOf(
    listOf(104, -22, 7, 0), listOf(150, 84, 11, 1), listOf(208, -40, 7, 0), listOf(264, 92, 10, 1), listOf(312, 34, 7, 0),
    listOf(356, -78, 9, 1), listOf(404, 60, 6, 0), listOf(610, 30, 8, 0), listOf(648, -64, 12, 1), listOf(700, 52, 9, 1),
    listOf(706, -26, 7, 0), listOf(752, -90, 9, 2), listOf(820, 70, 8, 0), listOf(862, -48, 10, 1),
)

/**
 * Yarığı ve solundaki karbon bölmeyi çizer. [skip]: alanın üst kenarı yarığın başından ne kadar aşağıda
 * (alt çubukta ana ekranın boyu). Yollar ve fırçalar yalnızca boyut değişince yeniden kurulur.
 */
private fun Modifier.riftGround(carbon: ShaderBrush, top: Dp, panel: Boolean, skip: Density.() -> Float = { 0f }): Modifier = drawWithCache {
    val x0 = top.toPx() - skip() * RiftSlope
    val yOff = skip()
    val u = 1.dp.toPx()
    val h = size.height
    val half = RiftHalf.toPx()
    fun strip(a: Float, b: Float) = Path().apply {
        moveTo(x0 + a, 0f); lineTo(x0 + b, 0f); lineTo(x0 + b - h * RiftSlope, h); lineTo(x0 + a - h * RiftSlope, h); close()
    }
    val left = Path().apply { moveTo(0f, 0f); lineTo(x0 - half, 0f); lineTo(x0 - half - h * RiftSlope, h); lineTo(0f, h); close() }
    // Eğik geçiş: fırça ekseni yarığa dik.
    val k = 1f / (1f + RiftSlope * RiftSlope)
    fun across(a: Float, b: Float, vararg stops: Pair<Float, Color>) = Brush.linearGradient(
        *stops, start = Offset(x0 + a * k, a * k * RiftSlope), end = Offset(x0 + b * k, b * k * RiftSlope),
    )
    val body = strip(-half, half)
    val bodyBrush = across(
        -half, half, 0f to Color(0xFF21040A), 0.14f to Color(0xFF4A0712), 0.3f to Color(0xFF2A060D), 0.5f to Color(0xFF7A0A1C),
        0.7f to Color(0xFF2A060D), 0.86f to Color(0xFF4A0712), 1f to Color(0xFF21040A),
    )
    val glowW = 62 * u
    val glow = strip(-glowW, glowW)
    val glowBrush = across(-glowW, glowW, 0f to Color.Transparent, 0.32f to HyperRed.copy(alpha = 0.28f), 0.5f to HyperRed.copy(alpha = 0.95f), 0.68f to HyperRed.copy(alpha = 0.28f), 1f to Color.Transparent)
    // Yarıktan iki yana taşan ışık.
    val spill = strip(-half - 70 * u, half + 70 * u)
    val spillBrush = across(-half - 70 * u, half + 70 * u, 0f to Color.Transparent, 0.27f to HyperRed.copy(alpha = 0.22f), 0.73f to HyperRed.copy(alpha = 0.22f), 1f to Color.Transparent)
    val core = strip(-3.2f * u, 3.2f * u)
    val coreBrush = Brush.verticalGradient(
        0f to Color(0xFFFF6B7C), 0.2f to Color(0xFFFFE3E6), 0.42f to Color(0xFFFF6B7C), 0.7f to Color(0xFFFFD0D5), 1f to Color(0xFFFF6B7C),
    )
    val bands = listOf(-half, half - 16 * u).map { strip(it, it + 16 * u) }
    val edges = listOf(strip(-half + 21 * u, -half + 24 * u), strip(half - 24 * u, half - 21 * u))
    val hair = listOf(-72f, -50f, 50f, 72f).map { strip(it * u, (it + 1.2f) * u) }
    val shards = Shards.mapNotNull { (sy, dx, s, kind) ->
        val y = sy * u - yOff
        if (y < -20 * u || y > h + 20 * u) return@mapNotNull null
        val x = x0 + dx * u - y * RiftSlope
        val p = Path().apply { moveTo(x - s * u * 0.7f, y - s * u * 0.5f); lineTo(x + s * u * 0.7f, y - s * u * 0.35f); lineTo(x - s * u * 0.1f, y + s * u * 0.7f); close() }
        p to when (kind) { 0 -> Color(0xFFFFE9EB); 1 -> HotRed; else -> Color(0xFF9C0F24) }
    }
    val ground = Brush.horizontalGradient(0f to Color(0xFF0E0E12), 0.6f to Color(0xFF08080B), 1f to Color(0xFF14080B), endX = x0)
    onDrawBehind {
        if (panel) { drawPath(left, ground); drawPath(left, carbon) }
        drawPath(spill, spillBrush)
        drawPath(body, bodyBrush)
        bands.forEach { drawPath(it, Color(0xFFB80C25)) }
        edges.forEach { drawPath(it, Color(0xFFD9142E)) }
        hair.forEach { drawPath(it, Color(0x4DFFFFFF)) }
        drawPath(glow, glowBrush)
        drawPath(core, coreBrush)
        shards.forEach { (p, c) -> drawPath(p, c) }
    }
}

/** Klima ekranının zemini: karbon ve ana ekrandakiyle aynı yerde duran yarık. */
internal fun Modifier.hyperClimateGround(carbon: ShaderBrush): Modifier =
    background(Color(0xFF08080B)).background(carbon).riftGround(carbon, RiftTop, panel = false)

/** Yarıktan bir kez aşağı akan ışık. Yalnızca katman kaydırılır; bitince hiç çizilmez. */
@Composable
private fun RiftSpark(trigger: Any?, top: Dp, height: Dp) {
    val t = remember { Animatable(0f) }
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) { on = true; t.snapTo(0f); t.animateTo(1f, tween(1_100, easing = FastOutSlowInEasing)); on = false }
    if (!on) return
    Canvas(
        Modifier.offset(x = top - 6.dp, y = 0.dp).size(12.dp, 190.dp).graphicsLayer {
            val y = t.value * (height.toPx() - size.height)
            translationY = y
            // Döndürme kutunun ortasından: ortası yarığın o yükseklikteki yerine gelsin.
            translationX = -(y + size.height / 2) * RiftSlope
            rotationZ = 22f
            alpha = 1f - t.value * t.value
        },
    ) { drawOval(Brush.verticalGradient(listOf(Color.Transparent, Color.White, Color.Transparent))) }
}

// ───────────────────────── Yazı ─────────────────────────

/** Kalın italik rakam: Inter Bold'un üstüne ince dış çizgi eklenerek kalınlaştırılır. */
@Composable
internal fun HyperText(
    text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, spacing: Float = -0.03f, weight: Float = 0.035f, shadow: Boolean = false,
) {
    val base = LocalTextStyle.current.copy(
        fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold, letterSpacing = (size.value * spacing).sp, fontFeatureSettings = "tnum",
    )
    val stroke = with(androidx.compose.ui.platform.LocalDensity.current) { Stroke((size.value * weight).dp.toPx(), join = StrokeJoin.Miter) }
    Box(modifier) {
        if (shadow) Text(text, color = Color(0xFF26272E), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, style = base.copy(drawStyle = stroke), modifier = Modifier.offset(7.dp, 7.dp).clearAndSetSemantics {})
        Text(text, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, style = base.copy(drawStyle = stroke), modifier = Modifier.clearAndSetSemantics {})
        Text(text, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, style = base)
    }
}

@Composable
internal fun HyperLabel(text: String, modifier: Modifier = Modifier, color: Color = LocalPano.current.secondary, size: TextUnit = 18.sp) {
    Text(trUpper(text), color = color, fontSize = size, lineHeight = size * 1.25f, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, maxLines = 1, softWrap = false, modifier = modifier)
}

// ───────────────────────── Ana ekran ─────────────────────────

@Composable
internal fun HyperHome(volume: UfukVolume, endInset: Float, bottomInset: Float, modifier: Modifier) {
    val c = LocalPano.current
    val portrait = LocalPortrait.current
    val context = LocalContext.current
    val granted = remember { hasLocationPermission(context) }
    LaunchedEffect(Unit) { PanoNav.init(context); SavedPlaces.init(context) }
    val own by PanoNav.state.collectAsState()
    val session = own?.takeIf { it.phase != NavPhase.Preview && it.route != null }
    val preview = own?.phase == NavPhase.Preview && own?.route != null
    val v by VehicleHub.state.collectAsState()
    val driving by VehicleHub.isDriving.collectAsState()
    val controls = rememberMapControls()
    val carbon = rememberCarbon()
    val riftTop = if (portrait) RiftTopPortrait else RiftTop
    // Rota önizlenirken sol bölme ve yarık çekilir: rotanın tamamı görünsün.
    val panels = !preview && endInset == 0f && bottomInset == 0f
    androidx.compose.runtime.SideEffect { HyperGeometry.rift = panels }

    BoxWithConstraints(modifier.background(c.background).onSizeChanged { HyperGeometry.homeHeight = it.height }) {
        val home = maxHeight
        // Araç, yarığın sağında kalan harita parçasının ortasında durur.
        val covered = if (panels && !portrait) 700.dp / maxWidth else 0f
        LiveMap(
            Modifier.fillMaxSize(), dark = true, showLocation = granted, bottomInset = bottomInset, endInset = endInset,
            interactive = true, horizon = true, startInset = covered,
        )
        val speedZoom = when (val s = v.speedKmh) {
            null -> 17.0
            else -> if (s < 30) 17.0 else if (s < 60) 16.6 else if (s < 90) 15.8 else 15.0
        }
        LaunchedEffect(speedZoom, session != null) { if (session != null) controls.setTrackingZoom(speedZoom) }
        val free = controls.isFree
        LaunchedEffect(free, session != null) {
            if (free && session != null) { delay(AutoRecenterMs); controls.recenter() }
        }
        // Stil gelene kadar harita bembeyaz; gece göz almasın.
        if (!controls.ready) Box(Modifier.fillMaxSize().background(c.map ?: Color.Black))
        MapShade(panels, Modifier.fillMaxSize())
        // Uzun basılan yer: iğnesi haritanın köşesine göre, bu yüzden haritayla aynı kutuda.
        PressedPlace(
            controls, session == null,
            Modifier.align(Alignment.BottomStart).padding(start = if (portrait) 24.dp else 740.dp, bottom = 28.dp).width(if (portrait) 640.dp else 620.dp),
        )

        AnimatedVisibility(
            panels, enter = fadeIn(tween(UfukMotionMs)) + slideInHorizontally(tween(UfukMotionMs * 2)) { -it / 3 },
            exit = fadeOut(tween(UfukMotionMs)) + slideOutHorizontally(tween(UfukMotionMs * 2)) { -it / 3 },
        ) {
            val height = if (portrait) PortraitPanelHeight else home
            Box(Modifier.fillMaxWidth().height(height).clip(androidx.compose.ui.graphics.RectangleShape)) {
                Box(Modifier.fillMaxSize().riftGround(carbon, riftTop, panel = true))
                RiftSpark(driving, riftTop, height)
                if (portrait) Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                        .background(Brush.horizontalGradient(0f to DeepRed, 0.55f to HyperRed, 1f to SteelLine)),
                )
                DriveColumn(v, driving, volume.takeIf { !portrait }, Modifier.padding(start = 44.dp, top = HyperTopHeight + 14.dp, bottom = 22.dp).fillMaxHeight())
                MusicCard(
                    Modifier.offset(x = if (portrait) 440.dp else 566.dp, y = if (portrait) 446.dp else 416.dp).width(if (portrait) 444.dp else 480.dp),
                )
            }
        }

        val right = if (portrait) {
            Modifier.align(Alignment.TopStart).padding(top = PortraitPanelHeight + 22.dp, start = 24.dp).width(620.dp)
        } else {
            Modifier.align(Alignment.TopEnd).padding(top = HyperTopHeight + 24.dp, end = 36.dp).width(560.dp)
        }
        AnimatedVisibility(panels, enter = fadeIn(tween(UfukMotionMs)), exit = fadeOut(tween(UfukMotionMs)), modifier = right) { RouteStack(session) }

        HyperTop(v, driving, portrait, Modifier.align(Alignment.TopCenter))
        MapButtons(controls, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 28.dp))
        // OpenStreetMap lisansı gereği atıf görünür kalmalı.
        Text(
            "© OpenFreeMap © OpenMapTiles © OpenStreetMap",
            color = c.secondary, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium,
            // Rota önizleme kartı sağı (dikeyde altı) örterken yazı haritanın görünen köşesine geçer.
            modifier = when {
                endInset > 0f -> Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 8.dp)
                bottomInset > 0f -> Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = HyperTopHeight + 12.dp)
                else -> Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 6.dp)
            },
        )
    }
}

/** Harita üst bara ve alt çubuğa doğru kararır. */
@Composable
private fun MapShade(panels: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val dark = Color(0xFF050507)
        val head = (if (panels) 300.dp else 130.dp).toPx()
        val foot = 90.dp.toPx()
        drawRect(Brush.verticalGradient(0f to dark, 0.3f to dark.copy(alpha = 0.8f), 1f to Color.Transparent, endY = head), size = Size(size.width, head))
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to dark.copy(alpha = 0.85f), startY = size.height - foot, endY = size.height),
            topLeft = Offset(0f, size.height - foot), size = Size(size.width, foot),
        )
    }
}

// ───────────────────────── Üst bar ─────────────────────────

private val TopShape = GenericShape { s, _ ->
    val d = s.height * RiftSlope
    moveTo(0f, 0f); lineTo(s.width, 0f); lineTo(s.width - d, s.height); lineTo(d, s.height); close()
}

/** Yamuk bar: menzil | dilimli batarya | saat ve dış sıcaklık. Her bölmenin eni sabit, hiçbiri ötekine taşmaz. */
@Composable
internal fun HyperTop(v: VehicleState, driving: Boolean, portrait: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    val weather by WeatherHub.state.collectAsState()
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(1_000) } }
    val outside = v.outsideTempC ?: weather?.let { Math.round(it.temperatureC).toInt() }
    val charging = v.charge?.isActive == true && !driving
    Row(
        modifier.width(if (portrait) 884.dp else 1180.dp).height(76.dp).clip(TopShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF08080A), Color(0xFF1B1C23))))
            .drawBehind {
                val d = size.height * RiftSlope
                val w = 3.dp.toPx()
                drawLine(SteelLine, Offset(0f, 0f), Offset(d, size.height), w)
                drawLine(SteelLine, Offset(size.width, 0f), Offset(size.width - d, size.height), w)
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, HyperRed.copy(alpha = 0.3f)), size.height - 16.dp.toPx(), size.height), Offset(0f, size.height - 16.dp.toPx()), Size(size.width, 16.dp.toPx()))
                drawRect(HyperRed, Offset(0f, size.height - w), Size(size.width, w))
            }
            .padding(horizontal = if (portrait) 46.dp else 62.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.width(if (portrait) 230.dp else 290.dp), verticalAlignment = Alignment.CenterVertically) {
            // Önizlemedeki menzil ve yüzde örnek değerdir; etiket bunu söyler.
            HyperLabel(if (v.isPreview) "Örnek" else "Menzil", size = 16.sp)
            HyperText(v.rangeKm?.toString() ?: "–", 34.sp, if (v.rangeKm != null) c.text else c.tertiary, Modifier.padding(start = 14.dp))
            Text("KM", color = activeColor(), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp, top = 8.dp))
        }
        BatterySegments(v.batteryPercent, charging, if (portrait) 7 else 11, Modifier.weight(1f))
        Row(
            Modifier.width(if (portrait) 230.dp else 290.dp).fillMaxHeight()
                .clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { if (AppSheet.quick) AppSheet.close() else AppSheet.openQuick() },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End,
        ) {
            HyperText(SimpleDateFormat("HH:mm", Tr).format(Date(now)), 34.sp, c.text)
            Box(Modifier.padding(start = 18.dp, end = 16.dp).width(12.dp).height(34.dp).drawBehind { drawLine(HyperRed, Offset(size.width, 0f), Offset(0f, size.height), 3.dp.toPx()) })
            Text(
                outside?.let { "$it°C" } ?: "–", color = if (outside != null) c.text else c.tertiary, fontSize = 25.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = "Dış sıcaklık ${outside?.let { "$it derece" } ?: "bilinmiyor"}" },
            )
        }
    }
}

/** Yüzde ortada, dilimler iki yanında; soldan sağa tek gösterge gibi dolar. */
@Composable
private fun BatterySegments(percent: Int?, charging: Boolean, each: Int, modifier: Modifier) {
    val c = LocalPano.current
    val low = (percent ?: 100) <= 15
    val on = when { charging -> Accent.Green; low -> HotRed; else -> null }
    val filled = percent?.let { Math.round(it.coerceIn(0, 100) * each * 2 / 100f) } ?: 0
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Segments(each, filled, on, Modifier.weight(1f).height(26.dp))
        Box(Modifier.width(108.dp), contentAlignment = Alignment.Center) {
            HyperText(percent?.let { "%$it" } ?: "%–", 30.sp, on ?: if (percent != null) c.text else c.tertiary)
        }
        Segments(each, filled - each, on, Modifier.weight(1f).height(26.dp))
    }
}

private val SegmentOn = Brush.verticalGradient(listOf(Color.White, Color(0xFFB4B6C1)))
private val SegmentOff = Color(0xFF26272E)

@Composable
private fun Segments(count: Int, filled: Int, color: Color?, modifier: Modifier) {
    Canvas(modifier) { segments(count, filled) { if (color != null) Brush.verticalGradient(listOf(color, color.copy(alpha = 0.7f))) else SegmentOn } }
}

private fun DrawScope.segments(count: Int, filled: Int, from: Float = 0f, width: Float = size.width, brush: (Int) -> Brush) {
    val gap = 5.dp.toPx()
    val d = size.height * 0.3f
    val w = (width - d - gap * (count - 1)) / count
    for (i in 0 until count) {
        val x = from + i * (w + gap)
        val p = Path().apply { moveTo(x + d, 0f); lineTo(x + d + w, 0f); lineTo(x + w, size.height); lineTo(x, size.height); close() }
        if (i < filled) drawPath(p, brush(i)) else drawPath(p, SegmentOff)
    }
}

// ───────────────────────── Sol bölme ─────────────────────────

@Composable
private fun DriveColumn(v: VehicleState, driving: Boolean, volume: UfukVolume?, modifier: Modifier) {
    val c = LocalPano.current
    // Sürüşte şarj görünümü hiç açılmaz (hatalı bir sinyal hızı gizlemesin).
    val charge = v.charge?.takeIf { it.isActive && !driving }
    val limit = navSpeedLimit()
    val over = limit != null && v.speedKmh != null && v.speedKmh > limit
    Box(modifier) {
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            StatusRow(v)
            Column {
                val flowing = charge?.flowing == true
                HyperLabel(charge?.let(::chargeTitle) ?: "Hız", color = if (flowing) Accent.Green else c.secondary, size = 22.sp)
                Box(Modifier.padding(top = 6.dp).width(170.dp).height(3.dp).background(Brush.horizontalGradient(listOf(if (flowing) Accent.Green else HyperRed, Color.Transparent))))
                val text = (if (charge != null) v.batteryPercent else v.speedKmh)?.toString()
                val size = when { text == null -> 130.sp; text.length >= 3 -> 176.sp; else -> 214.sp }
                Row(Modifier.padding(top = 10.dp).height(200.dp), verticalAlignment = Alignment.Bottom) {
                    HyperText(
                        text ?: "–", size, when { text == null -> c.tertiary; over && charge == null -> HotRed; else -> c.text },
                        Modifier.padding(start = 4.dp), spacing = -0.015f, weight = 0.045f, shadow = text != null,
                    )
                    Text(
                        if (charge != null) "%" else "KM/SA", color = if (flowing) Accent.Green else activeColor(), fontSize = if (charge != null) 60.sp else 32.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 26.dp, bottom = 26.dp),
                    )
                }
            }
            if (charge != null) ChargeStats(charge) else EnergyGauge(v.regen, v.shownConsumption?.kwh100, v.powerKw)
            GearKeys(v.gear ?: Gear.D.takeIf { driving })
            if (volume != null) VolumeKeys(volume)
        }
        if (limit != null && charge == null) SpeedLimitSign(limit, 88.dp, Modifier.offset(x = 440.dp, y = 58.dp))
    }
}

private val ChargeState.flowing: Boolean
    get() = charging == true || (charging == null && (powerKw ?: 0f) >= ChargeState.MIN_ACTIVE_KW)

private fun chargeTitle(s: ChargeState) = when {
    s.finished == true -> "Şarj tamam"
    s.flowing -> "Şarj oluyor"
    else -> "Kablo takılı"
}

/** "Önizleme", sürüş modu ve açık kapı/cam uyarıları. */
@Composable
private fun StatusRow(v: VehicleState) {
    val c = LocalPano.current
    val chips = listOfNotNull("Önizleme · araç bağlı değil".takeIf { v.isPreview }, v.driveMode?.label)
    Row(Modifier.height(40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        chips.forEach {
            Text(
                it, color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(HyperSlant).background(c.raised).padding(horizontal = 20.dp, vertical = 7.dp),
            )
        }
        v.openings?.open.orEmpty().take(2).forEach { OpeningChip(it) }
    }
}

/**
 * Rejenerasyon / güç dilimleri. Anlık güç okunuyorsa sol yarı geri kazanımı (60 kW'ta dolu), sağ yarı
 * çekişi (130 kW'ta dolu) gösterir. Okunamıyorsa uydurulmaz: sol yarı seçili rejenerasyon kademesi, sağ
 * yarı ortalama tüketim (0–30 kWh/100 km) olur. İki durumda da ortalama sağ üstte yazar.
 * Bilinmeyen değerin dilimleri sönük, yazısı "–".
 */
@Composable
private fun EnergyGauge(regen: RegenLevel?, kwh100: Float?, powerKw: Int?) {
    val c = LocalPano.current
    Column(Modifier.width(400.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row {
                HyperLabel("Rejen", size = 17.sp)
                Text(regen?.label ?: "–", color = if (regen != null) c.text else c.tertiary, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
            Text(
                powerText(powerKw) ?: "– kW", fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                color = when { powerKw == null -> c.tertiary; powerKw < 0 -> Accent.Green; else -> c.text },
            )
            Row {
                Text(kwh100?.let(::decimal) ?: "–", color = if (kwh100 != null) c.text else c.tertiary, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp))
                Text("kWh/100 km", color = activeColor(), fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
            }
        }
        val steps = if (powerKw != null) Math.round((-powerKw).coerceIn(0, 60) / 60f * 8)
            else regen?.let { (RegenLevel.entries.indexOf(it) + 1) * 2 } ?: 0
        val used = if (powerKw != null) Math.round(powerKw.coerceIn(0, 130) / 130f * 10)
            else kwh100?.let { Math.round(it.coerceIn(0f, 30f) / 30f * 10) } ?: 0
        Canvas(Modifier.padding(top = 10.dp).fillMaxWidth().height(30.dp)) {
            val half = size.width * 8 / 18f
            segments(8, steps, 0f, half) { SegmentOn }
            segments(10, used, half - 1.dp.toPx(), size.width - half + 1.dp.toPx()) { HyperRedBrush }
        }
    }
}

/** Şarjda dilimlerin yerini bilinen ölçümler alır. */
@Composable
private fun ChargeStats(charge: ChargeState) {
    val c = LocalPano.current
    val stats = listOfNotNull(
        charge.powerKw?.takeIf { charge.flowing }?.let { "Güç" to "${decimal(it)} kW" },
        charge.remainingMin?.takeIf { charge.flowing && it > 0 }?.let { "Kalan" to durationText(it) },
        charge.targetPercent?.let { "Hedef" to "%$it" },
        charge.kind?.let { "Tür" to it.name },
    )
    Row(Modifier.height(61.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        stats.forEach { (label, value) ->
            Column {
                HyperLabel(label, size = 16.sp)
                Text(value, color = c.text, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** P R N D: etkin vites kırmızı tuş. Bilinmiyorsa hiçbiri yanmaz. Yalnızca gösterge, dokunulmaz. */
@Composable
private fun GearKeys(gear: Gear?) {
    val c = LocalPano.current
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "Vites ${gear?.name ?: "bilinmiyor"}" },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Gear.entries.forEach { g ->
            val on = g == gear
            Box(
                Modifier.width(98.dp).height(60.dp).clip(HyperSlant).background(if (on) HyperRedBrush else HyperKeyBrush)
                    .border(2.dp, if (on) HotRed else SteelLine, HyperSlant),
                contentAlignment = Alignment.Center,
            ) { HyperText(g.name, 28.sp, if (on) Color.White else c.tertiary, Modifier.clearAndSetSemantics {}) }
        }
    }
}

@Composable
private fun VolumeKeys(volume: UfukVolume, modifier: Modifier = Modifier, width: Dp = 392.dp) {
    val c = LocalPano.current
    val quiet = volume.muted || volume.level == 0
    Row(modifier.width(width), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        SlantKey(PanoIcons.Minus, "Sesi kıs", Modifier.weight(1f)) { volume.adjust(AudioManager.ADJUST_LOWER) }
        SlantKey(if (quiet) PanoIcons.SpeakerOff else PanoIcons.Speaker, if (volume.muted) "Sesi aç" else "Sessize al", Modifier.weight(1f), if (volume.muted) HotRed else c.text) {
            volume.adjust(AudioManager.ADJUST_TOGGLE_MUTE)
        }
        SlantKey(PanoIcons.Plus, "Sesi aç", Modifier.weight(1f), activeColor()) { volume.adjust(AudioManager.ADJUST_RAISE) }
    }
}

/** Eğik tuş; boyu 68, en az 64 birim geniş. */
@Composable
internal fun SlantKey(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = LocalPano.current.text, onClick: () -> Unit) {
    Box(
        modifier.widthIn(min = 64.dp).height(68.dp).clip(HyperSlant).background(HyperKeyBrush).border(2.dp, SteelLine, HyperSlant)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(30.dp)) }
}

// ───────────────────────── Müzik kartı ─────────────────────────

/** Yarığın üstüne binen eğik kart: solunda kırmızı kama, sağ üstte çalarken ses çubukları. */
@Composable
private fun MusicCard(modifier: Modifier) {
    val c = LocalPano.current
    val context = LocalContext.current
    val p by MediaHub.state.collectAsState()
    val now = p
    val progress by produceState(0f, now) {
        while (now != null) {
            val moved = if (now.isPlaying) ((android.os.SystemClock.elapsedRealtime() - now.positionUpdatedAt) * now.speed).toLong() else 0L
            value = if (now.durationMs > 0) ((now.positionMs + moved).toFloat() / now.durationMs).coerceIn(0f, 1f) else 0f
            if (!now.isPlaying) break
            delay(1_000)
        }
    }
    val red = activeColor()
    val line = LocalPano.current.raised
    Row(
        modifier.trackSwipe().height(if (now != null) 172.dp else 104.dp).clip(HyperSlant).background(HyperCardBrush)
            .drawBehind {
                val d = size.height * 0.24f
                val w = 26.dp.toPx()
                drawPath(Path().apply { moveTo(d, 0f); lineTo(d + w, 0f); lineTo(w, size.height); lineTo(0f, size.height); close() }, HyperRedBrush)
                // Süresi bilinmeyen yayında (radyo) ilerleme çizilmez.
                if (now != null && now.durationMs > 0) {
                    val y = size.height - 5.dp.toPx()
                    drawRect(line, Offset(w, y), Size(size.width - d - w, 5.dp.toPx()))
                    drawRect(red, Offset(w, y), Size((size.width - d - w) * progress, 5.dp.toPx()))
                }
            }
            .border(2.dp, HyperRed, HyperSlant)
            .clickable(role = Role.Button, onClickLabel = "Şimdi çalıyor") {
                when {
                    AppSheet.music -> AppSheet.close()
                    now != null || Launch.hasRadio(context) -> AppSheet.openMusic()
                    else -> Launch.music(context, null)
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(start = 72.dp, end = 34.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        now?.displayTitle ?: "Çalan bir şey yok", color = if (now != null) c.text else c.secondary, fontSize = 25.sp, lineHeight = 31.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val sub = if (now == null) "Müziği açmak için dokun" else now.displaySubtitle
                    if (sub.isNotBlank()) Text(sub, color = c.secondary, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val art = now?.art
                if (art != null) {
                    Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.padding(start = 12.dp).width(68.dp).height(54.dp).clip(HyperSlant))
                } else if (now?.isPlaying == true) Bars(Modifier.padding(start = 12.dp).width(76.dp).height(44.dp))
            }
            if (now != null) {
                Row(Modifier.offset(x = (-26).dp).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val unit = if (now.radio != null) " istasyon" else ""
                    RoundIconButton(PanoIcons.Previous, "Önceki$unit", { MediaHub.previous() }, Color.Transparent, c.text, size = 72.dp, iconSize = 32.dp)
                    RoundIconButton(if (now.isPlaying) PanoIcons.Pause else PanoIcons.Play, if (now.isPlaying) "Duraklat" else "Çal", { MediaHub.playPause() }, Color.Transparent, red, size = 72.dp, iconSize = 42.dp)
                    RoundIconButton(PanoIcons.Next, "Sonraki$unit", { MediaHub.next() }, Color.Transparent, c.text, size = 72.dp, iconSize = 32.dp)
                }
            }
        }
    }
}

/** "Çalıyor" işareti. Hareketsiz (kart sürekli yeniden çizilmesin); gerçek ses düzeyini göstermez. */
@Composable
private fun Bars(modifier: Modifier) {
    Canvas(modifier) {
        val hs = listOf(0.35f, 0.75f, 0.5f, 1f, 0.6f, 0.85f, 0.4f)
        val w = size.width / (hs.size * 1.6f)
        val d = size.height * 0.24f
        hs.forEachIndexed { i, f ->
            val x = i * w * 1.5f
            val t = size.height * (1 - f)
            drawPath(Path().apply { moveTo(x + d * f, t); lineTo(x + d * f + w, t); lineTo(x + w, size.height); lineTo(x, size.height); close() }, HyperRedBrush)
        }
    }
}

// ───────────────────────── Manevra ve arama ─────────────────────────

@Composable
private fun RouteStack(session: NavSession?) {
    val context = LocalContext.current
    val external by NavHub.state.collectAsState()
    val step = external
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            session != null -> {
                val route = session.route!!
                val p = session.progress
                val m = route.maneuvers[(p?.nextIndex ?: 0).coerceIn(0, route.maneuvers.lastIndex)]
                val arrived = session.phase == NavPhase.Arrived
                RouteCard(
                    if (arrived) "Vardınız" else p?.let { formatDistance(it.distanceToNextM) },
                    when { session.rerouting -> "Rota yeniden hesaplanıyor…"; arrived -> session.destination.name; else -> m.instruction },
                    if (arrived) PanoIcons.Flag else maneuverIcon(m.type), null,
                ) { AppSheet.openNav() }
                TripRow(session, arrived)
                if (!arrived && !p?.lanes.isNullOrEmpty()) LaneStrip(p.lanes.take(6), Modifier.padding(start = 24.dp))
            }
            step != null -> RouteCard(step.distance, step.street ?: step.maneuver, null, step.icon, step.eta) { Launch.maps(context) }
            else -> {
                RouteCard(null, "Nereye gidiyoruz?", PanoIcons.Search, null) { if (AppSheet.nav) AppSheet.close() else AppSheet.openNav() }
                Shortcuts()
            }
        }
    }
}

/** Solunda kırmızı ok bloğu olan eğik kart. */
@Composable
private fun RouteCard(headline: String?, title: String, vector: ImageVector?, bitmap: Bitmap?, extra: String? = null, onClick: () -> Unit) {
    val c = LocalPano.current
    val big = headline != null
    Row(
        Modifier.fillMaxWidth().height(if (big) 124.dp else 92.dp).clip(HyperSlant).background(HyperCardBrush)
            .drawBehind {
                val d = size.height * 0.24f
                val w = 118.dp.toPx()
                drawPath(Path().apply { moveTo(d, 0f); lineTo(w + d, 0f); lineTo(w, size.height); lineTo(0f, size.height); close() }, HyperRedBrush)
            }
            .border(2.dp, Brush.horizontalGradient(listOf(HyperRed, SteelLine)), HyperSlant)
            .clickable(role = Role.Button, onClickLabel = "Navigasyon", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(132.dp), contentAlignment = Alignment.Center) {
            if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(70.dp))
            else Icon(vector ?: PanoIcons.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (big) 72.dp else 44.dp))
        }
        Column(Modifier.weight(1f).padding(start = 22.dp, end = 34.dp)) {
            if (headline != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    HyperText(headline, 36.sp, c.text)
                    if (extra != null) Text(extra, color = c.secondary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 16.dp))
                }
            }
            Text(
                title, color = c.text, fontSize = if (big) 21.sp else 26.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
                maxLines = if (big) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = if (big) 4.dp else 0.dp),
            )
        }
    }
}

/** Kalan yol, varış saati ve bitir. */
@Composable
private fun TripRow(session: NavSession, arrived: Boolean) {
    val c = LocalPano.current
    val route = session.route ?: return
    val s = session.progress?.remainingS ?: route.timeS
    val clock = SimpleDateFormat("HH:mm", Tr).format(Date(System.currentTimeMillis() + (s * 1000).toLong()))
    Row(Modifier.fillMaxWidth().height(68.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clip(HyperSlant).background(HyperCardBrush).border(2.dp, SteelLine, HyperSlant).padding(start = 32.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (arrived) "Hedefe ulaşıldı" else "$clock · ${formatDuration(s)} · ${formatDistance(session.progress?.remainingM ?: route.lengthM)}",
                color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.width(140.dp).fillMaxHeight().clip(HyperSlant).background(HyperKeyBrush).border(2.dp, HyperRed, HyperSlant).clickable(role = Role.Button) { PanoNav.stop() },
            contentAlignment = Alignment.Center,
        ) { Text("Bitir", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Shortcuts() {
    val context = LocalContext.current
    val saved by SavedPlaces.places.collectAsState()
    Row(Modifier.fillMaxWidth()) {
        Shortcut.entries.forEach { s ->
            val place = saved[s]
            ShortcutKey(if (s == Shortcut.Home) PanoIcons.Home else PanoIcons.Work, if (place == null) "${s.label} ekle" else s.label) {
                if (place != null) PanoNav.preview(context, place)
                AppSheet.openNav()
            }
        }
        ShortcutKey(PanoIcons.Bolt, "Şarj") { AppSheet.openChargers() }
    }
}

@Composable
private fun RowScope.ShortcutKey(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = LocalPano.current
    Row(
        Modifier.weight(1f).height(68.dp).clip(HyperSlant).background(HyperKeyBrush).border(2.dp, SteelLine, HyperSlant).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = activeColor(), modifier = Modifier.size(28.dp))
        Text(label, color = c.text, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
    }
}

// ───────────────────────── Alt çubuk ─────────────────────────

/** Klavye tuşları ve iki yanında sıcaklık kutuları; yarık arkasından geçip ekranın altına iner. */
@Composable
internal fun HyperBar(
    climate: ClimateState, screen: Screen, panel: UfukPanel?, volume: UfukVolume, locked: Boolean, onNavigate: (Screen) -> Unit, modifier: Modifier,
) {
    val c = LocalPano.current
    val context = LocalContext.current
    val portrait = LocalPortrait.current
    val carbon = rememberCarbon()
    val playing by MediaHub.state.collectAsState()
    val byd = remember { Launch.hasCarSettings(context) }
    fun toggle(target: Screen) = onNavigate(if (screen == target) Screen.Home else target)
    val openClimate = { toggle(Screen.Climate) }

    val driver: @Composable () -> Unit = {
        TempBox(if (climate.dualZone) "Sürücü" else "Kabin", climate.driver, climate, mirrored = false, { climate.changeDriver(-0.5f) }, { climate.changeDriver(0.5f) }, openClimate)
    }
    val passenger: @Composable () -> Unit = {
        if (climate.dualZone) TempBox("Yolcu", climate.passenger, climate, mirrored = true, { climate.changePassenger(-0.5f) }, { climate.changePassenger(0.5f) }, openClimate)
    }
    val keys: @Composable RowScope.() -> Unit = {
        val k = Modifier.weight(1f, fill = false).width(122.dp)
        BarKey(PanoIcons.Music, "Müzik", panel == UfukPanel.Music, k, spoken = if (playing?.isPlaying == true) "Müzik, çalıyor" else "Müzik") {
            when {
                AppSheet.music -> AppSheet.close()
                playing != null || Launch.hasRadio(context) -> AppSheet.openMusic()
                else -> Launch.music(context, null)
            }
        }
        BarKey(PanoIcons.Navigation, "Nav", panel == UfukPanel.Nav, k, spoken = "Navigasyon") { if (AppSheet.nav) AppSheet.close() else AppSheet.openNav() }
        BarKey(PanoIcons.Phone, "Tel", panel == UfukPanel.Phone, k, spoken = "Telefon") { if (AppSheet.phone) AppSheet.close() else AppSheet.openPhone() }
        BarKey(PanoIcons.Fan, "Klima", panel == UfukPanel.Climate, k) { openClimate() }
        BarKey(PanoIcons.Apps, "Uyg", panel == UfukPanel.Apps, k, dimmed = locked, spoken = "Uygulamalar") { toggle(Screen.Apps) }
        BarKey(PanoIcons.Sliders, "Ayar", panel == UfukPanel.Settings, k, dimmed = locked, spoken = "Ayarlar") { toggle(Screen.Settings) }
        // BYD'nin alt çubuğundaki araç ayarları ve ekranı döndürme; yalnızca BYD'de.
        if (byd) {
            BarKey(PanoIcons.Car, "Araç", false, k, spoken = "Araç ayarları") { Launch.carSettings(context) }
            BarKey(PanoIcons.Rotate, "Döndür", false, k, spoken = "Ekranı döndür") { app.pano.launcher.system.SystemActions.rotate(context) }
        }
    }

    if (portrait) {
        Column(modifier.background(c.background).background(carbon).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                driver(); VolumeKeys(volume, width = 232.dp); passenger()
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) { keys() }
        }
        return
    }
    Box(modifier.background(c.background).background(carbon)) {
        AnimatedVisibility(HyperGeometry.rift, enter = fadeIn(tween(UfukMotionMs)), exit = fadeOut(tween(UfukMotionMs)), modifier = Modifier.matchParentSize()) {
            Box(Modifier.fillMaxSize().riftGround(carbon, RiftTop, panel = false) { HyperGeometry.homeHeight.toFloat() })
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            driver()
            Row(Modifier.weight(1f).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) { keys() }
            passenger()
        }
    }
}

@Composable
private fun BarKey(icon: ImageVector, label: String, active: Boolean, modifier: Modifier, dimmed: Boolean = false, spoken: String = label, onClick: () -> Unit) {
    val c = LocalPano.current
    val fg = if (active) Color.White else if (dimmed) c.tertiary else c.text
    Column(
        modifier.height(100.dp).clip(HyperKeyShape).background(if (active) HyperRedBrush else HyperKeyBrush)
            .drawBehind {
                // Tuşun altından sızan ışık.
                val h = 5.dp.toPx()
                drawRect(if (active) Color.White else if (dimmed) DeepRed else HyperRed, Offset(0f, size.height - h), Size(size.width, h))
            }
            .border(2.dp, if (active) HotRed else SteelLine, HyperKeyShape)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(42.dp))
        HyperLabel(label, Modifier.padding(top = 4.dp).clearAndSetSemantics {}, color = fg, size = 17.sp)
    }
}

/** Sıcaklık kutusu: dışta etiket ve değer (dokununca klima), içte − / +. */
@Composable
private fun TempBox(who: String, value: Float, climate: ClimateState, mirrored: Boolean, onDown: () -> Unit, onUp: () -> Unit, onOpen: () -> Unit) {
    val c = LocalPano.current
    val reading: @Composable () -> Unit = {
        Column(
            Modifier.width(134.dp).fillMaxHeight().clickable(role = Role.Button, onClickLabel = "Klima", onClick = onOpen).padding(horizontal = 4.dp).semantics(mergeDescendants = true) { contentDescription = "$who sıcaklığı" },
            verticalArrangement = Arrangement.Center, horizontalAlignment = if (mirrored) Alignment.End else Alignment.Start,
        ) {
            HyperLabel(who, size = 16.sp)
            if (climate.isOff) Text("Kapalı", color = c.secondary, fontSize = 26.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold)
            else HyperText(barTempText(value, climate.step), 42.sp, c.text, Modifier.padding(top = 4.dp))
        }
    }
    val keys: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            SlantKey(PanoIcons.Minus, "$who sıcaklığını düşür", Modifier.width(74.dp), onClick = onDown)
            SlantKey(PanoIcons.Plus, "$who sıcaklığını artır", Modifier.width(74.dp), activeColor(), onUp)
        }
    }
    Row(
        Modifier.height(100.dp).clip(HyperKeyShape).background(HyperCardBrush).border(2.dp, SteelLine, HyperKeyShape).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { if (mirrored) { keys(); reading() } else { reading(); keys() } }
}
