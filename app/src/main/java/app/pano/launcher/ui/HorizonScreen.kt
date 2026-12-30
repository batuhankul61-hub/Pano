package app.pano.launcher.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.Launch
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.NavHub
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.navigation.SavedPlaces
import app.pano.launcher.navigation.Shortcut
import app.pano.launcher.navigation.formatDistance
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.vehicle.ChargeState
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState
import app.pano.launcher.vehicle.decimal
import kotlinx.coroutines.delay

/*
 * Gece Ufku (tasarım: Gemini, seçilen taslak "Ufuk A"): harita bir panel değil, dünyanın zemini.
 * Ufuk çizgisi ekranı baştan başa keser; altında gidiş yönüne dönük eğik harita, üstünde alacakaranlık
 * gökyüzü. Sürüş bilgisi gökyüzünde kutusuz durur, araç arkadan görünür. Yalnızca yatay ekranda;
 * dikeyde Ufuk'un kendi başlığı bu temanın renkleriyle çizilir.
 */

/** Ufuk çizgisinin tasarım tuvalindeki yeri. */
private val HorizonY = 294.dp

/** Arkadan görünen aracın boyu; çizim 180×146 birimlik taslaktan ölçeklenir. */
private val CarWidth = 216.dp
private val CarHeight = 176.dp

private val Peach = Color(0xFFFFB47A)

@Composable
internal fun HorizonHome(endInset: Float, modifier: Modifier) {
    val c = LocalPano.current
    val context = LocalContext.current
    val granted = remember { hasLocationPermission(context) }
    LaunchedEffect(Unit) { PanoNav.init(context); SavedPlaces.init(context) }
    val own by PanoNav.state.collectAsState()
    val session = own?.takeIf { it.phase != NavPhase.Preview && it.route != null }
    val preview = own?.phase == NavPhase.Preview && own?.route != null
    val v by VehicleHub.state.collectAsState()
    val driving by VehicleHub.isDriving.collectAsState()
    val controls = rememberMapControls()

    androidx.compose.foundation.layout.BoxWithConstraints(modifier.background(c.background)) {
        val mapHeight = maxHeight - HorizonY
        LiveMap(
            Modifier.padding(top = HorizonY).fillMaxSize(), dark = true, showLocation = granted,
            bottomInset = 0f, endInset = endInset, interactive = true, horizon = true,
        )

        // Hıza göre yakınlık ve elle kaydırılan haritanın geri dönmesi: Ufuk'taki kurallar, eğik görüşe göre biraz daha yakın.
        val speedZoom = when (val s = v.speedKmh) {
            null -> 17.0
            else -> if (s < 30) 17.0 else if (s < 60) 16.6 else if (s < 90) 15.8 else 15.0
        }
        LaunchedEffect(speedZoom, session != null) { if (session != null) controls.setTrackingZoom(speedZoom) }
        val free = controls.isFree
        LaunchedEffect(free, session != null) {
            if (free && session != null) { delay(AutoRecenterMs); controls.recenter() }
        }

        Sky(Modifier.fillMaxSize())

        // Araç yalnızca harita onu izlerken: kaydırılmış haritada ya da önizlemede yanlış yerde dururdu.
        val following = !free && !preview && endInset == 0f
        AnimatedVisibility(
            following, enter = fadeIn(tween(UfukMotionMs)), exit = fadeOut(tween(UfukMotionMs)),
            modifier = Modifier.align(Alignment.TopCenter).offset(y = HorizonY + mapHeight * HORIZON_CAR_ANCHOR - CarHeight * 0.72f),
        ) { CarFromBehind(lights = driving, modifier = Modifier.size(CarWidth * 1.6f, CarHeight * 1.12f)) }

        // Sol üst: sürüşte hız, park halinde batarya. Uyarı ve önizleme etiketleri ufkun hemen altında.
        SkyVehicle(v, driving, Modifier.align(Alignment.TopStart).padding(start = 48.dp, top = 18.dp).width(440.dp))
        Column(
            Modifier.align(Alignment.TopStart).padding(start = 48.dp, top = HorizonY + 20.dp).width(420.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VehicleChips(v, onMap = true)
            v.openings?.open.orEmpty().take(2).forEach { OpeningChip(it) }
        }

        SkyRoute(Modifier.align(Alignment.TopCenter).padding(top = 34.dp).width(640.dp))
        SkyClock(Modifier.align(Alignment.TopEnd).padding(end = 48.dp, top = 28.dp))

        // Uzun basılan yerin kartı müzik kartının yerini alır.
        val pressed = controls.pressed != null
        AnimatedVisibility(
            !pressed, enter = fadeIn(tween(UfukMotionMs)), exit = fadeOut(tween(UfukMotionMs)),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 28.dp),
        ) { SkyMusicCard() }
        // İğnenin yeri haritanın kendi köşesine göre hesaplanır; bu yüzden harita alanıyla aynı kutuda.
        Box(Modifier.padding(top = HorizonY).fillMaxSize()) {
            PressedPlace(controls, session == null, Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 28.dp).width(600.dp))
        }

        if (session != null) {
            NavBottomBar(session, Modifier.align(Alignment.BottomEnd).padding(end = 136.dp, bottom = 28.dp).width(440.dp).clip(RoundedCornerShape(24.dp)).background(c.glass))
        }
        MapButtons(controls, Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 28.dp))
        // OpenStreetMap lisansı gereği atıf görünür kalmalı.
        Text(
            "© OpenFreeMap © OpenMapTiles © OpenStreetMap",
            color = c.secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 5.dp),
        )
    }
}

// ───────────────────────── Gökyüzü ─────────────────────────

/** Uzak şehir silüeti: genişlik ve yükseklik (tasarım birimi). Süs; gerçek binaları göstermez. */
private val Skyline = listOf(
    46 to 10, 30 to 22, 58 to 12, 24 to 30, 70 to 14, 38 to 20, 26 to 38, 64 to 12, 44 to 24, 80 to 10, 28 to 34, 52 to 16,
    34 to 26, 90 to 12, 40 to 20, 24 to 42, 60 to 14, 48 to 28, 76 to 10, 32 to 24, 56 to 16, 26 to 32, 84 to 12, 42 to 22,
    30 to 36, 66 to 12, 50 to 18, 28 to 28, 72 to 10, 60 to 16,
)

@Composable
private fun Sky(modifier: Modifier) {
    val bar = LocalPano.current.bar ?: Color.Black
    Canvas(modifier) {
        val y = HorizonY.toPx()
        val u = 1.dp.toPx()
        drawRect(
            Brush.verticalGradient(
                0f to Color(0xFF040812), 0.48f to Color(0xFF081628), 0.8f to Color(0xFF102C42), 1f to Color(0xFF1F4258), endY = y,
            ),
            size = Size(size.width, y),
        )
        // Ufuk ışıması: ortada en parlak, yukarı ve yanlara yumuşakça söner.
        withTransform({ scale(1f, 0.19f, Offset(size.width * 0.5f, y)) }) {
            val r = size.width * 0.62f
            drawRect(
                Brush.radialGradient(
                    0f to Color(0xFFFFD2A8).copy(alpha = 0.85f), 0.3f to Peach.copy(alpha = 0.5f),
                    0.65f to Peach.copy(alpha = 0.16f), 1f to Color.Transparent,
                    center = Offset(size.width * 0.5f, y), radius = r,
                ),
                topLeft = Offset(0f, y - r), size = Size(size.width, r),
            )
        }
        var x = 0f
        var i = 0
        while (x < size.width) {
            val (w, h) = Skyline[i++ % Skyline.size]
            drawRect(Color(0xFF0A1826), Offset(x, y - h * u), Size(w * u + 1f, h * u))
            x += w * u
        }
        // Harita ufka doğru pusa karışır.
        drawRect(
            Brush.verticalGradient(
                0f to Color(0xFF14293C), 0.35f to Color(0xFF10233A).copy(alpha = 0.72f), 1f to Color.Transparent,
                startY = y, endY = y + 130 * u,
            ),
            topLeft = Offset(0f, y), size = Size(size.width, 130 * u),
        )
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Transparent, 0.18f to Peach.copy(alpha = 0.5f), 0.5f to Color(0xFFFFF0E2),
                0.82f to Peach.copy(alpha = 0.5f), 1f to Color.Transparent,
            ),
            topLeft = Offset(0f, y - 1.2f * u), size = Size(size.width, 2.4f * u),
        )
        // Zemin alt çubuğa erir.
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to bar, startY = size.height - 110 * u, endY = size.height),
            topLeft = Offset(0f, size.height - 110 * u), size = Size(size.width, 110 * u),
        )
    }
}

/**
 * Sürüşte hız, park halinde (ya da hız bilinmiyorken) batarya aynı büyük yerde durur; şarjda durum
 * satırı eklenir. Bilinmeyen değer yazılmaz.
 */
@Composable
private fun SkyVehicle(v: VehicleState, driving: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    val charge = v.charge?.takeIf { it.isActive && !driving }
    val battery = v.batteryPercent
    val showBattery = !driving && battery != null && (charge != null || v.gear == Gear.P || v.speedKmh == null)
    val limit = navSpeedLimit()
    val over = limit != null && v.speedKmh != null && v.speedKmh > limit
    Column(modifier) {
        Row {
            Text(
                when { showBattery -> "%$battery"; else -> v.speedKmh?.toString() ?: "–" },
                color = when { !showBattery && over -> Accent.Red; !showBattery && v.speedKmh == null -> c.tertiary; else -> c.text },
                fontSize = 156.sp, lineHeight = 160.sp, fontWeight = FontWeight.Light, letterSpacing = (-7).sp, maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            if (!showBattery) {
                Column(Modifier.alignByBaseline().padding(start = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (limit != null) SpeedLimitSign(limit, 76.dp, Modifier.padding(bottom = 10.dp))
                    Text("km/sa", color = c.secondary, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            // Bilinmeyen vites vurgulanmaz (uydurma "P" yok).
            Gear.entries.forEach { g ->
                val on = v.gear == g || (v.gear == null && g == Gear.D && driving)
                Text(g.name, color = if (on) Peach else c.tertiary, fontSize = 26.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
            if (charge != null) {
                val flowing = charge.charging == true || (charge.charging == null && (charge.powerKw ?: 0f) >= ChargeState.MIN_ACTIVE_KW)
                Icon(PanoIcons.Bolt, contentDescription = null, tint = if (flowing) Accent.Green else c.secondary, modifier = Modifier.size(24.dp))
                Text(
                    listOfNotNull(
                        if (charge.finished == true) "Şarj tamam" else if (flowing) null else "Kablo takılı",
                        charge.powerKw?.takeIf { flowing }?.let { "${decimal(it)} kW" },
                        charge.remainingMin?.takeIf { flowing && it > 0 }?.let(::durationText),
                    ).joinToString(" · ").ifEmpty { "Şarj oluyor" },
                    color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            } else if (battery != null || v.rangeKm != null) {
                if (!showBattery && battery != null) {
                    Box(Modifier.width(96.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.text.copy(alpha = 0.18f))) {
                        Box(
                            Modifier.fillMaxHeight().fillMaxWidth(battery.coerceIn(0, 100) / 100f).clip(RoundedCornerShape(4.dp))
                                .background(if (battery <= 15) Accent.Red else Peach),
                        )
                    }
                }
                Text(
                    listOfNotNull(battery?.takeIf { !showBattery }?.let { "%$it" }, v.rangeKm?.let { "$it km" }).joinToString(" · "),
                    color = c.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
        }
    }
}

/** Gökyüzünün ortası: yönlendirmede sıradaki manevra, yoksa arama ve kayıtlı yerler. */
@Composable
private fun SkyRoute(modifier: Modifier) {
    val c = LocalPano.current
    val context = LocalContext.current
    val own by PanoNav.state.collectAsState()
    val session = own?.takeIf { it.phase != NavPhase.Preview && it.route != null }
    val external by NavHub.state.collectAsState()
    val saved by SavedPlaces.places.collectAsState()
    val step = external
    when {
        session != null -> {
            val route = session.route!!
            val p = session.progress
            val m = route.maneuvers[(p?.nextIndex ?: 0).coerceIn(0, route.maneuvers.lastIndex)]
            val arrived = session.phase == NavPhase.Arrived
            SkyManeuver(
                distance = if (arrived) null else p?.let { formatDistance(it.distanceToNextM) },
                title = when {
                    session.rerouting -> "Rota yeniden hesaplanıyor…"
                    arrived -> "Vardınız: ${session.destination.name}"
                    else -> m.instruction
                },
                detail = null, vector = if (arrived) PanoIcons.Flag else maneuverIcon(m.type), bitmap = null, modifier = modifier,
                extra = { if (!arrived && !p?.lanes.isNullOrEmpty()) LaneStrip(p!!.lanes!!, Modifier.padding(top = 10.dp)) },
            ) { AppSheet.openNav() }
        }
        step != null -> SkyManeuver(step.distance, step.street ?: step.maneuver, step.eta, null, step.icon, modifier) { Launch.maps(context) }
        AppSheet.nav -> Unit
        else -> Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            val shape = RoundedCornerShape(40.dp)
            Row(
                Modifier.fillMaxWidth().height(80.dp).clip(shape)
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.05f))))
                    .border(1.dp, c.hairline, shape).clickable(role = Role.Button) { AppSheet.openNav() }.padding(horizontal = 30.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(PanoIcons.Search, contentDescription = null, tint = c.text, modifier = Modifier.size(28.dp))
                Text("Nereye gidiyoruz?", color = c.text.copy(alpha = 0.85f), fontSize = 24.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 18.dp))
            }
            // Yalnızca gerçekten kaydedilmiş Ev / İş.
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Shortcut.entries.forEach { s ->
                    val place = saved[s] ?: return@forEach
                    Row(
                        Modifier.height(72.dp).clip(RoundedCornerShape(36.dp)).clickable(role = Role.Button) {
                            PanoNav.preview(context, place)
                            AppSheet.openNav()
                        }.padding(horizontal = 26.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (s == Shortcut.Home) PanoIcons.Home else PanoIcons.Work, contentDescription = null, tint = Peach, modifier = Modifier.size(28.dp))
                        Text(s.label, color = c.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SkyManeuver(
    distance: String?, title: String, detail: String?, vector: ImageVector?, bitmap: android.graphics.Bitmap?, modifier: Modifier,
    extra: @Composable () -> Unit = {}, onClick: () -> Unit,
) {
    val c = LocalPano.current
    Row(
        modifier.clip(RoundedCornerShape(28.dp)).clickable(role = Role.Button, onClickLabel = "Navigasyon", onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(96.dp))
        else Icon(vector ?: PanoIcons.Navigation, contentDescription = null, tint = Peach, modifier = Modifier.size(104.dp))
        Column(Modifier.padding(start = 24.dp)) {
            if (distance != null) {
                Text(distance, color = c.text, fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp, maxLines = 1)
            }
            Text(title, color = c.text, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, color = c.secondary, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            extra()
        }
    }
}

/** Saat ve dış sıcaklık, kutusuz. Dokununca hızlı ayarlar. */
@Composable
private fun SkyClock(modifier: Modifier) {
    val c = LocalPano.current
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(1_000) } }
    val weather by app.pano.launcher.weather.WeatherHub.state.collectAsState()
    Column(
        modifier.clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { if (AppSheet.quick) AppSheet.close() else AppSheet.openQuick() }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            java.text.SimpleDateFormat("HH:mm", java.util.Locale.forLanguageTag("tr-TR")).format(java.util.Date(now)),
            color = c.text, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Light,
        )
        // Önce aracın dış sıcaklık sensörü, yoksa hava durumu.
        val outside = outsideTemp(VehicleHub.state.collectAsState().value)
        if (outside != null) {
            Text(
                listOfNotNull("$outside°", weather?.description).joinToString(" · "), color = c.secondary, fontSize = 20.sp,
                fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1,
            )
        }
    }
}

/** Sol alttaki cam müzik kartı; yalnızca bir şey çalıyorsa çizilir. */
@Composable
private fun SkyMusicCard() {
    val c = LocalPano.current
    val p = MediaHub.state.collectAsState().value ?: return
    val shape = RoundedCornerShape(28.dp)
    val progress by produceState(0f, p) {
        while (true) {
            val moved = if (p.isPlaying) ((android.os.SystemClock.elapsedRealtime() - p.positionUpdatedAt) * p.speed).toLong() else 0L
            value = if (p.durationMs > 0) ((p.positionMs + moved).toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f
            if (!p.isPlaying) break
            delay(1_000)
        }
    }
    Column(
        Modifier.width(456.dp).trackSwipe().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xE016293D), Color(0xE80A1421))))
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x40DCEBFF), Color(0x10DCEBFF))), shape)
            .clickable(role = Role.Button, onClickLabel = "Şimdi çalıyor") { if (AppSheet.music) AppSheet.close() else AppSheet.openMusic() }
            .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(88.dp).clip(RoundedCornerShape(18.dp)).background(c.raised), contentAlignment = Alignment.Center) {
                val art = p.art
                if (art != null) Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(if (p.radio != null) PanoIcons.Radio else PanoIcons.Music, contentDescription = null, tint = Peach, modifier = Modifier.size(36.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 18.dp)) {
                Text(p.displayTitle, color = c.text, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p.displaySubtitle.isNotBlank()) {
                    Text(p.displaySubtitle, color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Süresi bilinmeyen yayında (radyo) ilerleme çizilmez.
            if (p.durationMs > 0) {
                Box(Modifier.weight(1f).padding(end = 14.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.text.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Peach))
                }
            } else Spacer(Modifier.weight(1f))
            RoundIconButton(PanoIcons.Previous, "Önceki", { MediaHub.previous() }, Color.Transparent, c.text, size = 72.dp, iconSize = 26.dp)
            RoundIconButton(
                if (p.isPlaying) PanoIcons.Pause else PanoIcons.Play, if (p.isPlaying) "Duraklat" else "Çal", { MediaHub.playPause() },
                Peach.copy(alpha = 0.22f), Peach, size = 72.dp, iconSize = 30.dp,
            )
            RoundIconButton(PanoIcons.Next, "Sonraki", { MediaHub.next() }, Color.Transparent, c.text, size = 72.dp, iconSize = 26.dp)
        }
    }
}

// ───────────────────────── Araç ─────────────────────────

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

/** Taslaktaki aracın parçaları (180×146 birim). */
private object RearCar {
    val mirrorL = path("M22,38 L4,34 L3,43 L20,46 Z")
    val mirrorR = path("M158,38 L176,34 L177,43 L160,46 Z")
    val body = path("M6,66 C6,48 18,40 36,36 L144,36 C162,40 174,48 174,66 L178,112 C178,125 168,132 154,132 L26,132 C12,132 2,125 2,112 Z")
    val lower = path("M10,110 L170,110 L162,132 L18,132 Z")
    val diffuser = path("M44,119 L136,119 L128,132 L52,132 Z")
    val shoulder = path("M12,68 Q90,60 168,68 L166,73 Q90,65 14,73 Z")
    val glass = path("M22,40 L38,7 C41,2 49,0 60,0 L120,0 C131,0 139,2 142,7 L158,40 Z")
    val glare = path("M42,8 L138,8 L146,23 L34,23 Z")
    val spoiler = path("M35,3 C37,-3 143,-3 145,3 L139,9 L41,9 Z")
}

/** Arkadan görünen SUV. [lights]: sürüşte farlar yola düşer ve stop şeridi parlar. */
@Composable
private fun CarFromBehind(lights: Boolean, modifier: Modifier) {
    Canvas(modifier.semantics { contentDescription = "Araç" }) {
        val s = CarWidth.toPx() / 180f
        withTransform({
            translate((size.width - 180f * s) / 2f, 6f * s)
            scale(s, s, Offset.Zero)
        }) { drawRearCar(lights) }
    }
}

private fun DrawScope.drawRearCar(lights: Boolean) {
    // Yere düşen ışık: sürüşte kırmızı, parkta sıcak konum halkası.
    withTransform({ scale(1f, 0.2f, Offset(90f, 136f)) }) {
        val glow = if (lights) Color(0xFFFF4A3A) else Peach
        drawCircle(Brush.radialGradient(0f to glow.copy(alpha = 0.55f), 0.55f to glow.copy(alpha = 0.18f), 1f to Color.Transparent, center = Offset(90f, 136f), radius = 138f), 138f, Offset(90f, 136f))
        drawCircle(Color(0xF002050A), 96f, Offset(90f, 136f))
    }
    val tire = Brush.verticalGradient(listOf(Color(0xFF141C26), Color(0xFF04060A)), 96f, 146f)
    drawRoundRect(tire, Offset(4f, 96f), Size(34f, 48f), CornerRadius(8f))
    drawRoundRect(tire, Offset(142f, 96f), Size(34f, 48f), CornerRadius(8f))
    drawPath(RearCar.mirrorL, Color(0xFF182433))
    drawPath(RearCar.mirrorR, Color(0xFF182433))
    drawPath(
        RearCar.body,
        Brush.horizontalGradient(
            0f to Color(0xFF111A26), 0.14f to Color(0xFF263649), 0.28f to Color(0xFF3A4F66), 0.5f to Color(0xFF1D2B3C),
            0.72f to Color(0xFF3C5269), 0.88f to Color(0xFF233245), 1f to Color(0xFF0F1722), startX = 0f, endX = 180f,
        ),
    )
    drawPath(RearCar.lower, Brush.verticalGradient(listOf(Color(0xFF1C2938), Color(0xFF080D14)), 110f, 132f))
    drawPath(RearCar.diffuser, Color(0xFF15202E))
    listOf(67f, 89f, 111f).forEach { drawRect(Color(0xFF060A10), Offset(it, 119f), Size(2.2f, 13f)) }
    drawPath(
        RearCar.shoulder,
        Brush.horizontalGradient(
            0f to Color.Transparent, 0.22f to Color(0x66C8DCF0), 0.5f to Color(0x228FAAC4), 0.78f to Color(0x66C8DCF0), 1f to Color.Transparent,
            startX = 12f, endX = 168f,
        ),
    )
    drawPath(
        RearCar.glass,
        Brush.verticalGradient(0f to Color(0xFF060D17), 0.32f to Color(0xFF16293D), 0.68f to Color(0xFF0B1624), 1f to Color(0xFF050A12), startY = 0f, endY = 40f),
    )
    drawPath(RearCar.glare, Color(0x14DCEBFF))
    // Tavan kenarı ufkun ışığını alır.
    drawPath(RearCar.spoiler, Brush.horizontalGradient(listOf(Color(0xFF162333), Color(0xFF6B5A50), Color(0xFF14202E)), 35f, 145f))
    if (lights) {
        drawRoundRect(Color(0x40FF3B30), Offset(6f, 51f), Size(168f, 14f), CornerRadius(7f))
        drawRoundRect(Color(0xFFFF3B30), Offset(12f, 56f), Size(156f, 4.5f), CornerRadius(2.2f))
        drawRoundRect(Color(0xFFFFC1BA), Offset(18f, 57.4f), Size(144f, 1.6f), CornerRadius(1f))
    } else {
        drawRoundRect(Color(0xC7B82924), Offset(12f, 56f), Size(156f, 4.5f), CornerRadius(2.2f))
        drawRoundRect(Color(0x85F07B73), Offset(18f, 57.2f), Size(144f, 2f), CornerRadius(1f))
    }
    drawRoundRect(Color(0xFF080F18), Offset(60f, 83f), Size(60f, 21f), CornerRadius(4f))
}
