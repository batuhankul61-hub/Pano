package app.pano.launcher.ui

import android.media.AudioManager
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import app.pano.launcher.navigation.distanceM
import app.pano.launcher.navigation.formatDistance
import app.pano.launcher.navigation.formatDuration
import app.pano.launcher.system.QuickControls
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.vehicle.ChargeState
import app.pano.launcher.vehicle.ClimateState
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState
import app.pano.launcher.vehicle.decimal
import app.pano.launcher.weather.WeatherHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Panoramik (tasarım: Gemini, onaylı taslak): ön camın altına yansıyan gösterge şeridi gibi, ekranın
 * üstünü baştan başa kesen siyah şerit. Bütün sürüş bilgisi şeritte, her bölmenin altında mavi bir
 * ışık çizgisiyle durur. Solda dar ray (ses ve batarya), yanında sağ kenarı eğik kesilmiş iki panel,
 * arkada 3B bloklu gece haritası, altta iki sıcaklık ve ortada ikon sırası.
 *
 * Dikeyde aynı düzen: şerit iki kat olur, ray kalkar (ses ve batarya zaten alt çubukta ve şeritte).
 */

/** Soldaki rayın genişliği. */
internal val PanoramaRailWidth = 88.dp

/** Üst şeridin boyu; dikeyde iki kat. */
internal fun panoramaStripHeight(portrait: Boolean): Dp = if (portrait) 270.dp else 162.dp

private val PanelWidth = 500.dp
private val PanelInset = 22.dp

/** Mesaj banner'ı eğik panellerin sağından başlar. */
internal val PanoramaBannerStart = PanoramaRailWidth + PanelInset + PanelWidth + 16.dp

/** Eğik kenarların eğimi: her 100 birim yükseklikte 24 birim yana kayar. */
private const val Slope = 0.24f

/** Sağ kenarı içeri doğru eğik kesilmiş panel. */
internal val CutShape = GenericShape { s, _ ->
    moveTo(0f, 0f); lineTo(s.width, 0f); lineTo(s.width - s.height * Slope, s.height); lineTo(0f, s.height); close()
}

/** İki kenarı da eğik tuş. */
internal val SlantShape = GenericShape { s, _ ->
    val d = s.height * Slope
    moveTo(d, 0f); lineTo(s.width, 0f); lineTo(s.width - d, s.height); lineTo(0f, s.height); close()
}

internal val PanoramaLight = Color(0xFF3FA9FF)
internal val PanoramaWarm = Color(0xFFFF7A52)

/** Soğuktan sıcağa: sıcaklık çizgileri ve hava akışı aynı ölçeği kullanır. */
internal val TempStops = listOf(Color(0xFF2F8DFF), Color(0xFF8A6CFF), Color(0xFFFF4F45))

private val Panel = Brush.linearGradient(listOf(Color(0xEB0D1D35), Color(0xE0060D1A)))
internal val TileBrush = Brush.verticalGradient(listOf(Color(0xFF14253F), Color(0xFF0A1424)))
internal val TileOnBrush = Brush.verticalGradient(listOf(Color(0xFF1A4A78), Color(0xFF0E2A4A)))

/** Bölmenin altındaki ışık: uçlara sönen ince çizgi ve altına yayılan hafif parıltı. */
internal fun Modifier.lightLine(color: Color = PanoramaLight, up: Dp = 0.dp): Modifier = drawBehind {
    drawLight(color, 0f, size.width, size.height - up.toPx())
}

private fun DrawScope.drawLight(color: Color, x0: Float, x1: Float, y: Float) {
    val w = x1 - x0
    val c = Offset(x0 + w / 2, y)
    withTransform({ scale(1f, 0.11f, c) }) {
        drawCircle(Brush.radialGradient(0f to color.copy(alpha = 0.6f), 0.5f to color.copy(alpha = 0.18f), 1f to Color.Transparent, center = c, radius = w / 2), w / 2, c)
    }
    drawRect(
        Brush.horizontalGradient(
            0f to Color.Transparent, 0.2f to color.copy(alpha = 0.8f), 0.5f to Color(0xFFD6F1FF), 0.8f to color.copy(alpha = 0.8f), 1f to Color.Transparent,
            startX = x0, endX = x1,
        ),
        topLeft = Offset(x0, y - 1.5f.dp.toPx()), size = Size(w, 3.dp.toPx()),
    )
}

/** Işıklı rakam: eşit genişlikte haneler ve çevresinde mavi hale. */
@Composable
internal fun GlowText(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, glow: Color = PanoramaLight) {
    val blur = with(LocalDensity.current) { 18.dp.toPx() }
    Text(
        text, color = color, fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold, letterSpacing = (-size.value * 0.03f).sp,
        maxLines = 1, softWrap = false, modifier = modifier,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum", shadow = Shadow(glow.copy(alpha = 0.55f), Offset.Zero, blur)),
    )
}

@Composable
private fun PanelTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = LocalPano.current.secondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, maxLines = 1, modifier = modifier)
}

// ───────────────────────── Ana ekran ─────────────────────────

@Composable
internal fun PanoramaHome(volume: UfukVolume, endInset: Float, bottomInset: Float, modifier: Modifier) {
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
    // Rota önizlenirken paneller çekilir: rotanın tamamı görünsün.
    val panels = !preview && endInset == 0f && bottomInset == 0f

    Column(modifier.background(c.background)) {
        PanoramaStrip(v, driving, session, controls.heading, portrait)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            if (!portrait) PanoramaRail(v, volume)
            Box(Modifier.weight(1f).fillMaxHeight().background(c.map ?: Color.Black)) {
                LiveMap(
                    Modifier.fillMaxSize(), dark = true, showLocation = granted, bottomInset = bottomInset, endInset = endInset,
                    interactive = true, horizon = true, startInset = if (panels && !portrait) 0.2f else 0f,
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

                val pressed = controls.pressed != null
                androidx.compose.animation.AnimatedVisibility(
                    panels, enter = fadeIn(tween(UfukMotionMs)), exit = fadeOut(tween(UfukMotionMs)),
                    modifier = Modifier.align(Alignment.TopStart).padding(start = PanelInset, top = 12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatusChips(v)
                        if (session != null) RoutePanel(session) else SuggestionPanel(controls)
                        // Uzun basılan yerin kartı müzik panelinin yerini alır.
                        if (!pressed) MusicPanel()
                    }
                }
                PanoramaClock(
                    Modifier.align(Alignment.TopEnd).padding(end = 20.dp, top = 6.dp),
                )
                PressedPlace(
                    controls, session == null,
                    Modifier.align(Alignment.BottomStart).padding(start = PanelInset, bottom = 24.dp).width(600.dp),
                )
                MapButtons(controls, Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 26.dp))
                // OpenStreetMap lisansı gereği atıf görünür kalmalı.
                Text(
                    "© OpenFreeMap © OpenMapTiles © OpenStreetMap",
                    color = c.secondary, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium,
                    // Rota önizleme kartı sağı (dikeyde altı) örterken yazı haritanın görünen köşesine geçer.
                    modifier = when {
                        endInset > 0f -> Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 8.dp)
                        bottomInset > 0f -> Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 12.dp)
                        else -> Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 1.dp)
                    },
                )
            }
        }
    }
}

/** Harita şeride ve panellere doğru kararır; panel yazıları harita üstünde okunaklı kalır. */
@Composable
private fun MapShade(panels: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val dark = Color(0xFF02050B)
        drawRect(Brush.verticalGradient(0f to dark.copy(alpha = 0.95f), 0.45f to dark.copy(alpha = 0.45f), 1f to Color.Transparent, endY = 190.dp.toPx()), size = Size(size.width, 190.dp.toPx()))
        val foot = 90.dp.toPx()
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to dark.copy(alpha = 0.85f), startY = size.height - foot, endY = size.height),
            topLeft = Offset(0f, size.height - foot), size = Size(size.width, foot),
        )
        if (panels) {
            val w = 620.dp.toPx()
            drawRect(Brush.horizontalGradient(0f to dark.copy(alpha = 0.7f), 1f to Color.Transparent, endX = w), size = Size(w, size.height))
        }
    }
}

// ───────────────────────── Üst şerit ─────────────────────────

@Composable
private fun PanoramaStrip(v: VehicleState, driving: Boolean, session: NavSession?, heading: Float?, portrait: Boolean) {
    val external by NavHub.state.collectAsState()
    val weather by WeatherHub.state.collectAsState()
    // Sürüşte şarj görünümü hiç açılmaz (hatalı bir sinyal hızı gizlemesin).
    val charge = v.charge?.takeIf { it.isActive && !driving }
    val outside = v.outsideTempC ?: weather?.let { Math.round(it.temperatureC).toInt() }
    val eta = when {
        session?.phase == NavPhase.Arrived -> "Vardınız"
        session != null -> formatDuration(session.progress?.remainingS ?: session.route!!.timeS)
        else -> external?.eta
    }
    val edge = LocalPano.current.hairline
    val frame = Modifier.fillMaxWidth().height(panoramaStripHeight(portrait))
        .background(Brush.verticalGradient(listOf(Color(0xFF05080E), Color.Black)))
        .drawBehind { drawRect(edge, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }

    if (portrait) {
        Column(frame.padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().weight(1.25f).padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                LimitCell(navSpeedLimit(), Modifier.width(170.dp))
                SpeedCell(v, driving, charge, Modifier.weight(1f))
                BatteryCell(v, charge, Modifier.width(210.dp))
                InfoCell("Dış", outside?.let { "$it°" }, Modifier.width(120.dp).padding(start = 20.dp))
            }
            Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                InfoCell("Varış", eta, Modifier.width(170.dp))
                ManeuverCell(session, charge, Modifier.weight(1f).padding(horizontal = 18.dp))
                InfoCell("Yön", heading?.let(::compass), Modifier.width(120.dp))
            }
        }
        return
    }
    Row(frame.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        LimitCell(navSpeedLimit(), Modifier.width(176.dp))
        SpeedCell(v, driving, charge, Modifier.width(300.dp))
        BatteryCell(v, charge, Modifier.width(214.dp))
        InfoCell("Varış", eta, Modifier.width(196.dp).padding(start = 36.dp))
        ManeuverCell(session, charge, Modifier.weight(1f).padding(horizontal = 24.dp))
        InfoCell("Yön", heading?.let(::compass), Modifier.width(116.dp))
        InfoCell("Dış", outside?.let { "$it°" }, Modifier.width(130.dp).padding(start = 14.dp))
    }
}

/** Derece → yön kısaltması (8 yön). */
internal fun compass(deg: Float): String =
    listOf("K", "KD", "D", "GD", "G", "GB", "B", "KB")[Math.floorMod(Math.round(deg / 45f), 8)]

/** Hız sınırı: levha eğik bölmenin içinde. Bilinmiyorsa soluk, boş halka. */
@Composable
private fun LimitCell(limit: Int?, modifier: Modifier) {
    val c = LocalPano.current
    Box(modifier.height(128.dp).lightLine(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth().padding(bottom = 14.dp).fillMaxHeight().clip(SlantShape).background(TileBrush).border(1.dp, c.hairline, SlantShape)
                .semantics { contentDescription = if (limit != null) "Hız sınırı $limit" else "Hız sınırı bilinmiyor" },
            contentAlignment = Alignment.Center,
        ) {
            val ring = if (limit != null) Color(0xFFF0443C) else c.tertiary.copy(alpha = 0.6f)
            Box(
                Modifier.size(84.dp).drawBehind { drawCircle(ring, size.minDimension / 2 - 4.dp.toPx(), style = Stroke(8.dp.toPx())) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    limit?.toString() ?: "–", color = if (limit != null) c.text else c.tertiary,
                    fontSize = if ((limit ?: 0) >= 100) 28.sp else 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp,
                )
            }
        }
    }
}

/** Vites ve hız; park hâlinde şarj olurken hızın yerini batarya yüzdesi alır. */
@Composable
private fun SpeedCell(v: VehicleState, driving: Boolean, charge: ChargeState?, modifier: Modifier) {
    val c = LocalPano.current
    // Bilinmeyen vites yazılmaz; ilerleyen araçta D sayılır (Ufuk'taki kural).
    val gear = v.gear ?: Gear.D.takeIf { driving }
    val limit = navSpeedLimit()
    val over = limit != null && v.speedKmh != null && v.speedKmh > limit
    Row(modifier.fillMaxHeight().lightLine(up = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (gear != null) GlowText(gear.name, 44.sp, activeColor(), Modifier.padding(end = 26.dp, bottom = 14.dp))
        Column(Modifier.padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (charge != null) {
                GlowText(v.batteryPercent?.let { "%$it" } ?: "–", 82.sp, c.text, glow = Accent.Green)
                Text(chargeTitle(charge), color = if (charge.flowing) Accent.Green else c.secondary, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
            } else {
                val known = v.speedKmh != null
                GlowText(v.speedKmh?.toString() ?: "–", 98.sp, when { !known -> c.tertiary; over -> Accent.Red; else -> c.text }, glow = if (over) Accent.Red else PanoramaLight)
                Text("km/sa", color = c.secondary, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private val ChargeState.flowing: Boolean
    get() = charging == true || (charging == null && (powerKw ?: 0f) >= ChargeState.MIN_ACTIVE_KW)

private fun chargeTitle(s: ChargeState) = when {
    s.finished == true -> "Şarj tamam"
    s.flowing -> "Şarj oluyor"
    else -> "Kablo takılı"
}

/** Batarya ve menzil. Şarjda yüzde büyük yazdığı için burada güç durur (bilgi tek yerde). */
@Composable
private fun BatteryCell(v: VehicleState, charge: ChargeState?, modifier: Modifier) {
    val c = LocalPano.current
    val low = (v.batteryPercent ?: 100) <= 15
    Box(modifier.height(128.dp).lightLine(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = 14.dp).fillMaxHeight().clip(SlantShape).background(TileBrush).border(1.dp, c.hairline, SlantShape),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            if (charge != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(PanoIcons.Bolt, contentDescription = null, tint = if (charge.flowing) Accent.Green else c.secondary, modifier = Modifier.size(30.dp))
                    charge.powerKw?.takeIf { charge.flowing }?.let {
                        Text("${decimal(it)} kW", color = c.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            } else {
                Text(v.batteryPercent?.let { "%$it" } ?: "%–", color = if (low) Accent.Red else activeColor(), fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
            }
            Text(v.rangeKm?.let { "$it km" } ?: "– km", color = c.text, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Küçük başlık + değer; değer yoksa soluk çizgi. */
@Composable
private fun InfoCell(label: String, value: String?, modifier: Modifier) {
    val c = LocalPano.current
    Column(modifier.height(104.dp).lightLine(), verticalArrangement = Arrangement.Center) {
        PanelTitle(label.uppercase(Locale.forLanguageTag("tr-TR")))
        Text(
            value ?: "–", color = if (value != null) c.text else c.tertiary, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}

/** Şeridin ortası: sıradaki manevra; yoksa şarj ölçümleri ya da arama. */
@Composable
private fun ManeuverCell(session: NavSession?, charge: ChargeState?, modifier: Modifier) {
    val c = LocalPano.current
    val context = LocalContext.current
    val external by NavHub.state.collectAsState()
    val step = external
    val cell = modifier.height(120.dp).lightLine()
    when {
        session != null -> {
            val route = session.route!!
            val p = session.progress
            val m = route.maneuvers[(p?.nextIndex ?: 0).coerceIn(0, route.maneuvers.lastIndex)]
            val arrived = session.phase == NavPhase.Arrived
            Maneuver(
                if (arrived) null else p?.let { formatDistance(it.distanceToNextM) },
                when {
                    session.rerouting -> "Rota yeniden hesaplanıyor…"
                    arrived -> session.destination.name
                    else -> m.instruction
                },
                if (arrived) PanoIcons.Flag else maneuverIcon(m.type), null, cell,
            ) { AppSheet.openNav() }
        }
        step != null -> Maneuver(step.distance, step.street ?: step.maneuver, null, step.icon, cell) { Launch.maps(context) }
        charge != null -> {
            val stats = listOfNotNull(
                charge.remainingMin?.takeIf { charge.flowing && it > 0 }?.let { "Kalan" to durationText(it) },
                charge.targetPercent?.let { "Hedef" to "%$it" },
                charge.kind?.let { "Tür" to it.name },
            )
            Row(cell, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                stats.forEach { (label, value) ->
                    Column(Modifier.padding(bottom = 8.dp)) {
                        PanelTitle(label.uppercase(Locale.forLanguageTag("tr-TR")))
                        Text(value, color = c.text, fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
        else -> Row(
            cell.clickable(role = Role.Button) { if (AppSheet.nav) AppSheet.close() else AppSheet.openNav() }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(PanoIcons.Search, contentDescription = null, tint = activeColor(), modifier = Modifier.size(38.dp))
            Text("Nereye gidiyoruz?", color = c.text, fontSize = 27.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 18.dp))
        }
    }
}

@Composable
private fun Maneuver(distance: String?, title: String, vector: ImageVector?, bitmap: android.graphics.Bitmap?, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPano.current
    Row(modifier.clickable(role = Role.Button, onClickLabel = "Navigasyon", onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(76.dp))
        else Icon(vector ?: PanoIcons.Navigation, contentDescription = null, tint = activeColor(), modifier = Modifier.size(80.dp))
        Column(Modifier.weight(1f).padding(start = 4.dp, end = 10.dp, bottom = 6.dp)) {
            if (distance != null) Text(distance, color = c.text, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(title, color = c.text, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ───────────────────────── Sol ray ─────────────────────────

/** Kilit (araç bildiriyorsa), ses ve batarya. Sağ kenarı boydan boya ince bir ışık. */
@Composable
private fun PanoramaRail(v: VehicleState, volume: UfukVolume) {
    val c = LocalPano.current
    Column(
        Modifier.width(PanoramaRailWidth).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color.Black, Color(0xFF060D19)))).drawBehind {
            drawRect(
                Brush.verticalGradient(0f to PanoramaLight.copy(alpha = 0.1f), 0.5f to PanoramaLight.copy(alpha = 0.75f), 1f to PanoramaLight.copy(alpha = 0.1f)),
                Offset(size.width - 1.5.dp.toPx(), 0f), Size(1.5.dp.toPx(), size.height),
            )
        }.padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Önizlemedeki "kilitli" örnek değerdir; gösterilmez.
        val locked = v.locked.takeIf { !v.isPreview }
        if (locked != null) {
            Icon(
                if (locked) PanoIcons.Lock else PanoIcons.Unlock, contentDescription = if (locked) "Araç kilitli" else "Araç kilitli değil",
                tint = if (locked) activeColor() else c.secondary, modifier = Modifier.padding(top = 10.dp).size(38.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        RoundIconButton(PanoIcons.Plus, "Sesi aç", { volume.adjust(AudioManager.ADJUST_RAISE) }, Color.Transparent, c.secondary, size = 72.dp, iconSize = 28.dp)
        RoundIconButton(
            if (volume.muted || volume.level == 0) PanoIcons.SpeakerOff else PanoIcons.Speaker, if (volume.muted) "Sesi aç" else "Sessize al",
            { volume.adjust(AudioManager.ADJUST_TOGGLE_MUTE) }, Color.Transparent, if (volume.muted) Accent.Red else activeColor(), size = 72.dp, iconSize = 34.dp,
        )
        RoundIconButton(PanoIcons.Minus, "Sesi kıs", { volume.adjust(AudioManager.ADJUST_LOWER) }, Color.Transparent, c.secondary, size = 72.dp, iconSize = 28.dp)
        Spacer(Modifier.weight(1f))
        BatteryGauge(v.batteryPercent, charging = v.charge?.isActive == true)
    }
}

@Composable
private fun BatteryGauge(percent: Int?, charging: Boolean) {
    val c = LocalPano.current
    val tone = when { charging -> Accent.Green; (percent ?: 100) <= 15 -> Accent.Red; else -> activeColor() }
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.width(42.dp).height(74.dp)) {
            val cap = 6.dp.toPx()
            val r = CornerRadius(5.dp.toPx())
            drawRoundRect(tone, Offset(size.width * 0.3f, 0f), Size(size.width * 0.4f, cap + 2), CornerRadius(2.dp.toPx()))
            drawRoundRect(tone, Offset(1.5.dp.toPx(), cap), Size(size.width - 3.dp.toPx(), size.height - cap - 1.5.dp.toPx()), r, style = Stroke(2.5.dp.toPx()))
            if (percent != null) {
                val pad = 6.dp.toPx()
                val full = size.height - cap - 2 * pad
                val h = full * percent.coerceIn(0, 100) / 100f
                drawRoundRect(
                    Brush.verticalGradient(listOf(tone.copy(alpha = 0.85f), tone.copy(alpha = 0.35f)), size.height - pad - h, size.height - pad),
                    Offset(pad, size.height - pad - h), Size(size.width - 2 * pad, h), CornerRadius(3.dp.toPx()),
                )
            }
        }
        if (charging) Icon(PanoIcons.Bolt, contentDescription = "Şarj kablosu takılı", tint = c.text, modifier = Modifier.padding(top = 6.dp).size(30.dp))
    }
    Text(percent?.let { "%$it" } ?: "%–", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
}

// ───────────────────────── Eğik paneller ─────────────────────────

/** "Önizleme", sürüş modu, rejen, tüketim ve açık kapı/cam uyarıları tek satırda. */
@Composable
private fun StatusChips(v: VehicleState) {
    val c = LocalPano.current
    val chips = listOfNotNull(
        "Önizleme · araç bağlı değil".takeIf { v.isPreview },
        v.driveMode?.label,
        v.regen?.let { "Rejen ${it.label}" },
        v.consumption?.takeIf { !v.isPreview }?.let { "${decimal(it.kwh100)} kWh/100 km" },
    )
    Row(Modifier.height(40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        chips.forEach {
            Text(
                it, color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(SlantShape).background(c.glass).padding(horizontal = 18.dp, vertical = 7.dp),
            )
        }
        v.openings?.open.orEmpty().take(2).forEach { OpeningChip(it) }
    }
}

/** Eğik kesik panelin gövdesi; altta kalan panelin genişliği eğimi sürdürecek kadar dardır. */
@Composable
private fun CutPanel(width: Dp, modifier: Modifier = Modifier, height: Dp = PanelHeight, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.width(width).height(height).clip(CutShape).then(modifier).background(Panel)
            .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xCC4E9AE0), Color(0x40406C9C))), CutShape)
            .padding(start = 24.dp, top = 14.dp, bottom = 8.dp),
        content = content,
    )
}

private val PanelHeight = 238.dp

@Composable
private fun SuggestionPanel(controls: MapControls) {
    val c = LocalPano.current
    val context = LocalContext.current
    val saved by SavedPlaces.places.collectAsState()
    val here = controls.position
    CutPanel(PanelWidth) {
        Row(Modifier.fillMaxWidth().padding(end = 40.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PanelTitle("ÖNERİLER", Modifier.weight(1f))
            // Rota hesaplanmadan süre bilinmez; uzaklık düz çizgidir ve öyle yazılır.
            if (here != null && saved.isNotEmpty()) Text("kuş uçuşu", color = c.tertiary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
        Shortcut.entries.forEachIndexed { i, s ->
            val place = saved[s]
            SuggestionRow(
                if (s == Shortcut.Home) PanoIcons.Home else PanoIcons.Work, s.label,
                if (place == null) "Ekle" else here?.let { formatDistance(distanceM(it.latitude, it.longitude, place.lat, place.lon)) },
                dim = place == null, inset = 50.dp + 14.dp * i,
            ) {
                if (place != null) PanoNav.preview(context, place)
                AppSheet.openNav()
            }
            Box(Modifier.fillMaxWidth().padding(end = 62.dp + 14.dp * i).height(1.dp).background(c.hairline))
        }
        SuggestionRow(PanoIcons.Bolt, "Şarj istasyonu", "Yakında ara", dim = true, inset = 78.dp) { AppSheet.openChargers() }
    }
}

@Composable
private fun SuggestionRow(icon: ImageVector, label: String, trailing: String?, dim: Boolean, inset: Dp, onClick: () -> Unit) {
    val c = LocalPano.current
    Row(
        Modifier.fillMaxWidth().height(60.dp).clickable(role = Role.Button, onClick = onClick).padding(end = inset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.text, modifier = Modifier.size(32.dp))
        Text(label, color = c.text, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 18.dp))
        if (trailing != null) Text(trailing, color = if (dim) activeColor() else c.secondary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Yönlendirmede önerilerin yerini rota özeti alır. */
@Composable
private fun RoutePanel(session: NavSession) {
    val c = LocalPano.current
    val route = session.route ?: return
    val p = session.progress
    val arrived = session.phase == NavPhase.Arrived
    val remainingS = p?.remainingS ?: route.timeS
    CutPanel(PanelWidth) {
        PanelTitle(if (arrived) "VARDINIZ" else "ROTA")
        Text(session.destination.name, color = c.text, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, end = 50.dp))
        if (!arrived) {
            val clock = SimpleDateFormat("HH:mm", Locale.forLanguageTag("tr-TR")).format(Date(System.currentTimeMillis() + (remainingS * 1000).toLong()))
            Text("${formatDistance(p?.remainingM ?: route.lengthM)} kaldı · varış $clock", color = c.secondary, fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp, end = 76.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(150.dp).height(68.dp).clip(SlantShape).background(Accent.Red.copy(alpha = 0.22f)).border(1.5.dp, Accent.Red, SlantShape)
                    .clickable(role = Role.Button) { PanoNav.stop() },
                contentAlignment = Alignment.Center,
            ) { Text("Bitir", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            if (!arrived && !p?.lanes.isNullOrEmpty()) LaneStrip(p.lanes.take(5), Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun MusicPanel() {
    val c = LocalPano.current
    val context = LocalContext.current
    val now by MediaHub.state.collectAsState()
    val p = now
    val width = PanelWidth - (PanelHeight + 12.dp) * Slope
    val open: () -> Unit = {
        when {
            AppSheet.music -> AppSheet.close()
            p != null || Launch.hasRadio(context) -> AppSheet.openMusic()
            else -> Launch.music(context, null)
        }
    }
    CutPanel(width, Modifier.trackSwipe().clickable(role = Role.Button, onClickLabel = "Şimdi çalıyor", onClick = open), height = if (p == null) 146.dp else PanelHeight) {
        PanelTitle("ŞİMDİ ÇALIYOR")
        Row(Modifier.padding(top = 10.dp, end = 46.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(96.dp).height(78.dp).clip(SlantShape).background(TileOnBrush).border(1.dp, c.hairline, SlantShape),
                contentAlignment = Alignment.Center,
            ) {
                val art = p?.art
                if (art != null) Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(if (p?.radio != null) PanoIcons.Radio else PanoIcons.Music, contentDescription = null, tint = activeColor(), modifier = Modifier.size(36.dp))
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(p?.displayTitle ?: "Çalan bir şey yok", color = if (p != null) c.text else c.secondary, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = if (p == null) "Müziği açmak için dokun" else p.displaySubtitle
                if (sub.isNotBlank()) Text(sub, color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.weight(1f))
        if (p != null) {
            val progress by produceState(0f, p) {
                while (true) {
                    val moved = if (p.isPlaying) ((android.os.SystemClock.elapsedRealtime() - p.positionUpdatedAt) * p.speed).toLong() else 0L
                    value = if (p.durationMs > 0) ((p.positionMs + moved).toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f
                    if (!p.isPlaying) break
                    delay(1_000)
                }
            }
            // Süresi bilinmeyen yayında (radyo) ilerleme çizilmez.
            if (p.durationMs > 0) {
                Box(Modifier.fillMaxWidth().padding(end = 66.dp).height(4.dp).background(c.text.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(activeColor()))
                }
            }
            Row(Modifier.fillMaxWidth().padding(end = 70.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                RoundIconButton(PanoIcons.Previous, "Önceki", { MediaHub.previous() }, Color.Transparent, c.text, size = 72.dp, iconSize = 30.dp)
                RoundIconButton(
                    if (p.isPlaying) PanoIcons.Pause else PanoIcons.Play, if (p.isPlaying) "Duraklat" else "Çal", { MediaHub.playPause() },
                    Color.Transparent, activeColor(), size = 72.dp, iconSize = 38.dp,
                )
                RoundIconButton(PanoIcons.Next, "Sonraki", { MediaHub.next() }, Color.Transparent, c.text, size = 72.dp, iconSize = 30.dp)
            }
        }
    }
}

// ───────────────────────── Saat ve durum ─────────────────────────

/** Bağlantı simgeleri (yalnızca gerçekten bağlıyken) ve saat. Dokununca hızlı ayarlar. */
@Composable
internal fun PanoramaClock(modifier: Modifier) {
    val c = LocalPano.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(1_000) } }
    // (Wi-Fi bağlı, Bluetooth telefonu bağlı)
    val links by produceState(false to false) {
        while (true) {
            value = withContext(Dispatchers.IO) {
                (QuickControls.wifi(context)?.connected == true) to (QuickControls.bluetooth(context)?.connected != null)
            }
            delay(15_000)
        }
    }
    Row(
        modifier.onSizeChanged { UfukBannerArea.end = with(density) { it.width.toDp() } + 48.dp }
            .height(64.dp).clip(SlantShape)
            .clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { if (AppSheet.quick) AppSheet.close() else AppSheet.openQuick() }
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (links.first) Icon(PanoIcons.Wifi, contentDescription = "Wi-Fi bağlı", tint = c.text, modifier = Modifier.size(26.dp))
        if (links.second) Icon(PanoIcons.Bluetooth, contentDescription = "Telefon bağlı", tint = c.text, modifier = Modifier.size(26.dp))
        Text(SimpleDateFormat("HH:mm", Locale.forLanguageTag("tr-TR")).format(Date(now)), color = c.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
    }
}

// ───────────────────────── Alt çubuk ─────────────────────────

/** Sıcaklık yazısı taslaktaki biçimde: "22,0"; araç tam derece kabul ediyorsa "22". */
internal fun panoramaTemp(t: Float, step: Float): String = if (step >= 1f) Math.round(t).toString() else decimal(t)

@Composable
internal fun PanoramaBar(
    climate: ClimateState, screen: Screen, panel: UfukPanel?, locked: Boolean, onNavigate: (Screen) -> Unit, onHome: () -> Unit, modifier: Modifier,
) {
    val c = LocalPano.current
    val context = LocalContext.current
    val playing by MediaHub.state.collectAsState()
    val byd = remember { Launch.hasCarSettings(context) }
    fun toggle(target: Screen) = onNavigate(if (screen == target) Screen.Home else target)
    val openClimate = { toggle(Screen.Climate) }
    Row(
        modifier.background(c.bar ?: Color.Black).drawBehind { drawRect(c.hairline, size = Size(size.width, 1.5.dp.toPx())) }.padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanoramaBarTemp("Sürücü", climate.driver, climate, { climate.changeDriver(-0.5f) }, { climate.changeDriver(0.5f) }, openClimate)
        Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            BarIcon(PanoIcons.Music, if (playing?.isPlaying == true) "Müzik, çalıyor" else "Müzik", panel == UfukPanel.Music) {
                when {
                    AppSheet.music -> AppSheet.close()
                    playing != null || Launch.hasRadio(context) -> AppSheet.openMusic()
                    else -> Launch.music(context, null)
                }
            }
            BarIcon(PanoIcons.Navigation, "Navigasyon", panel == UfukPanel.Nav) { if (AppSheet.nav) AppSheet.close() else AppSheet.openNav() }
            BarIcon(PanoIcons.Phone, "Telefon", panel == UfukPanel.Phone) { if (AppSheet.phone) AppSheet.close() else AppSheet.openPhone() }
            BarIcon(PanoIcons.Home, "Ana ekran", panel == null) { onHome() }
            BarIcon(PanoIcons.Fan, "Klima", panel == UfukPanel.Climate) { openClimate() }
            if (byd) BarIcon(PanoIcons.Car, "Araç ayarları") { Launch.carSettings(context) }
            BarIcon(PanoIcons.Apps, "Uygulamalar", panel == UfukPanel.Apps, dimmed = locked) { toggle(Screen.Apps) }
            BarIcon(PanoIcons.Sliders, "Ayarlar", panel == UfukPanel.Settings, dimmed = locked) { toggle(Screen.Settings) }
            if (byd) BarIcon(PanoIcons.Rotate, "Ekranı döndür") { app.pano.launcher.system.SystemActions.rotate(context) }
        }
        if (climate.dualZone) {
            PanoramaBarTemp("Yolcu", climate.passenger, climate, { climate.changePassenger(-0.5f) }, { climate.changePassenger(0.5f) }, openClimate)
        }
    }
}

@Composable
private fun PanoramaBarTemp(who: String, value: Float, climate: ClimateState, onDown: () -> Unit, onUp: () -> Unit, onOpen: () -> Unit) {
    val c = LocalPano.current
    Row(
        Modifier.height(80.dp).drawBehind {
            drawRect(Brush.horizontalGradient(TempStops, 14.dp.toPx(), size.width - 14.dp.toPx()), Offset(14.dp.toPx(), size.height - 2.dp.toPx()), Size(size.width - 28.dp.toPx(), 4.dp.toPx()), alpha = if (climate.isOff) 0.25f else 1f)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(PanoIcons.Minus, "$who sıcaklığını düşür", onDown, Color.Transparent, TempStops[0], size = 72.dp, iconSize = 28.dp)
        Box(
            Modifier.width(118.dp).fillMaxHeight().clickable(role = Role.Button, onClickLabel = "Klima", onClick = onOpen).semantics { contentDescription = "$who sıcaklığı" },
            contentAlignment = Alignment.Center,
        ) {
            if (climate.isOff) Text("Kapalı", color = c.secondary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            else Text(
                panoramaTemp(value, climate.step), color = c.text, fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, maxLines = 1,
                textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
            )
        }
        RoundIconButton(PanoIcons.Plus, "$who sıcaklığını artır", onUp, Color.Transparent, PanoramaWarm, size = 72.dp, iconSize = 28.dp)
    }
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, active: Boolean = false, dimmed: Boolean = false, onClick: () -> Unit) {
    val c = LocalPano.current
    val tint = if (active) activeColor() else if (dimmed) c.tertiary.copy(alpha = 0.6f) else c.secondary
    Box(
        Modifier.width(100.dp).fillMaxHeight().then(if (active) Modifier.lightLine(up = 14.dp) else Modifier)
            .drawBehind {
                if (active) drawCircle(Brush.radialGradient(listOf(PanoramaLight.copy(alpha = 0.28f), Color.Transparent), radius = 44.dp.toPx()), 44.dp.toPx())
            }
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(42.dp)) }
}
