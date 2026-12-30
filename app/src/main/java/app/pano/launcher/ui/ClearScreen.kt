package app.pano.launcher.ui

import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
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
import app.pano.launcher.Launch
import app.pano.launcher.Screen
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.NavSession
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.ui.theme.onActiveColor
import app.pano.launcher.vehicle.ChargeState
import app.pano.launcher.vehicle.ClimateState
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState
import app.pano.launcher.vehicle.decimal

/*
 * Okunaklı (tasarım: Gemini): tek amacı kolay kullanım ve okunabilirlik. İnce çizgi, süs ve küçük yazı yok;
 * kalan km en büyük bilgi, düğmelerin hepsinin adı yazılı, en altta boydan boya şarj barı. Gündüzü siyah-beyaz
 * ve lacivert, gecesi siyah-beyaz ve sarı. Bu ekranda 24 birimden küçük bilgi yazısı kullanma (harita atfı hariç).
 */

/** Sol sütunun eni; kartlar onun sağından açılır. */
internal val ClearColumnWidth = 640.dp
internal val ClearBarHeight = 132.dp
internal val ClearPortraitBarHeight = 252.dp
internal val ClearChargeHeight = 60.dp
/** Açılan ortak kartlarda yazı büyütmesi. */
internal const val ClearCardText = 1.2f

private val Gap = 14.dp
private val Block = RoundedCornerShape(24.dp)
/** Azalan şarj ve hız aşımı; iki zeminde de seçilen kırmızılar. */
private val WarnDark = Color(0xFFFF5A4D)
private val WarnLight = Color(0xFFC40012)
/** Hafif uyarı (açık cam, yavaş hava kaçağı); üstüne siyah yazılır. */
private val Minor = Color(0xFFFF9F0A)
/** Şarj ve geri kazanım. */
private val GoodDark = Color(0xFF3DDC68)
private val GoodLight = Color(0xFF007A2B)

@Composable private fun warn() = if (LocalPano.current.isDark) WarnDark else WarnLight
@Composable private fun good() = if (LocalPano.current.isDark) GoodDark else GoodLight

@Composable
private fun Modifier.block(): Modifier {
    val c = LocalPano.current
    return clip(Block).background(c.card).border(3.dp, c.hairline, Block)
}

@Composable
private fun Big(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold, letterSpacing = (-size.value * 0.03f).sp,
        maxLines = 1, softWrap = false, modifier = modifier, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier, size: TextUnit = 26.sp, color: Color = LocalPano.current.secondary) {
    Text(text, color = color, fontSize = size, lineHeight = size * 1.2f, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = modifier)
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
            Column(
                Modifier.fillMaxWidth().onSizeChanged { onHeaderHeight(it.height) }.padding(Gap),
                verticalArrangement = Arrangement.spacedBy(Gap),
            ) {
                Row(Modifier.fillMaxWidth().height(230.dp), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    RangeBlock(v, Modifier.weight(1f).fillMaxHeight())
                    SpeedBlock(v, driving, Modifier.weight(0.85f).fillMaxHeight(), narrow = true)
                }
                EnergyTiles(v, Modifier.fillMaxWidth().height(136.dp))
            }
            ClearMap(v, session, framed, endInset, bottomInset, Modifier.weight(1f).fillMaxWidth())
        }
        return
    }
    Row(modifier.background(c.background)) {
        Column(Modifier.width(ClearColumnWidth).fillMaxHeight().padding(Gap), verticalArrangement = Arrangement.spacedBy(Gap)) {
            RangeBlock(v, Modifier.fillMaxWidth().weight(1f))
            SpeedBlock(v, driving, Modifier.fillMaxWidth().weight(0.92f))
            EnergyTiles(v, Modifier.fillMaxWidth().height(144.dp))
        }
        ClearMap(v, session, framed, endInset, bottomInset, Modifier.weight(1f).fillMaxHeight())
    }
}

// ───────────────────────── Bilgi blokları ─────────────────────────

/** Kalan km: ekranın en büyük bilgisi. */
@Composable
private fun RangeBlock(v: VehicleState, modifier: Modifier) {
    val c = LocalPano.current
    val low = (v.batteryPercent ?: 100) <= 15
    Column(modifier.block().padding(horizontal = 28.dp, vertical = 14.dp), verticalArrangement = Arrangement.Center) {
        // Önizlemedeki menzil örnek değerdir; etiket bunu söyler.
        Label(if (v.isPreview) "KALAN · Önizleme" else "KALAN", size = 32.sp)
        Row {
            Big(
                v.rangeKm?.toString() ?: "–", if (LocalPortrait.current) 140.sp else 172.sp,
                when { v.rangeKm == null -> c.tertiary; low -> warn(); else -> c.text }, Modifier.alignByBaseline(),
            )
            Big("km", 64.sp, c.text, Modifier.alignByBaseline().padding(start = 14.dp))
        }
    }
}

/** Hız ve vites; park hâlinde şarj olurken yerini şarj gücü ve kalan süre alır (yüzde en alttaki barda). */
@Composable
private fun SpeedBlock(v: VehicleState, driving: Boolean, modifier: Modifier, narrow: Boolean = false) {
    val c = LocalPano.current
    val charge = v.charge?.takeIf { it.isActive && !driving }
    if (charge != null) {
        Column(modifier.block().padding(horizontal = 28.dp, vertical = 14.dp), verticalArrangement = Arrangement.Center) {
            Label(chargeTitle(charge), size = 32.sp, color = if (charge.flowing) good() else c.text)
            Big(charge.powerKw?.takeIf { charge.flowing }?.let { "${decimal(it)} kW" } ?: "–", if (narrow) 64.sp else 92.sp, c.text, Modifier.padding(top = 6.dp))
            charge.remainingMin?.takeIf { charge.flowing && it > 0 }?.let {
                Label("${durationText(it)} kaldı", Modifier.padding(top = 6.dp), size = if (narrow) 26.sp else 34.sp, color = c.text)
            }
        }
        return
    }
    val main = mainReadout(v, driving)
    val gear = shownGear(v, driving)
    Row(modifier.block().padding(horizontal = 28.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Big(main.text ?: "–", if (narrow) 104.sp else 150.sp, when { main.text == null -> c.tertiary; main.over -> warn(); else -> c.text })
            Label("km/sa", size = 32.sp, color = c.text)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            main.limit?.let { SpeedLimitSign(it, if (narrow) 80.dp else 100.dp) }
            if (gear != null) Box(
                Modifier.size(if (narrow) 84.dp else 100.dp).clip(RoundedCornerShape(20.dp)).background(activeColor())
                    .semantics(mergeDescendants = true) { contentDescription = "Vites ${gear.name}" },
                contentAlignment = Alignment.Center,
            ) { Big(gear.name, if (narrow) 56.sp else 68.sp, onActiveColor(), Modifier.clearAndSetSemantics {}) }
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

/** Anlık güç, ortalama tüketim, dış sıcaklık. Bilinmeyen "–". */
@Composable
private fun EnergyTiles(v: VehicleState, modifier: Modifier) {
    val outside = outsideTemp(v)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Gap)) {
        val kw = v.powerKw
        Tile("Anlık", kw?.let { "${if (it < 0) "−" else ""}${Math.abs(it)}" }, "kW", if (kw != null && kw < 0) good() else null)
        Tile("Ortalama", v.shownConsumption?.let { decimal(it.kwh100) }, "kWh/100")
        Tile("Dışarı", outside?.let { "$it°" }, null)
    }
}

@Composable
private fun RowScope.Tile(label: String, value: String?, unit: String?, tone: Color? = null) {
    val c = LocalPano.current
    Column(
        Modifier.weight(1f).fillMaxHeight().block().semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Label(label)
        Big(value ?: "–", 54.sp, if (value == null) c.tertiary else tone ?: c.text, Modifier.padding(top = 2.dp))
        if (unit != null) Label(unit, size = 24.sp)
    }
}

// ───────────────────────── Harita ─────────────────────────

@Composable
private fun ClearMap(v: VehicleState, session: NavSession?, framed: Boolean, endInset: Float, bottomInset: Float, modifier: Modifier) {
    Box(modifier) {
        ThemedMap(v, session, endInset, bottomInset, Modifier.fillMaxSize(), pressedStart = Gap, controlsBottom = 32.dp, dark = LocalPano.current.isDark, tilted = false)
        AnimatedVisibility(framed, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Column(Modifier.fillMaxWidth().padding(Gap), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().height(136.dp), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    RouteBlock(session, Modifier.weight(1f).fillMaxHeight())
                    Box(
                        Modifier.width(214.dp).fillMaxHeight().block().clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { toggleQuick() },
                        contentAlignment = Alignment.Center,
                    ) { Big(clockText(), 64.sp, LocalPano.current.text) }
                }
                RouteLanes(session, Modifier)
                // Lastik, açık kapı / cam: her biri tek satır, büyük yazı; camlar turuncu.
                val warnings = v.warnings
                warnings.take(2).forEachIndexed { i, item ->
                    val more = if (i == 1 && warnings.size > 2) "  +${warnings.size - 2}" else ""
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (item.major) warn() else Minor).padding(horizontal = 22.dp, vertical = 10.dp)) {
                        Label(item.label + more, size = 30.sp, color = if (LocalPano.current.isDark || !item.major) Color.Black else Color.White)
                    }
                }
            }
        }
        if (framed) MusicBlock(Modifier.align(Alignment.BottomStart).padding(start = Gap, end = 120.dp, bottom = 32.dp))
    }
}

/** Sıradaki dönüş; rota yoksa arama. */
@Composable
private fun RouteBlock(session: NavSession?, modifier: Modifier) {
    val c = LocalPano.current
    val r = rememberRouteBrief(session)
    Row(
        modifier.block().clickable(role = Role.Button, onClickLabel = "Navigasyon", onClick = r.onOpen).padding(start = 22.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val size = if (r.headline != null) 92.dp else 52.dp
        if (r.bitmap != null) Image(r.bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(size))
        else Icon(r.icon ?: PanoIcons.Navigation, contentDescription = null, tint = activeColor(), modifier = Modifier.size(size))
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            if (r.headline != null) Big(r.headline, 58.sp, c.text)
            Text(
                r.title, color = c.text, fontSize = if (r.headline != null) 26.sp else 36.sp, lineHeight = if (r.headline != null) 31.sp else 42.sp,
                fontWeight = FontWeight.Bold, maxLines = if (r.headline != null) 1 else 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (r.onStop != null) RoundIconButton(PanoIcons.Close, "Rotayı bitir", r.onStop, c.raised, c.text, size = 88.dp, iconSize = 44.dp)
    }
}

/** Çalan parça; yalnızca bir şey açıkken. */
@Composable
private fun MusicBlock(modifier: Modifier) {
    val c = LocalPano.current
    val context = LocalContext.current
    val p = MediaHub.state.collectAsState().value ?: return
    Row(
        modifier.fillMaxWidth().height(112.dp).trackSwipe().block().clickable(role = Role.Button, onClickLabel = "Şimdi çalıyor") { openMusic(context) }.padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            p.displayTitle, color = c.text, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        RoundIconButton(if (p.isPlaying) PanoIcons.Pause else PanoIcons.Play, if (p.isPlaying) "Duraklat" else "Çal", { MediaHub.playPause() }, activeColor(), onActiveColor(), size = 88.dp, iconSize = 48.dp)
        RoundIconButton(PanoIcons.Next, if (p.radio != null) "Sonraki istasyon" else "Sonraki", { MediaHub.next() }, c.raised, c.text, size = 88.dp, iconSize = 44.dp)
    }
}

// ───────────────────────── Alt çubuk ve şarj barı ─────────────────────────

/** Adı yazılı sekiz büyük düğme, altında ekranın en altındaki şarj barı. */
@Composable
internal fun ClearBar(
    climate: ClimateState, screen: Screen, panel: UfukPanel?, volume: UfukVolume, locked: Boolean, onNavigate: (Screen) -> Unit, modifier: Modifier,
) {
    val c = LocalPano.current
    val context = LocalContext.current
    val playing by MediaHub.state.collectAsState()
    fun toggle(target: Screen) = onNavigate(if (screen == target) Screen.Home else target)

    val first: @Composable RowScope.() -> Unit = {
        ClearKey(PanoIcons.Map, "Harita", panel == UfukPanel.Nav) { if (AppSheet.nav) AppSheet.close() else AppSheet.openNav() }
        ClearKey(PanoIcons.Music, "Müzik", panel == UfukPanel.Music) {
            when {
                AppSheet.music -> AppSheet.close()
                playing != null || Launch.hasRadio(context) -> AppSheet.openMusic()
                else -> Launch.music(context, null)
            }
        }
        ClearKey(PanoIcons.Phone, "Telefon", panel == UfukPanel.Phone) { if (AppSheet.phone) AppSheet.close() else AppSheet.openPhone() }
        ClearKey(PanoIcons.Fan, if (climate.isOff) "Klima" else "Klima ${barTempText(climate.driver, climate.step)}", panel == UfukPanel.Climate) { toggle(Screen.Climate) }
    }
    val second: @Composable RowScope.() -> Unit = {
        ClearKey(PanoIcons.Apps, "Uygulama", panel == UfukPanel.Apps, dimmed = locked, spoken = "Uygulamalar") { toggle(Screen.Apps) }
        ClearKey(PanoIcons.Sliders, "Ayarlar", panel == UfukPanel.Settings, dimmed = locked) { toggle(Screen.Settings) }
        ClearKey(PanoIcons.Minus, "Ses kıs", false) { volume.adjust(AudioManager.ADJUST_LOWER) }
        ClearKey(PanoIcons.Plus, "Ses aç", false) { volume.adjust(AudioManager.ADJUST_RAISE) }
    }
    Column(modifier.background(c.bar ?: c.background)) {
        if (LocalPortrait.current) {
            Row(Modifier.fillMaxWidth().weight(1f).padding(start = Gap, end = Gap, top = Gap), horizontalArrangement = Arrangement.spacedBy(12.dp), content = first)
            Row(Modifier.fillMaxWidth().weight(1f).padding(start = Gap, end = Gap, top = 12.dp, bottom = Gap), horizontalArrangement = Arrangement.spacedBy(12.dp), content = second)
        } else {
            Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = Gap, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { first(); second() }
        }
        val v by VehicleHub.state.collectAsState()
        val driving by VehicleHub.isDriving.collectAsState()
        ChargeBar(v, driving, Modifier.fillMaxWidth().height(ClearChargeHeight))
    }
}

@Composable
private fun RowScope.ClearKey(icon: ImageVector, label: String, active: Boolean, dimmed: Boolean = false, spoken: String = label, onClick: () -> Unit) {
    val c = LocalPano.current
    val fg = if (active) onActiveColor() else if (dimmed) c.tertiary else c.text
    Column(
        Modifier.weight(1f).fillMaxHeight().block().background(if (active) activeColor() else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(56.dp))
        Label(label, Modifier.clearAndSetSemantics {}, color = fg)
    }
}

/**
 * Ekranın en altında boydan boya şarj barı. Yazı hem dolu hem boş kısmın üstüne kendi zıt rengiyle çizilir,
 * her yüzdede okunur. Şarj olurken yeşil, %15 ve altında kırmızı; yüzde bilinmiyorsa boş.
 */
@Composable
private fun ChargeBar(v: VehicleState, driving: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    val percent = v.batteryPercent?.coerceIn(0, 100)
    val charging = !driving && v.charge?.isActive == true && v.charge.flowing
    val fill = when { charging -> good(); (percent ?: 100) <= 15 -> warn(); else -> activeColor() }
    val onFill = if (c.isDark) Color.Black else Color.White
    val text = when { percent == null -> "Şarj bilinmiyor"; charging -> "%$percent  Şarj oluyor"; else -> "Şarj  %$percent" }
    Box(modifier.background(c.raised).semantics(mergeDescendants = true) { contentDescription = text }) {
        ChargeText(text, c.text)
        if (percent != null) Box(
            Modifier.fillMaxSize().drawWithContent { clipRect(right = size.width * percent / 100f) { this@drawWithContent.drawContent() } }.background(fill),
        ) { ChargeText(text, onFill) }
    }
}

@Composable
private fun ChargeText(text: String, color: Color) {
    Row(Modifier.fillMaxSize().clearAndSetSemantics {}, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(PanoIcons.Bolt, contentDescription = null, tint = color, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(10.dp))
        Big(text, 42.sp, color)
    }
}
