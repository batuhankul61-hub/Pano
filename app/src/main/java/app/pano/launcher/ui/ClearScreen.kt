package app.pano.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.Screen
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.NavSession
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.vehicle.ClimateState
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState
import app.pano.launcher.vehicle.decimal
import app.pano.launcher.weather.WeatherHub

/*
 * Sade: siyah zemin, ince rakam, kutu yok (Batuhan'ın üç alternatif arasından seçtiği tasarım, 30.12.2026). Solda saat,
 * kalan menzil ve çalan parça; sağda sola doğru zemine karışan harita ve üstünde arama; altta adı yazılı altı düğme.
 * Bu ekranda şarj barı yok: batarya sürücü göstergesinin altındadır. Kayıtlı tema seçimi bozulmasın diye enum adı Clear.
 */

/** Sol sütunun eni; kartlar onun sağından açılır. */
internal val ClearColumnWidth = 600.dp
internal val ClearBarHeight = 168.dp

private val Side = 60.dp
/** Azalan şarj ve hız aşımı; iki zeminde de seçilen kırmızılar. */
private val WarnDark = Color(0xFFFF5A4D)
private val WarnLight = Color(0xFFC40012)

@Composable private fun warn() = if (LocalPano.current.isDark) WarnDark else WarnLight

/** Büyük ince rakam. */
@Composable
private fun Big(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontSize = size, lineHeight = size, fontWeight = FontWeight.Light, letterSpacing = (-size.value * 0.02f).sp,
        maxLines = 1, softWrap = false, modifier = modifier, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier, size: TextUnit = 36.sp, color: Color = LocalPano.current.secondary, lines: Int = 1) {
    Text(text, color = color, fontSize = size, lineHeight = size * 1.25f, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
internal fun ClearHome(endInset: Float, bottomInset: Float, onHeaderHeight: (Int) -> Unit, modifier: Modifier) {
    val c = LocalPano.current
    val own by PanoNav.state.collectAsState()
    val session = own.active()
    val preview = own?.phase == NavPhase.Preview && own?.route != null
    val v by VehicleHub.state.collectAsState()
    val driving by VehicleHub.isDriving.collectAsState()
    // Rota önizlenirken haritanın üstü boşalır: rotanın tamamı görünsün.
    val framed = !preview && endInset == 0f && bottomInset == 0f

    if (LocalPortrait.current) {
        Column(modifier.background(c.background)) {
            Row(
                Modifier.fillMaxWidth().onSizeChanged { onHeaderHeight(it.height) }.padding(start = 48.dp, end = 48.dp, top = 40.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(40.dp),
            ) {
                TopBlock(v, driving, Modifier.weight(1f))
                RangeBlock(v, driving, Modifier.weight(1f))
            }
            ClearMap(v, session, framed, endInset, bottomInset, faded = false, Modifier.weight(1f).fillMaxWidth())
            MusicBlock(Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 20.dp))
        }
        return
    }
    Row(modifier.background(c.background)) {
        Column(Modifier.width(ClearColumnWidth).fillMaxHeight().padding(start = Side, top = 28.dp, bottom = 16.dp)) {
            TopBlock(v, driving, Modifier.fillMaxWidth())
            Spacer(Modifier.weight(1f))
            RangeBlock(v, driving, Modifier.fillMaxWidth())
            Spacer(Modifier.weight(1f))
            MusicBlock(Modifier.fillMaxWidth().padding(end = 28.dp), line = true)
        }
        ClearMap(v, session, framed, endInset, bottomInset, faded = true, Modifier.weight(1f).fillMaxHeight())
    }
}

// ───────────────────────── Sol sütun ─────────────────────────

/** Dururken saat, sürüşte hız (saat alt satıra iner). Saate dokununca hızlı ayarlar açılır. */
@Composable
private fun TopBlock(v: VehicleState, driving: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    val weather by WeatherHub.state.collectAsState()
    val air = listOfNotNull(outsideTemp(v)?.let { "$it°" }, weather?.description).joinToString(" · ")
    val clock = clockText()
    Column(modifier.clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { toggleQuick() }) {
        if (driving) {
            val main = mainReadout(v, true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Big(main.text ?: "–", 140.sp, when { main.text == null -> c.tertiary; main.over -> warn(); else -> c.text }, Modifier.alignByBaseline())
                Label("km/sa", Modifier.alignByBaseline().padding(start = 14.dp), size = 38.sp)
                Spacer(Modifier.width(24.dp))
                main.limit?.let { SpeedLimitSign(it, 84.dp) }
            }
            Label(listOfNotNull(shownGear(v, true)?.name, clock, air.ifEmpty { null }).joinToString(" · "), Modifier.padding(top = 8.dp), size = 36.sp, lines = 2)
        } else {
            Big(clock, 140.sp, c.text)
            if (air.isNotEmpty()) Label(air, Modifier.padding(top = 8.dp), size = 40.sp)
        }
    }
}

/** Kalan menzil, altında anlık güç ve ortalama tüketim. Park hâlinde şarj olurken üst satır şarjın durumunu söyler. */
@Composable
private fun RangeBlock(v: VehicleState, driving: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    val charge = v.charge?.takeIf { it.isActive && !driving }
    val low = (v.batteryPercent ?: 100) <= 15
    Column(modifier) {
        // Önizlemedeki menzil örnek değerdir; etiket bunu söyler.
        val title = if (charge != null) mainReadout(v, false).title ?: "Kablo takılı" else "Kalan menzil"
        Label(if (v.isPreview) "$title · Önizleme" else title)
        Row(Modifier.padding(top = 4.dp)) {
            Big(v.rangeKm?.toString() ?: "–", 112.sp, when { v.rangeKm == null -> c.tertiary; low -> warn(); else -> c.text }, Modifier.alignByBaseline())
            Label("km", Modifier.alignByBaseline().padding(start = 12.dp), size = 42.sp)
        }
        val energy = (
            if (charge != null) listOf(
                v.batteryPercent?.let { "%$it" }, charge.remainingMin?.takeIf { it > 0 && charge.finished != true }?.let { "${durationText(it)} kaldı" },
            ) else listOf(powerText(v.powerKw), v.shownConsumption?.let { "${decimal(it.kwh100)} kWh/100" })
            ).filterNotNull().joinToString(" · ")
        if (energy.isNotEmpty()) Label(energy, Modifier.padding(top = 8.dp))
    }
}

/** Çalan parça; yalnızca bir şey açıkken. */
@Composable
private fun MusicBlock(modifier: Modifier, line: Boolean = false) {
    val c = LocalPano.current
    val context = LocalContext.current
    val p = MediaHub.state.collectAsState().value ?: return
    Column(modifier) {
        if (line) Box(Modifier.fillMaxWidth().height(1.5.dp).background(c.hairline))
        Column(
            Modifier.fillMaxWidth().trackSwipe().clickable(role = Role.Button, onClickLabel = "Şimdi çalıyor") { openMusic(context) }
                .padding(top = if (line) 26.dp else 0.dp),
        ) {
            Text(p.displayTitle, color = c.text, fontSize = 38.sp, lineHeight = 46.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.displaySubtitle.isNotBlank()) Label(p.displaySubtitle, size = 32.sp)
        }
        // Simgeler yazıyla aynı hizadan başlar: ilk düğmenin dokunma payı sola taşar.
        Row(Modifier.padding(top = 6.dp).offset(x = (-20).dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            RoundIconButton(PanoIcons.Previous, if (p.radio != null) "Önceki istasyon" else "Önceki", { MediaHub.previous() }, Color.Transparent, c.text, size = 88.dp, iconSize = 50.dp)
            RoundIconButton(if (p.isPlaying) PanoIcons.Pause else PanoIcons.Play, if (p.isPlaying) "Duraklat" else "Çal", { MediaHub.playPause() }, Color.Transparent, c.text, size = 88.dp, iconSize = 56.dp)
            RoundIconButton(PanoIcons.Next, if (p.radio != null) "Sonraki istasyon" else "Sonraki", { MediaHub.next() }, Color.Transparent, c.text, size = 88.dp, iconSize = 50.dp)
        }
    }
}

// ───────────────────────── Harita ─────────────────────────

@Composable
private fun ClearMap(v: VehicleState, session: NavSession?, framed: Boolean, endInset: Float, bottomInset: Float, faded: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    Box(modifier) {
        ThemedMap(v, session, endInset, bottomInset, Modifier.fillMaxSize(), pressedStart = 24.dp, controlsBottom = 32.dp, dark = c.isDark, tilted = false) {
            if (faded) Box(Modifier.width(170.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(c.background, c.background.copy(alpha = 0f)))))
        }
        AnimatedVisibility(framed, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Column(Modifier.fillMaxWidth().padding(start = if (faded) 72.dp else 40.dp, end = 40.dp, top = 36.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RouteBlock(session)
                RouteLanes(session, Modifier)
                // Lastik, açık kapı / cam: her biri tek satır.
                WarningChips(v.warnings)
            }
        }
    }
}

/** Arama kutusu; yönlendirmede sıradaki dönüş. */
@Composable
private fun RouteBlock(session: NavSession?) {
    val c = LocalPano.current
    val r = rememberRouteBrief(session)
    val turn = r.headline != null
    Row(
        Modifier.fillMaxWidth().height(if (turn) 176.dp else 108.dp).clip(RoundedCornerShape(48.dp)).background(c.glass)
            .clickable(role = Role.Button, onClickLabel = "Navigasyon", onClick = r.onOpen).padding(start = 40.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val size = if (turn) 84.dp else 44.dp
        if (r.bitmap != null) Image(r.bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(size))
        else Icon(r.icon ?: PanoIcons.Navigation, contentDescription = null, tint = if (turn) c.text else c.secondary, modifier = Modifier.size(size))
        Column(Modifier.weight(1f).padding(start = 22.dp)) {
            if (r.headline != null) Text(r.headline, color = c.text, fontSize = 52.sp, lineHeight = 58.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Label(r.title, size = 34.sp, color = if (turn) c.secondary else c.text)
            if (r.trip != null) Label(r.trip, size = 28.sp)
        }
        if (r.onStop != null) RoundIconButton(PanoIcons.Close, "Rotayı bitir", r.onStop, c.raised, c.text, size = 84.dp, iconSize = 36.dp)
    }
}

// ───────────────────────── Alt çubuk ─────────────────────────

/** İnce çizginin altında adı yazılı altı düğme. */
@Composable
internal fun ClearBar(climate: ClimateState, screen: Screen, panel: UfukPanel?, locked: Boolean, onNavigate: (Screen) -> Unit, modifier: Modifier) {
    val c = LocalPano.current
    val context = LocalContext.current
    fun toggle(target: Screen) = onNavigate(if (screen == target) Screen.Home else target)
    Column(modifier.background(c.bar ?: c.background)) {
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(c.hairline))
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClearKey(PanoIcons.Map, "Harita", panel == UfukPanel.Nav) { if (AppSheet.nav) AppSheet.close() else AppSheet.openNav() }
            ClearKey(PanoIcons.Music, "Müzik", panel == UfukPanel.Music) { openMusic(context) }
            ClearKey(PanoIcons.Phone, "Telefon", panel == UfukPanel.Phone) { if (AppSheet.phone) AppSheet.close() else AppSheet.openPhone() }
            ClearKey(PanoIcons.Fan, if (climate.isOff) "Klima" else "Klima ${barTempText(climate.driver, climate.step)}", panel == UfukPanel.Climate) { toggle(Screen.Climate) }
            ClearKey(PanoIcons.Apps, "Uygulamalar", panel == UfukPanel.Apps, dimmed = locked) { toggle(Screen.Apps) }
            ClearKey(PanoIcons.Sliders, "Ayarlar", panel == UfukPanel.Settings, dimmed = locked) { toggle(Screen.Settings) }
        }
    }
}

@Composable
private fun RowScope.ClearKey(icon: ImageVector, label: String, active: Boolean, dimmed: Boolean = false, onClick: () -> Unit) {
    val c = LocalPano.current
    val fg = if (dimmed) c.tertiary else c.text
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(if (active) c.raised else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(58.dp))
        Text(
            label, color = fg, fontSize = if (LocalPortrait.current) 24.sp else 31.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
            modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics {},
        )
    }
}
