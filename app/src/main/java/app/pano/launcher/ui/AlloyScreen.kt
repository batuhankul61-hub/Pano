package app.pano.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.NavSession
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState

/*
 * Kızıl Alaşım: harita ekranın tamamında; altta birbirine geçen üç metal levha. Ortadaki grafit levhada
 * hız, vites ve batarya; iki yandaki kızıl levhalarda müzik ve rota. Kenarlar altın pah, üstte ince
 * altın bir gösterge çizgisi. Kart açılınca levhalar örtülür, hız üst çizgiye geçer.
 */

/** Üst gösterge çizgisinin boyu. */
internal val AlloyTopHeight = 72.dp

private val CoreHeight = 262.dp
private val WingHeight = 186.dp
private val CoreWidth = 600.dp
private val WingWidth = 536.dp
private val PortraitWingHeight = 172.dp

/** Yan yana levhaların ortak kenar eğimi: her birim yükseklikte bu kadar yana. */
private const val Seam = 0.34f

internal val Gold = Color(0xFFE8B557)
private val GoldDeep = Color(0xFF7A5420)
private val Crimson = Brush.verticalGradient(listOf(Color(0xF77C1420), Color(0xF74A0A13), Color(0xF72B060B)))
private val Graphite = Brush.verticalGradient(listOf(Color(0xFA2A2526), Color(0xFA141112), Color(0xFA0B090A)))
private val GoldEdge = Brush.verticalGradient(listOf(Color(0xFFFFE0A0), Gold, GoldDeep))
internal val AlloyKeyBrush = Brush.verticalGradient(listOf(Color(0xFF2B2425), Color(0xFF161213)))
internal val AlloyKeyOnBrush = Brush.verticalGradient(listOf(Color(0xFF8E1826), Color(0xFF520B15)))

internal val AlloyPanelShape = CutCornerShape(topEnd = 36.dp, bottomStart = 36.dp)
internal val AlloyKeyShape = CutCornerShape(topEnd = 16.dp, bottomStart = 16.dp)

/** Açılan kartın altın kenarı. */
internal fun Modifier.alloyPanelEdge(): Modifier = border(2.dp, GoldEdge, AlloyPanelShape)

/** Aşağı doğru genişleyen orta levha. */
private val CoreShape = GenericShape { s, _ ->
    val d = s.height * Seam
    moveTo(d, 0f); lineTo(s.width - d, 0f); lineTo(s.width, s.height); lineTo(0f, s.height); close()
}

/** Sol levha: sağ kenarı orta levhanın kenarına paralel, sol üst köşesi pahlı. */
private val LeftWing = GenericShape { s, _ ->
    val d = s.height * Seam
    val k = s.height * 0.22f
    moveTo(0f, k); lineTo(k, 0f); lineTo(s.width, 0f); lineTo(s.width - d, s.height); lineTo(0f, s.height); close()
}
private val RightWing = GenericShape { s, _ ->
    val d = s.height * Seam
    val k = s.height * 0.22f
    moveTo(0f, 0f); lineTo(s.width - k, 0f); lineTo(s.width, k); lineTo(s.width, s.height); lineTo(d, s.height); close()
}

private fun Modifier.plate(shape: Shape, brush: Brush): Modifier = clip(shape).background(brush).border(2.5.dp, GoldEdge, shape)

@Composable
private fun Digits(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold, letterSpacing = (-size.value * 0.035f).sp,
        maxLines = 1, softWrap = false, modifier = modifier, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
internal fun AlloyHome(cardOpen: Boolean, endInset: Float, bottomInset: Float, modifier: Modifier) {
    val c = LocalPano.current
    val portrait = LocalPortrait.current
    val own by PanoNav.state.collectAsState()
    val session = own.active()
    val preview = own?.phase == NavPhase.Preview && own?.route != null
    val v by VehicleHub.state.collectAsState()
    val driving by VehicleHub.isDriving.collectAsState()
    // Rota önizlenirken levhalar çekilir: rotanın tamamı görünsün.
    val plates = !preview && endInset == 0f && bottomInset == 0f
    val foot = if (portrait) CoreHeight + PortraitWingHeight + 24.dp else CoreHeight

    androidx.compose.foundation.layout.BoxWithConstraints(modifier.background(c.background)) {
        ThemedMap(
            v, session, endInset, if (plates) foot / maxHeight * 0.8f else bottomInset, Modifier.fillMaxSize(),
            controlsBottom = when { !plates -> 28.dp; portrait -> foot + 24.dp; else -> WingHeight + 40.dp },
        ) { MapShade(if (plates) foot else 0.dp) }
        // Rota levhasının üstünde; harita düğmelerinin solunda, atıf yazısından yukarıda.
        if (plates) RouteLanes(
            session, Modifier.align(Alignment.BottomEnd).padding(end = 120.dp, bottom = (if (portrait) foot else WingHeight) + 48.dp),
        )

        AnimatedVisibility(
            plates, enter = fadeIn(tween(UfukMotionMs)) + slideInVertically(tween(UfukMotionMs * 2)) { it / 3 },
            exit = fadeOut(tween(UfukMotionMs)) + slideOutVertically(tween(UfukMotionMs * 2)) { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (portrait) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Core(v, driving, Modifier.fillMaxWidth().height(CoreHeight))
                    Row(Modifier.fillMaxWidth().height(PortraitWingHeight)) {
                        MusicWing(Modifier.weight(1f).fillMaxHeight(), slim = true)
                        RouteWing(session, Modifier.weight(1f).fillMaxHeight(), slim = true)
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth().height(CoreHeight).padding(horizontal = 14.dp)) {
                    MusicWing(Modifier.align(Alignment.BottomStart).width(WingWidth).height(WingHeight))
                    RouteWing(session, Modifier.align(Alignment.BottomEnd).width(WingWidth).height(WingHeight))
                    Core(v, driving, Modifier.align(Alignment.BottomCenter).width(CoreWidth).height(CoreHeight))
                }
            }
        }
        AlloyTop(v, driving, showSpeed = cardOpen || !plates, Modifier.align(Alignment.TopCenter).fillMaxWidth())
    }
}

@Composable
private fun MapShade(foot: Dp) {
    Canvas(Modifier.fillMaxSize()) {
        val dark = Color(0xFF0A0606)
        val head = 150.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(dark.copy(alpha = 0.95f), Color.Transparent), endY = head), size = Size(size.width, head))
        if (foot > 0.dp) {
            val h = foot.toPx() + 60.dp.toPx()
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, dark.copy(alpha = 0.92f)), size.height - h, size.height), Offset(0f, size.height - h), Size(size.width, h))
        }
    }
}

/** Üst çizgi: solda durum ya da (kart açıkken) hız, sağda dış sıcaklık ve saat. */
@Composable
private fun AlloyTop(v: VehicleState, driving: Boolean, showSpeed: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    val main = mainReadout(v, driving)
    val outside = outsideTemp(v)
    Row(
        modifier.height(AlloyTopHeight).drawBehind {
            // Ortada aşağı kırılan ince altın çizgi.
            val y = size.height - 14.dp.toPx()
            val drop = 10.dp.toPx()
            val mid = size.width / 2
            val half = 190.dp.toPx()
            val line = Path().apply {
                moveTo(24.dp.toPx(), y); lineTo(mid - half - drop, y); lineTo(mid - half, y + drop)
                lineTo(mid + half, y + drop); lineTo(mid + half + drop, y); lineTo(size.width - 24.dp.toPx(), y)
            }
            val brush = Brush.horizontalGradient(0f to Color.Transparent, 0.12f to Gold, 0.5f to Color(0xFFFFE0A0), 0.88f to Gold, 1f to Color.Transparent)
            drawPath(line, Gold.copy(alpha = 0.14f), style = androidx.compose.ui.graphics.drawscope.Stroke(9.dp.toPx()))
            drawPath(line, brush, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }.padding(start = 32.dp, end = 20.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showSpeed) {
            Digits(main.text ?: "–", 40.sp, if (main.over) Accent.Red else if (main.text == null) c.tertiary else c.text)
            Text(main.unit, color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                statusLabels(v).forEach { Text(it, color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                WarningChips(v.warnings)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxHeight().clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { toggleQuick() }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                outside?.let { "$it°" } ?: "–", color = c.secondary, fontSize = 26.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { contentDescription = "Dış sıcaklık ${outside?.let { "$it derece" } ?: "bilinmiyor"}" },
            )
            Digits(clockText(), 34.sp, c.text, Modifier.padding(start = 22.dp))
        }
    }
}

/** Orta levha: hız (şarjda yüzde), iki yanında hız sınırı ve vites; altta batarya dilimleri. */
@Composable
private fun Core(v: VehicleState, driving: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    val main = mainReadout(v, driving)
    val gear = shownGear(v, driving)
    Column(modifier.plate(CoreShape, Graphite).padding(top = 14.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(110.dp), contentAlignment = Alignment.Center) {
                val limit = main.limit
                if (limit != null) SpeedLimitSign(limit, 76.dp)
            }
            Column(Modifier.width(220.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Digits(
                    main.text ?: "–", 112.sp,
                    when { main.text == null -> c.tertiary; main.over -> Color(0xFFFF5A4D); main.charging -> Accent.Green; else -> c.text },
                )
                Text(
                    main.title?.let { "% · $it" } ?: main.unit, color = if (main.charging) Accent.Green else Gold, fontSize = 20.sp, lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, maxScale = 1f,
                    // Şarj yazısı rakam sütunundan geniş; levha burada genişlediği için taşabilir.
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                )
            }
            Box(Modifier.width(110.dp), contentAlignment = Alignment.Center) {
                if (gear != null) Digits(gear.name, 56.sp, Gold)
            }
        }
        // Anlık güç ve ortalama tüketim; şarjda güç hızın altındaki satırda yazar.
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            powerText(v.powerKw)?.let {
                Text(it, color = if ((v.powerKw ?: 0) < 0) Accent.Green else c.text, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, maxScale = 1.1f)
            }
            averageText(v)?.let { Text(it, color = c.secondary, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, maxScale = 1.1f) }
        }
        // Vites sırası yerine tek harf var; altta batarya: dolu dilimler altın, azalınca kırmızı.
        Row(Modifier.fillMaxWidth().padding(horizontal = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            val percent = v.batteryPercent
            val low = (percent ?: 100) <= 15
            Text(percent?.let { "%$it" } ?: "%–", color = if (low) Color(0xFFFF5A4D) else c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxScale = 1.1f, modifier = Modifier.width(72.dp))
            Canvas(Modifier.weight(1f).height(16.dp)) {
                val count = 20
                val gap = 4.dp.toPx()
                val w = (size.width - gap * (count - 1)) / count
                val on = percent?.let { Math.round(it.coerceIn(0, 100) * count / 100f) } ?: 0
                repeat(count) { i ->
                    drawRect(
                        when { i >= on -> Color(0xFF3A3233); low -> Color(0xFFFF5A4D); main.charging -> Accent.Green; else -> Gold },
                        Offset(i * (w + gap), 0f), Size(w, size.height),
                    )
                }
            }
            Text(
                v.rangeKm?.let { "$it km" } ?: "– km", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(108.dp),
            )
        }
    }
}

/** Sol levha: çalan parça. */
@Composable
private fun MusicWing(modifier: Modifier, slim: Boolean = false) {
    val c = LocalPano.current
    val context = LocalContext.current
    val now by MediaHub.state.collectAsState()
    val p = now
    val progress by trackProgress(p)
    Column(
        modifier.trackSwipe().plate(LeftWing, Crimson)
            .drawBehind {
                if (p != null && p.durationMs > 0) {
                    val w = size.width - size.height * Seam
                    val h = 6.dp.toPx()
                    drawRect(Color(0x66000000), Offset(0f, size.height - h), Size(w, h))
                    drawRect(Gold, Offset(0f, size.height - h), Size(w * progress, h))
                }
            }
            .clickable(role = Role.Button, onClickLabel = "Şimdi çalıyor") { openMusic(context) }
            .padding(start = if (slim) 22.dp else 30.dp, end = if (slim) 62.dp else 84.dp, top = 16.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val art = p?.art
            if (art != null && !slim) Image(
                art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.padding(end = 16.dp).size(60.dp).clip(CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp)),
            )
            Column(Modifier.weight(1f)) {
                Text(p?.displayTitle ?: "Çalan bir şey yok", color = c.text, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = if (p == null) "Müziği açmak için dokun" else p.displaySubtitle
                if (sub.isNotBlank()) Text(sub, color = Color(0xFFE9C9C0), fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (p != null) {
            val unit = if (p.radio != null) " istasyon" else ""
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(if (slim) 6.dp else 20.dp)) {
                RoundIconButton(PanoIcons.Previous, "Önceki$unit", { MediaHub.previous() }, Color.Transparent, c.text, size = 72.dp, iconSize = 32.dp)
                RoundIconButton(if (p.isPlaying) PanoIcons.Pause else PanoIcons.Play, if (p.isPlaying) "Duraklat" else "Çal", { MediaHub.playPause() }, Color.Transparent, activeColor(), size = 72.dp, iconSize = 42.dp)
                RoundIconButton(PanoIcons.Next, "Sonraki$unit", { MediaHub.next() }, Color.Transparent, c.text, size = 72.dp, iconSize = 32.dp)
            }
        }
    }
}

/** Sağ levha: sıradaki manevra, yoksa arama. */
@Composable
private fun RouteWing(session: NavSession?, modifier: Modifier, slim: Boolean = false) {
    val c = LocalPano.current
    val r = rememberRouteBrief(session)
    Row(
        modifier.plate(RightWing, Crimson).clickable(role = Role.Button, onClickLabel = "Navigasyon", onClick = r.onOpen)
            .padding(start = if (slim) 62.dp else 88.dp, end = if (slim) 12.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val size = if (r.headline != null && !slim) 76.dp else 44.dp
        if (r.bitmap != null) Image(r.bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(size))
        else Icon(r.icon ?: PanoIcons.Navigation, contentDescription = null, tint = Gold, modifier = Modifier.size(size))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            if (r.headline != null) Digits(r.headline, if (slim) 28.sp else 36.sp, c.text, Modifier.padding(bottom = 4.dp))
            Text(
                r.title, color = c.text, fontSize = if (r.headline != null) 20.sp else 25.sp, lineHeight = if (r.headline != null) 25.sp else 30.sp,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (r.trip != null) Text(r.trip, color = Color(0xFFE9C9C0), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (r.onStop != null) RoundIconButton(PanoIcons.Close, "Rotayı bitir", r.onStop, Color(0x40000000), c.text, size = 72.dp, iconSize = 28.dp)
    }
}
