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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.R
import app.pano.launcher.Launch
import app.pano.launcher.Screen
import app.pano.launcher.assistant.rememberAssistantLauncher
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.ThemeTextSize
import app.pano.launcher.navigation.NavSession
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.navigation.SavedPlaces
import app.pano.launcher.system.QuickControls
import app.pano.launcher.system.SystemActions
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.vehicle.ClimateState
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState
import app.pano.launcher.vehicle.decimal
import app.pano.launcher.weather.WeatherHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Şafak: ekranı kaplayan sakin bir manzara, üstünde kutusuz büyük hız ve az sayıda koyu cam kart; altta tek
 * yüzen çubuk. Rota varken ya da harita düğmesine basılınca manzaranın yerini harita alır.
 * Göstergedeki eşi "Çift Kadran" (paketteki adı Cift). Zemin kendi çizimimiz (safak_zemin.webp).
 * Android 10'da canlı bulanıklık olmadığı için cam yalnızca yarı saydam; haritanın üstünde daha koyu.
 */

internal val DawnColumnWidth = 604.dp
/** Yüzen alt çubuğun kapladığı yer (çubuk + alttaki boşluk). */
internal val DawnBarHeight = 128.dp
internal val DawnPortraitBarHeight = 216.dp
internal val DawnHeaderHeight = 536.dp

private val Edge = 28.dp
private val Gap = 16.dp
private val CardHeight = 108.dp
private val Hairline = Color.White.copy(alpha = 0.12f)
private val Warn = Color(0xFFFF6B6B)

/** Rota yokken kullanıcının haritayı açması; süreç boyunca kalır. */
internal object DawnView {
    var map by mutableStateOf(false)
}

private fun NavSession?.needsMap() = this?.route != null

/** Yazı büyütülmüşse aralıklar daralır, birimler kısalır. */
@Composable
private fun largeText() = LocalStyle.current.textSize > ThemeTextSize.Normal

@Composable
private fun mapShown(): Boolean {
    val own by PanoNav.state.collectAsState()
    return DawnView.map || own.needsMap()
}

private fun Modifier.glass(onMap: Boolean, radius: Dp = 28.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return clip(shape).background(if (onMap) Color(0xE6090E20) else Color(0x940A0F1E)).border(1.dp, Hairline, shape)
}

@Composable
private fun Num(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Medium) {
    Text(
        text, color = color, fontSize = size, lineHeight = size, fontWeight = weight, letterSpacing = if (size.value > 100) (-6).sp else 0.sp,
        maxLines = 1, softWrap = false, modifier = modifier, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun Small(text: String, modifier: Modifier = Modifier, size: TextUnit = 22.sp) {
    Text(text, color = Color.White.copy(alpha = 0.82f), fontSize = size, lineHeight = size * 1.2f, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

// ───────────────────────── Zemin ─────────────────────────

/** Manzara ya da harita; ekranın tamamında, kartların ve alt çubuğun altında. */
@Composable
internal fun DawnBackdrop(endInset: Float, bottomInset: Float, modifier: Modifier) {
    val context = LocalContext.current
    val portrait = LocalPortrait.current
    val own by PanoNav.state.collectAsState()
    val v by VehicleHub.state.collectAsState()
    val preview = own?.phase == NavPhase.Preview && own.needsMap()
    // Harita çizilmese de arama ve kayıtlı yerler çalışsın.
    LaunchedEffect(Unit) { PanoNav.init(context); SavedPlaces.init(context) }
    val wallpaper = rememberWallpaper()
    Box(modifier.background(LocalPano.current.background)) {
        if (wallpaper != null) Image(wallpaper.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Image(
            painterResource(R.drawable.safak_zemin), contentDescription = null, contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0.4f, 0f), modifier = Modifier.fillMaxSize(),
        )
        // Yazıların arkası ve alt kenar biraz koyulaşır.
        Canvas(Modifier.fillMaxSize()) {
            if (wallpaper != null) {
                drawRect(Color(0xFF040818).copy(alpha = wallpaper.dim))
                // Şafak gökyüzünün üstü zaten koyu; başka görselde saatin arkası da koyulaşır.
                drawRect(Brush.verticalGradient(listOf(Color(0x80040818), Color(0x00040818)), endY = size.height * 0.28f))
            }
            wallpaper?.clock?.takeIf { it > 0f }?.let {
                val g = Color(0xFF040818)
                drawRect(Brush.radialGradient(
                    0f to g.copy(alpha = it), 0.45f to g.copy(alpha = it * 0.85f), 1f to Color.Transparent,
                    center = Offset(size.width, 0f), radius = size.minDimension * 0.6f,
                ))
            }
            wallpaper?.side?.takeIf { it > 0f }?.let {
                val g = Color(0xFF040818)
                if (portrait) drawRect(Brush.verticalGradient(0f to g.copy(alpha = it), 0.35f to g.copy(alpha = it), 0.5f to Color.Transparent))
                else drawRect(Brush.horizontalGradient(0f to g.copy(alpha = it), 0.45f to g.copy(alpha = it), 0.68f to Color.Transparent))
            }
            if (portrait) drawRect(Brush.verticalGradient(listOf(Color(0x80040818), Color(0x00040818)), endY = size.height * 0.45f))
            else drawRect(Brush.horizontalGradient(listOf(Color(0x80040818), Color(0x00040818)), endX = size.width * 0.55f))
            drawRect(Brush.verticalGradient(listOf(Color(0x00040818), Color(0x73040818)), startY = size.height * 0.7f))
        }
        AnimatedVisibility(mapShown(), enter = fadeIn(tween(450)), exit = fadeOut(tween(450)), modifier = Modifier.fillMaxSize()) {
            val barSpace = if (portrait) DawnPortraitBarHeight else DawnBarHeight
            ThemedMap(
                v, own.active(), endInset, bottomInset, Modifier.fillMaxSize(),
                startInset = if (portrait || preview) 0f else 0.34f,
                pressedStart = if (portrait) Edge else 950.dp,
                controlsBottom = barSpace + Gap + 24.dp + if (portrait) CardHeight + Gap else 0.dp, creditBottom = barSpace + 1.dp /* kartlarla çubuk arasındaki boşluk: kart açıkken de görünür */,
            ) {
                if (!preview) Canvas(Modifier.fillMaxSize()) {
                    val g = Color(0xFF050918)
                    if (portrait) drawRect(Brush.verticalGradient(0f to g, 0.24f to g.copy(alpha = 0.9f), 0.36f to Color.Transparent))
                    else {
                        drawRect(Brush.horizontalGradient(0f to g, 0.26f to g.copy(alpha = 0.92f), 0.46f to Color.Transparent))
                        drawRect(Brush.verticalGradient(listOf(g.copy(alpha = 0.85f), Color.Transparent), endY = 170.dp.toPx()), size = Size(size.width, 170.dp.toPx()))
                    }
                    val h = barSpace.toPx() * 1.3f
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, g.copy(alpha = 0.85f)), startY = size.height - h), Offset(0f, size.height - h), Size(size.width, h))
                }
            }
        }
    }
}

// ───────────────────────── Ana ekran ─────────────────────────

@Composable
internal fun DawnHome(cardOpen: Boolean, preview: Boolean, modifier: Modifier) {
    val onMap = mapShown()
    val v by VehicleHub.state.collectAsState()
    val driving by VehicleHub.isDriving.collectAsState()
    val own by PanoNav.state.collectAsState()
    val session = own.active()
    // Rota önizlenirken harita boş kalır: rotanın tamamı görünsün.
    if (preview) return
    if (LocalPortrait.current) {
        Column(modifier.padding(Edge, Edge, Edge, Gap)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                SearchPill(onMap, 330.dp)
                Spacer(Modifier.width(Gap))
                MapToggle(onMap, session)
                Spacer(Modifier.weight(1f))
                Clock(v, onMap)
            }
            SpeedBlock(v, driving, Modifier.padding(start = 12.dp, top = 24.dp))
            Facts(v, driving, twoRows = false, Modifier.padding(start = 16.dp, top = 24.dp))
            Notices(v, Modifier.padding(start = 12.dp, top = 18.dp))
            Spacer(Modifier.height(18.dp))
            RouteCard(session, Modifier.fillMaxWidth())
            RouteLanes(session, Modifier.padding(top = 12.dp))
            Spacer(Modifier.weight(1f))
            MusicCard(onMap, Modifier.fillMaxWidth())
        }
        return
    }
    Box(modifier) {
        Row(Modifier.padding(start = Edge, top = Edge)) {
            SearchPill(onMap, 400.dp)
            Spacer(Modifier.width(Gap))
            MapToggle(onMap, session)
        }
        Column(Modifier.align(Alignment.TopEnd).padding(top = Edge, end = Edge), horizontalAlignment = Alignment.End) {
            Clock(v, onMap)
            Spacer(Modifier.height(20.dp))
            RouteCard(session, Modifier.width(430.dp))
            RouteLanes(session, Modifier.padding(top = 12.dp))
        }
        val twoRows = onMap || cardOpen
        val tight = twoRows && largeText()
        Column(Modifier.padding(start = 40.dp, top = if (tight) 126.dp else 146.dp)) {
            SpeedBlock(v, driving, Modifier)
            Facts(v, driving, twoRows = twoRows, Modifier.padding(start = 8.dp, top = if (tight) 4.dp else 22.dp))
            Notices(v, Modifier.padding(start = 6.dp, top = if (tight) 12.dp else 20.dp), narrow = cardOpen)
        }
        Row(Modifier.align(Alignment.BottomStart).padding(start = Edge, bottom = Gap), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            MusicCard(onMap, Modifier.width(if (cardOpen) 560.dp else 640.dp))
            // Açık kartın altından kenarı görünmesin.
            if (!cardOpen) PhoneCard(onMap, Modifier.width(300.dp))
        }
    }
}

@Composable
private fun SearchPill(onMap: Boolean, width: Dp) {
    Row(
        Modifier.width(width).height(88.dp).glass(onMap)
            .clickable(role = Role.Button) { if (AppSheet.nav) AppSheet.close() else AppSheet.openNav() }.padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PanoIcons.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
        Text("Nereye?", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = 20.dp))
    }
}

/** Manzara ↔ harita; rota sürerken harita zaten açık, düğme çizilmez. */
@Composable
private fun MapToggle(onMap: Boolean, session: NavSession?) {
    if (session != null) return
    Box(
        Modifier.size(88.dp).glass(onMap).background(if (DawnView.map) Color.White.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(role = Role.Button) { DawnView.map = !DawnView.map }
            .semantics { contentDescription = if (DawnView.map) "Haritayı kapat" else "Haritayı aç" },
        contentAlignment = Alignment.Center,
    ) { Icon(PanoIcons.Map, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp)) }
}

/** Saat ve hava; dokununca hızlı ayarlar. */
@Composable
private fun Clock(v: VehicleState, onMap: Boolean) {
    val weather by WeatherHub.state.collectAsState()
    val air = listOfNotNull(outsideTemp(v)?.let { "$it°" }, weather?.description).joinToString(" · ")
    Column(
        // Haritada sokak adları yazının arkasına girmesin: orada cam zemin var.
        Modifier.heightIn(min = 88.dp).then(if (onMap) Modifier.glass(true) else Modifier.clip(RoundedCornerShape(20.dp)))
            .clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { toggleQuick() }.padding(start = 24.dp, end = if (onMap) 24.dp else 6.dp, top = 10.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center,
    ) {
        Num(clockText(), 46.sp, Color.White)
        if (air.isNotEmpty()) Small(air, Modifier.padding(top = 4.dp), 24.sp)
    }
}

@Composable
private fun SpeedBlock(v: VehicleState, driving: Boolean, modifier: Modifier) {
    val main = mainReadout(v, driving)
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Num(
            main.text ?: "–", 172.sp, when { main.text == null -> Color.White.copy(alpha = 0.5f); main.over -> Warn; else -> Color.White },
            weight = FontWeight.Light,
        )
        Column(Modifier.padding(start = 18.dp, bottom = 26.dp)) {
            // Şarjda vites zaten P; yerinde yüzde işareti durur.
            if (main.charging) Num("%", 40.sp, Color.White, Modifier.padding(bottom = 8.dp))
            else shownGear(v, driving)?.let { Num(it.name, 36.sp, activeColor(), Modifier.padding(bottom = 10.dp), FontWeight.SemiBold) }
            Text(
                main.title ?: main.unit, color = if (main.charging) Accent.Green else Color.White.copy(alpha = 0.82f),
                fontSize = 28.sp, lineHeight = 32.sp, maxLines = 2,
            )
        }
        main.limit?.let { SpeedLimitSign(it, 84.dp, Modifier.padding(start = 28.dp, bottom = 30.dp)) }
    }
}

private class Fact(val title: String, val value: String, val unit: String, val color: Color = Color.White)

/** Batarya, menzil, güç, tüketim. Bilinmeyen çizilmez. */
@Composable
private fun Facts(v: VehicleState, driving: Boolean, twoRows: Boolean, modifier: Modifier) {
    val charge = v.charge?.takeIf { it.isActive && !driving }
    val battery = v.batteryPercent
    val large = largeText()
    val list = listOfNotNull(
        // Şarjda yüzde yukarıda büyük yazar.
        battery?.takeIf { charge == null }?.let { Fact("Batarya", it.toString(), "%", if (it <= 15) Warn else Color.White) },
        v.rangeKm?.let { Fact("Menzil", it.toString(), "km") },
        charge?.remainingMin?.takeIf { it > 0 && charge.finished != true }?.let { Fact("Kalan süre", durationText(it), "") },
        v.powerKw?.let { Fact("Anlık güç", "${if (it < 0) "−" else ""}${kotlin.math.abs(it)}", "kW", if (it < 0) Accent.Green else Color.White) },
        v.shownConsumption?.let { Fact("Ortalama", decimal(it.kwh100), if (large) "kWh/100" else "kWh/100 km") },
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (large) 10.dp else 20.dp)) {
        list.chunked(if (twoRows) 2 else 4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (twoRows) 0.dp else if (large) 32.dp else 44.dp)) {
                row.forEach { f ->
                    Column(if (twoRows) Modifier.width(if (f === row.first()) (if (large) 232.dp else 200.dp) else 330.dp) else Modifier) {
                        Small(f.title)
                        Row(Modifier.padding(top = 6.dp)) {
                            Num(f.value, 42.sp, f.color, Modifier.alignByBaseline())
                            Text(
                                f.unit, color = Color.White.copy(alpha = 0.82f), fontSize = 23.sp, maxLines = 1, softWrap = false,
                                modifier = Modifier.alignByBaseline().padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Önizleme uyarısı ve araç uyarıları (lastik, açık kapı / cam). */
@Composable
private fun Notices(v: VehicleState, modifier: Modifier, narrow: Boolean = false) {
    if (!v.isPreview && v.warnings.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (v.isPreview) Text(
            "Önizleme · araç bağlı değil", color = Color.White, fontSize = 18.sp, maxLines = 1,
            modifier = Modifier.glass(true, 14.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        )
        // Manzaranın üstünde okunsun diye uyarıların altında koyu zemin var.
        val shown = if (narrow) 1 else 2 // kart açıkken sütun dar
        v.warnings.take(shown).forEach { WarningChip(it, Modifier.clip(CircleShape).background(Color(0xE6090E20))) }
        if (v.warnings.size > shown) Text("+${v.warnings.size - shown}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** Sıradaki dönüş (Pano, Maps, Yandex, Waze); rota yoksa çizilmez. */
@Composable
private fun RouteCard(session: NavSession?, modifier: Modifier) {
    val r = rememberRouteBrief(session)
    if (session == null && r.headline == null && r.bitmap == null) return
    Column(modifier.glass(true).clickable(role = Role.Button, onClickLabel = "Navigasyon", onClick = r.onOpen)) {
        Row(Modifier.padding(start = 24.dp, end = 8.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (r.bitmap != null) Image(r.bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(76.dp))
            else Icon(r.icon ?: PanoIcons.Navigation, contentDescription = null, tint = activeColor(), modifier = Modifier.size(76.dp))
            Column(Modifier.weight(1f).padding(start = 20.dp)) {
                if (r.headline != null) Num(r.headline, 44.sp, Color.White, weight = FontWeight.SemiBold)
                Text(r.title, color = Color.White.copy(alpha = 0.85f), fontSize = 23.sp, lineHeight = 28.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
            if (r.onStop != null) RoundIconButton(PanoIcons.Close, "Rotayı bitir", r.onStop, Color.Transparent, Color.White, size = 72.dp, iconSize = 30.dp)
        }
        if (r.trip != null) {
            Box(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(1.dp).background(Hairline))
            Small(r.trip, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 20.dp, vertical = 14.dp), 24.sp)
        }
    }
}

@Composable
private fun MusicCard(onMap: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val now by MediaHub.state.collectAsState()
    val p = now
    val progress by trackProgress(p)
    Row(
        modifier.height(CardHeight).trackSwipe().glass(onMap).clickable(role = Role.Button, onClickLabel = "Şimdi çalıyor") { openMusic(context) }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val art = p?.art
        if (art != null) Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(80.dp).clip(RoundedCornerShape(16.dp)))
        else Box(Modifier.size(80.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(PanoIcons.Music, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
        }
        Column(Modifier.weight(1f).padding(start = 18.dp, end = 8.dp)) {
            Text(
                p?.displayTitle ?: "Çalan bir şey yok", color = Color.White, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val sub = if (p == null) "Müziği açmak için dokun" else p.displaySubtitle
            if (sub.isNotBlank()) Small(sub, Modifier.padding(top = 2.dp))
        }
        if (p != null) {
            val unit = if (p.radio != null) " istasyon" else ""
            RoundIconButton(PanoIcons.Previous, "Önceki$unit", { MediaHub.previous() }, Color.Transparent, Color.White, size = 72.dp, iconSize = 38.dp)
            // Oynat düğmesinin çevresinde parçanın ilerlemesi.
            Box(contentAlignment = Alignment.Center) {
                if (p.durationMs > 0) Canvas(Modifier.size(72.dp)) {
                    val w = 4.dp.toPx()
                    val s = Size(size.width - w, size.height - w)
                    drawArc(Color.White.copy(alpha = 0.22f), 0f, 360f, false, Offset(w / 2, w / 2), s, style = Stroke(w))
                    drawArc(Color.White, -90f, 360f * progress, false, Offset(w / 2, w / 2), s, style = Stroke(w, cap = StrokeCap.Round))
                }
                RoundIconButton(if (p.isPlaying) PanoIcons.Pause else PanoIcons.Play, if (p.isPlaying) "Duraklat" else "Çal", { MediaHub.playPause() }, Color.Transparent, Color.White, size = 72.dp, iconSize = 34.dp)
            }
            RoundIconButton(PanoIcons.Next, "Sonraki$unit", { MediaHub.next() }, Color.Transparent, Color.White, size = 72.dp, iconSize = 38.dp)
        }
    }
}

/** Bağlı telefon; dokununca telefon kartı. */
@Composable
private fun PhoneCard(onMap: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val phone by produceState<String?>(null) {
        while (true) { value = withContext(Dispatchers.IO) { QuickControls.bluetooth(context)?.connected }; delay(5_000) }
    }
    Row(
        modifier.height(CardHeight).glass(onMap).clickable(role = Role.Button) { if (AppSheet.phone) AppSheet.close() else AppSheet.openPhone() }.padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PanoIcons.Phone, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
        Column(Modifier.padding(start = 20.dp)) {
            Text(phone ?: "Telefon", color = Color.White, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Small(if (phone != null) "Bağlı" else "Bağlı değil", Modifier.padding(top = 2.dp))
        }
    }
}

// ───────────────────────── Alt çubuk ─────────────────────────

@Composable
internal fun DawnBar(
    climate: ClimateState, screen: Screen, panel: UfukPanel?, volume: UfukVolume, locked: Boolean, onNavigate: (Screen) -> Unit, modifier: Modifier,
) {
    val context = LocalContext.current
    val v by VehicleHub.state.collectAsState()
    val onMap = mapShown()
    fun toggle(target: Screen) = onNavigate(if (screen == target) Screen.Home else target)
    val byd = androidx.compose.runtime.remember { Launch.hasCarSettings(context) }

    val temp: @Composable () -> Unit = {
        BarTemp(
            if (climate.dualZone) "Sürücü" else "Kabin", climate.driver, climate.step, climate.isOff,
            onDown = { climate.changeDriver(-0.5f) }, onUp = { climate.changeDriver(0.5f) }, onOpen = { toggle(Screen.Climate) },
        )
    }
    val fan: @Composable () -> Unit = {
        Row(
            Modifier.height(80.dp).clip(RoundedCornerShape(24.dp)).background(if (panel == UfukPanel.Climate) Color.White.copy(alpha = 0.17f) else Color.Transparent)
                .clickable(role = Role.Button) { toggle(Screen.Climate) }.padding(horizontal = 16.dp)
                .semantics(mergeDescendants = true) { contentDescription = if (climate.isOff) "Klima kapalı" else "Klima, fan ${climate.fan}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(PanoIcons.Fan, contentDescription = null, tint = if (climate.isOff) Color.White.copy(alpha = 0.5f) else Color.White, modifier = Modifier.size(38.dp))
            if (!climate.isOff) Num(climate.fan.toString(), 28.sp, Color.White, Modifier.padding(start = 12.dp))
        }
    }
    val keys: @Composable () -> Unit = {
        DawnKey(PanoIcons.Home, "Ana ekran", panel == null) { AppSheet.close(); onNavigate(Screen.Home) }
        DawnKey(PanoIcons.Apps, "Uygulamalar", panel == UfukPanel.Apps, locked) { toggle(Screen.Apps) }
        DawnKey(PanoIcons.Phone, "Telefon", panel == UfukPanel.Phone) { if (AppSheet.phone) AppSheet.close() else AppSheet.openPhone() }
        DawnKey(PanoIcons.Sliders, "Ayarlar", panel == UfukPanel.Settings, locked) { toggle(Screen.Settings) }
        if (byd) {
            DawnKey(PanoIcons.Car, "Araç ayarları") { Launch.carSettings(context) }
            DawnKey(PanoIcons.Rotate, "Ekranı döndür") { SystemActions.rotate(context) }
        }
    }
    val line: @Composable () -> Unit = { Box(Modifier.width(1.dp).height(52.dp).background(Color.White.copy(alpha = 0.18f))) }
    val launch = rememberAssistantLauncher { onNavigate(Screen.Settings) }

    if (LocalPortrait.current) {
        Column(modifier.padding(start = Edge, end = Edge, bottom = Edge).glass(onMap).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f), Arrangement.SpaceBetween, Alignment.CenterVertically) { temp(); fan(); VolumeControl(volume) }
            Row(Modifier.fillMaxWidth().weight(1f), Arrangement.SpaceEvenly, Alignment.CenterVertically) { keys(); AssistantOrb(launch) }
        }
        return
    }
    Row(
        modifier.padding(start = Edge, end = Edge, bottom = Edge).glass(onMap).padding(horizontal = 12.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        temp()
        line()
        fan()
        line()
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { keys() }
        line()
        VolumeControl(volume)
        line()
        v.driveMode?.let {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { toggleQuick() }.padding(8.dp)) {
                Small("Sürüş modu", size = 18.sp)
                Text(it.label, color = Color.White, fontSize = 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        AssistantOrb(launch)
    }
}

@Composable
private fun DawnKey(icon: ImageVector, label: String, active: Boolean = false, dimmed: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(80.dp).clip(RoundedCornerShape(26.dp)).background(if (active) Color.White.copy(alpha = 0.17f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = if (dimmed) 0.4f else 1f), modifier = Modifier.size(40.dp)) }
}

/** Pano Asistan'ı başlatan / kapatan ışık küresi. */
@Composable
private fun AssistantOrb(onClick: () -> Unit) {
    Box(
        Modifier.size(80.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Pano Asistan" }
            .drawBehind {
                val r = 29.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(Color(0x996E8CFF), Color.Transparent), center, r * 1.36f), r * 1.36f)
                drawCircle(
                    Brush.radialGradient(
                        0f to Color(0xFFCFE0FF), 0.42f to Color(0xFF5B8CFF), 0.78f to Color(0xFF6E3BE0), 1f to Color(0xFF2A145E),
                        center = center - Offset(r * 0.3f, r * 0.4f), radius = r * 1.75f,
                    ),
                    r,
                )
            },
    )
}
