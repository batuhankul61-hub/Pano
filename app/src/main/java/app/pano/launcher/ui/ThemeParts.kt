package app.pano.launcher.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.Launch
import app.pano.launcher.media.MediaHub
import app.pano.launcher.media.NowPlaying
import app.pano.launcher.navigation.NavHub
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.NavSession
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.navigation.SavedPlaces
import app.pano.launcher.navigation.formatDistance
import app.pano.launcher.navigation.formatDuration
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.vehicle.ChargeState
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleState
import app.pano.launcher.vehicle.decimal
import app.pano.launcher.weather.WeatherHub
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Kendi yerleşimi olan gece temalarının (Kızıl Alaşım, Titan) ortak mantığı: neyin gösterileceği burada,
 * nasıl göründüğü temanın kendi dosyasında.
 */

private val Tr = Locale.forLanguageTag("tr-TR")

/** Ana göstergede okunan değer: sürüşte hız, park hâlinde şarj olurken batarya yüzdesi. */
internal class MainReadout(val text: String?, val unit: String, val title: String?, val charging: Boolean, val over: Boolean, val limit: Int?)

@Composable
internal fun mainReadout(v: VehicleState, driving: Boolean): MainReadout {
    // Sürüşte şarj görünümü hiç açılmaz (hatalı bir sinyal hızı gizlemesin).
    val charge = v.charge?.takeIf { it.isActive && !driving }
    val limit = navSpeedLimit()
    if (charge != null) {
        val flowing = charge.charging == true || (charge.charging == null && (charge.powerKw ?: 0f) >= ChargeState.MIN_ACTIVE_KW)
        val state = when { charge.finished == true -> "Şarj tamam"; flowing -> "Şarj oluyor"; else -> "Kablo takılı" }
        val power = charge.powerKw?.takeIf { flowing }?.let { "${decimal(it)}\u00A0kW" }
        return MainReadout(v.batteryPercent?.toString(), "%", listOfNotNull(state, power).joinToString(" · "), flowing, false, null)
    }
    return MainReadout(v.speedKmh?.toString(), "km/sa", null, false, limit != null && v.speedKmh != null && v.speedKmh > limit, limit)
}

/** Etkin vites; bilinmiyorsa ilerleyen araçta D sayılır, yoksa null (uydurma "P" yok). */
internal fun shownGear(v: VehicleState, driving: Boolean): Gear? = v.gear ?: Gear.D.takeIf { driving }

/** Durum çipleri: önizleme uyarısı ve sürüş modu. */
internal fun statusLabels(v: VehicleState): List<String> =
    listOfNotNull("Önizleme · araç bağlı değil".takeIf { v.isPreview }, v.driveMode?.label)

/** Sıradaki manevra ya da arama çağrısı. */
internal class RouteBrief(
    val headline: String?, val title: String, val icon: ImageVector?, val bitmap: Bitmap?, val trip: String?,
    /** Pano'nun kendi yönlendirmesi sürüyorsa bitirme eylemi. */
    val onStop: (() -> Unit)?, val onOpen: () -> Unit,
)

/** Yaklaşılan kavşağın şeritleri, haritanın üstünde koyu zeminde; bilinmiyorsa hiçbir şey çizilmez. */
@Composable
internal fun RouteLanes(session: NavSession?, modifier: Modifier) {
    val lanes = session?.takeIf { it.phase == NavPhase.Active && !it.rerouting }?.progress?.lanes
    if (lanes.isNullOrEmpty()) return
    val shape = RoundedCornerShape(14.dp)
    // Oklar beyaz: gündüz temasında da zemin koyu.
    val ground = LocalPano.current.let { if (it.isDark) it.glass else Color(0xE01C1C1F) }
    LaneStrip(lanes.take(6), modifier.clip(shape).background(ground).border(1.dp, LocalPano.current.hairline, shape))
}

@Composable
internal fun rememberRouteBrief(session: NavSession?): RouteBrief {
    val context = LocalContext.current
    val external by NavHub.state.collectAsState()
    val step = external
    val route = session?.route
    if (session != null && route != null) {
        val p = session.progress
        val m = route.maneuvers[(p?.nextIndex ?: 0).coerceIn(0, route.maneuvers.lastIndex)]
        val arrived = session.phase == NavPhase.Arrived
        val s = p?.remainingS ?: route.timeS
        val clock = SimpleDateFormat("HH:mm", Tr).format(Date(System.currentTimeMillis() + (s * 1000).toLong()))
        return RouteBrief(
            if (arrived) "Vardınız" else p?.let { formatDistance(it.distanceToNextM) },
            when { session.rerouting -> "Rota yeniden hesaplanıyor…"; arrived -> session.destination.name; else -> m.instruction },
            if (arrived) PanoIcons.Flag else maneuverIcon(m.type), null,
            if (arrived) null else "$clock · ${formatDuration(s)} · ${formatDistance(p?.remainingM ?: route.lengthM)}",
            onStop = { PanoNav.stop() }, onOpen = { AppSheet.openNav() },
        )
    }
    if (step != null) {
        return RouteBrief(step.distance, step.street ?: step.maneuver, null, step.icon, step.eta, null) { Launch.maps(context) }
    }
    return RouteBrief(null, "Nereye gidiyoruz?", PanoIcons.Search, null, null, null) { if (AppSheet.nav) AppSheet.close() else AppSheet.openNav() }
}

/** Parçanın ilerlemesi (0–1), saniyede bir; süresi bilinmeyen yayında 0. */
@Composable
internal fun trackProgress(now: NowPlaying?): State<Float> = produceState(0f, now) {
    while (now != null) {
        val moved = if (now.isPlaying) ((android.os.SystemClock.elapsedRealtime() - now.positionUpdatedAt) * now.speed).toLong() else 0L
        value = if (now.durationMs > 0) ((now.positionMs + moved).toFloat() / now.durationMs).coerceIn(0f, 1f) else 0f
        if (!now.isPlaying) break
        delay(1_000)
    }
}

/** Müzik kartına dokununca: çalan varsa (ya da araçta radyo varsa) kart açılır, yoksa müzik uygulaması. */
internal fun openMusic(context: Context) = when {
    AppSheet.music -> AppSheet.close()
    MediaHub.state.value != null || Launch.hasRadio(context) -> AppSheet.openMusic()
    else -> Launch.music(context, null)
}

/** Saat, "HH:mm". */
@Composable
internal fun clockText(): String {
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(1_000) } }
    return SimpleDateFormat("HH:mm", Tr).format(Date(now))
}

/** Dış sıcaklık: önce araç, yoksa hava durumu; ikisi de yoksa null. */
@Composable
internal fun outsideTemp(v: VehicleState): Int? {
    val weather by WeatherHub.state.collectAsState()
    return v.outsideTempC ?: weather?.let { Math.round(it.temperatureC).toInt() }
}

/** Anlık güç: "18 kW", geri kazanımda "−12 kW"; bilinmiyorsa null. */
internal fun powerText(kw: Int?): String? = kw?.let { "${if (it < 0) "−" else ""}${Math.abs(it)}\u00A0kW" }

/** Ortalama tüketim: "14,8 kWh/100 km"; bilinmiyorsa null. */
internal fun averageText(v: VehicleState): String? = v.shownConsumption?.let { "${decimal(it.kwh100)}\u00A0kWh/100\u00A0km" }

internal fun toggleQuick() = if (AppSheet.quick) AppSheet.close() else AppSheet.openQuick()

/** Etkin yönlendirme; rota yalnızca önizleniyorsa null. */
internal fun NavSession?.active(): NavSession? = this?.takeIf { it.phase != NavPhase.Preview && it.route != null }

/**
 * Temanın gece haritası: hıza göre yakınlık, elle kaydırılınca geri dönüş, uzun basılan yer, harita
 * düğmeleri ve lisans gereği atıf. [shade] haritanın üstüne, düğmelerin altına çizilir.
 */
@Composable
internal fun ThemedMap(
    v: VehicleState, session: NavSession?, endInset: Float, bottomInset: Float, modifier: Modifier,
    startInset: Float = 0f, pressedStart: Dp = 24.dp, controlsBottom: Dp = 28.dp,
    dark: Boolean = true, /** Eğik, ufka uzanan görüş; kapalıysa düz kuş bakışı. */ tilted: Boolean = true,
    /** Atfın alttan boşluğu; null = harita düğmelerinin altı. */ creditBottom: Dp? = null, shade: @Composable BoxScope.() -> Unit = {},
) {
    val c = LocalPano.current
    val context = LocalContext.current
    val granted = remember { hasLocationPermission(context) }
    LaunchedEffect(Unit) { PanoNav.init(context); SavedPlaces.init(context) }
    val controls = rememberMapControls()
    Box(modifier) {
        LiveMap(
            Modifier.fillMaxSize(), dark = dark, showLocation = granted, bottomInset = bottomInset, endInset = endInset,
            interactive = true, horizon = tilted, startInset = startInset,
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
        shade()
        PressedPlace(
            controls, session == null,
            Modifier.align(Alignment.BottomStart).padding(start = pressedStart, bottom = controlsBottom).then(Modifier.padding(end = 120.dp)),
        )
        MapButtons(controls, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = controlsBottom))
        // OpenStreetMap lisansı gereği atıf görünür kalmalı; kart sağı ya da altı örterken öbür köşeye geçer.
        Text(
            "© OpenFreeMap © OpenMapTiles © OpenStreetMap",
            color = c.secondary, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium,
            modifier = when {
                endInset > 0f -> Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = creditBottom ?: 8.dp)
                else -> Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = creditBottom ?: (controlsBottom - 20.dp).coerceAtLeast(6.dp))
            },
        )
    }
}
