package app.pano.launcher.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.NavSession
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.Inter
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState

/*
 * Titan: ölçüm cihazı gibi bir düzen. Solda boydan boya düşey hız cetveli ve ince rakamlar; sağda köşe
 * işaretli bir çerçevenin içinde harita, altında eş yükseklikte üç modül (rota, müzik, saat).
 * Fırçalanmış çelik zemin, tek vurgu buz mavisi. Dikeyde cetvel üst başlıkta, modüller iki sırada.
 */

internal val TitanColumnWidth = 400.dp
internal val TitanHeaderHeight = 330.dp

private val ModuleHeight = 148.dp
private val Gap = 16.dp
private const val RulerMax = 160

private val Steel = Brush.verticalGradient(listOf(Color(0xFF2B333A), Color(0xFF1C2227)))
internal val TitanSelected = Brush.horizontalGradient(listOf(Color(0xFF3A4852), Color(0xFF283037)))
private val SteelEdge = Color(0xFF47535C)

/** Fırçalanmış metal: çok hafif yatay çizgiler. */
private fun Modifier.brushed(): Modifier = drawBehind {
    drawRect(Brush.linearGradient(listOf(Color(0xFF20272D), Color(0xFF11161A), Color(0xFF1A2026))))
    val step = 6.dp.toPx()
    var y = 0f
    while (y < size.height) { drawLine(Color.White.copy(alpha = 0.014f), Offset(0f, y), Offset(size.width, y), 1f); y += step }
}

private fun Modifier.module(): Modifier =
    clip(RoundedCornerShape(4.dp)).background(Steel).border(1.dp, SteelEdge, RoundedCornerShape(4.dp))

/** Dört köşeye ölçüm çerçevesi işareti. */
private fun DrawScope.cornerMarks(color: Color) {
    val l = 34.dp.toPx()
    val w = 3.dp.toPx()
    val i = w / 2
    for (x in listOf(i, size.width - i)) for (y in listOf(i, size.height - i)) {
        drawLine(color, Offset(x, y), Offset(if (x == i) x + l else x - l, y), w)
        drawLine(color, Offset(x, y), Offset(x, if (y == i) y + l else y - l), w)
    }
}

@Composable
private fun Thin(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Light) {
    Text(
        text, color = color, fontSize = size, lineHeight = size, fontWeight = weight, letterSpacing = (-size.value * 0.04f).sp,
        maxLines = 1, softWrap = false, modifier = modifier, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
internal fun TitanHome(endInset: Float, bottomInset: Float, modifier: Modifier) {
    val portrait = LocalPortrait.current
    val own by PanoNav.state.collectAsState()
    val session = own.active()
    val preview = own?.phase == NavPhase.Preview && own?.route != null
    val v by VehicleHub.state.collectAsState()
    val driving by VehicleHub.isDriving.collectAsState()
    // Rota önizlenirken modüller ve çerçeve payı kalkar: harita, kartın bıraktığı yeri tam kullanır.
    val framed = !preview && endInset == 0f && bottomInset == 0f

    if (portrait) {
        Column(modifier.brushed()) {
            TitanHeader(v, driving, Modifier.fillMaxWidth().height(TitanHeaderHeight))
            MapFrame(v, session, framed, endInset, bottomInset, Modifier.weight(1f).fillMaxWidth().padding(horizontal = if (framed) Gap else 0.dp))
            if (framed) Column(Modifier.padding(Gap), verticalArrangement = Arrangement.spacedBy(Gap)) {
                Row(Modifier.fillMaxWidth().height(ModuleHeight)) { RouteModule(session, 1f) }
                Row(Modifier.fillMaxWidth().height(ModuleHeight), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    MusicModule(1f)
                    ClockModule(v, 0.42f)
                }
            }
        }
        return
    }
    Row(modifier.brushed()) {
        TitanColumn(v, driving, Modifier.width(TitanColumnWidth).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight()) {
            MapFrame(
                v, session, framed, endInset, bottomInset,
                Modifier.weight(1f).fillMaxWidth().then(if (framed) Modifier.padding(top = Gap, end = Gap) else Modifier),
            )
            if (framed) Row(Modifier.fillMaxWidth().padding(top = Gap, end = Gap, bottom = Gap).height(ModuleHeight), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                RouteModule(session, 1f)
                MusicModule(1f)
                ClockModule(v, 0.4f)
            }
        }
    }
}

@Composable
private fun MapFrame(v: VehicleState, session: NavSession?, framed: Boolean, endInset: Float, bottomInset: Float, modifier: Modifier) {
    ThemedMap(v, session, endInset, bottomInset, modifier.clip(RoundedCornerShape(2.dp))) {
        val mark = activeColor()
        if (framed) Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(Color(0xB311161A), Color.Transparent), endY = 120.dp.toPx()), size = Size(size.width, 120.dp.toPx()))
            cornerMarks(mark)
        }
        // Rota modülünün hemen üstünde.
        if (framed) RouteLanes(session, Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 20.dp))
        Row(
            Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 18.dp).height(40.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val c = LocalPano.current
            if (framed) {
                statusLabels(v).forEach {
                    Text(
                        it, color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(c.glass).padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
                WarningChips(v.warnings)
            }
        }
    }
}

// ───────────────────────── Hız ─────────────────────────

/** Düşey hız cetveli: 0–160, her 5'te çizgi, 20'de bir rakam. Hız bilinmiyorsa yalnızca ölçek. */
@Composable
private fun Ruler(speed: Int?, over: Boolean, modifier: Modifier) {
    val c = LocalPano.current
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontFamily = Inter, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = c.secondary, fontFeatureSettings = "tnum")
    val mark = if (over) Color(0xFFFF6B5E) else activeColor()
    Canvas(modifier.semantics { contentDescription = "Hız cetveli" }) {
        val top = 14.dp.toPx()
        val h = size.height - 2 * top
        val x = 52.dp.toPx()
        fun yOf(value: Float) = top + h * (1f - value.coerceIn(0f, RulerMax.toFloat()) / RulerMax)
        for (t in 0..RulerMax step 5) {
            val major = t % 20 == 0
            val passed = speed != null && t <= speed
            val len = (if (major) 30 else if (t % 10 == 0) 20 else 12).dp.toPx()
            drawLine(if (passed) mark else c.tertiary, Offset(x, yOf(t.toFloat())), Offset(x + len, yOf(t.toFloat())), (if (major) 3 else 2).dp.toPx())
            if (major) {
                val label = measurer.measure(t.toString(), style)
                drawText(label, topLeft = Offset(x - 10.dp.toPx() - label.size.width, yOf(t.toFloat()) - label.size.height / 2f))
            }
        }
        if (speed != null) {
            val y = yOf(speed.toFloat())
            drawLine(mark, Offset(x, top + h), Offset(x, y), 4.dp.toPx())
            val a = 13.dp.toPx()
            val tip = x + 34.dp.toPx()
            drawPath(Path().apply { moveTo(tip, y); lineTo(tip + a * 1.5f, y - a); lineTo(tip + a * 1.5f, y + a); close() }, mark)
        }
    }
}

@Composable
private fun SpeedBlock(v: VehicleState, driving: Boolean, modifier: Modifier = Modifier) {
    val c = LocalPano.current
    val main = mainReadout(v, driving)
    Column(modifier) {
        Thin(
            main.text ?: "–", 144.sp,
            when { main.text == null -> c.tertiary; main.over -> Color(0xFFFF6B5E); main.charging -> Accent.Green; else -> c.text },
        )
        Text(
            main.title?.let { "% · $it" } ?: main.unit, color = if (main.charging) Accent.Green else activeColor(), fontSize = 22.sp, lineHeight = 28.sp,
            fontWeight = FontWeight.Medium, maxLines = 2, modifier = Modifier.padding(start = 6.dp, top = 4.dp),
        )
    }
}

/** Vites: dört harf; etkin olanın altı çizili. */
@Composable
private fun GearRow(v: VehicleState, driving: Boolean) {
    val c = LocalPano.current
    val accent = activeColor()
    val gear = shownGear(v, driving)
    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Gear.entries.forEach { g ->
            val on = g == gear
            Text(
                g.name, color = if (on) c.text else c.tertiary, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.drawBehind { if (on) drawRect(accent, Offset(0f, size.height), Size(size.width, 3.dp.toPx())) },
            )
        }
    }
}

@Composable
private fun Battery(v: VehicleState, modifier: Modifier) {
    val c = LocalPano.current
    val percent = v.batteryPercent
    val low = (percent ?: 100) <= 15
    val fill = if (low) Color(0xFFFF6B5E) else activeColor()
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Thin(percent?.let { "%$it" } ?: "%–", 32.sp, if (low) fill else c.text, weight = FontWeight.Normal)
            Spacer(Modifier.weight(1f))
            Text(v.rangeKm?.let { "$it km" } ?: "– km", color = c.secondary, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        Canvas(Modifier.padding(top = 10.dp).fillMaxWidth().height(10.dp)) {
            drawRect(Color(0xFF39434B))
            if (percent != null) drawRect(fill, size = Size(size.width * percent.coerceIn(0, 100) / 100f, size.height))
            for (i in 1..9) drawRect(Color(0xFF151A1E), Offset(size.width * i / 10f - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}

/** Anlık güç ve altında ortalama tüketim; bilinmeyen çizilmez. */
@Composable
private fun Energy(v: VehicleState, modifier: Modifier = Modifier) {
    val c = LocalPano.current
    Column(modifier) {
        powerText(v.powerKw)?.let { Thin(it, 32.sp, if ((v.powerKw ?: 0) < 0) Accent.Green else c.text, weight = FontWeight.Normal) }
        averageText(v)?.let {
            Text(it, color = c.secondary, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun TitanColumn(v: VehicleState, driving: Boolean, modifier: Modifier) {
    val main = mainReadout(v, driving)
    Row(modifier.padding(start = 18.dp, end = 26.dp, top = Gap, bottom = Gap)) {
        Ruler(v.speedKmh, main.over, Modifier.width(112.dp).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 10.dp, top = 12.dp, bottom = 10.dp)) {
            GearRow(v, driving)
            Spacer(Modifier.weight(1f))
            val limit = main.limit
            if (limit != null) SpeedLimitSign(limit, 80.dp, Modifier.padding(bottom = 18.dp))
            SpeedBlock(v, driving)
            Spacer(Modifier.weight(1f))
            Energy(v, Modifier.padding(bottom = 22.dp))
            Battery(v, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TitanHeader(v: VehicleState, driving: Boolean, modifier: Modifier) {
    val main = mainReadout(v, driving)
    Row(modifier.padding(start = 18.dp, end = 26.dp, top = Gap, bottom = Gap)) {
        Ruler(v.speedKmh, main.over, Modifier.width(112.dp).fillMaxHeight())
        Column(Modifier.weight(1f).align(Alignment.CenterVertically).padding(start = 16.dp)) {
            SpeedBlock(v, driving)
            Energy(v, Modifier.padding(start = 6.dp, top = 12.dp))
        }
        Column(Modifier.width(300.dp).fillMaxHeight().padding(vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            GearRow(v, driving)
            val limit = main.limit
            if (limit != null) SpeedLimitSign(limit, 80.dp)
            Battery(v, Modifier.fillMaxWidth())
        }
    }
}

// ───────────────────────── Modüller ─────────────────────────

@Composable
private fun RowScope.RouteModule(session: NavSession?, weight: Float) {
    val c = LocalPano.current
    val r = rememberRouteBrief(session)
    Row(
        Modifier.weight(weight).fillMaxHeight().module().clickable(role = Role.Button, onClickLabel = "Navigasyon", onClick = r.onOpen).padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val size = if (r.headline != null) 64.dp else 40.dp
        if (r.bitmap != null) Image(r.bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(size))
        else Icon(r.icon ?: PanoIcons.Navigation, contentDescription = null, tint = activeColor(), modifier = Modifier.size(size))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            if (r.headline != null) Thin(r.headline, 32.sp, c.text, Modifier.padding(bottom = 4.dp), FontWeight.Normal)
            Text(
                r.title, color = c.text, fontSize = if (r.headline != null) 19.sp else 24.sp, lineHeight = if (r.headline != null) 24.sp else 30.sp,
                fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (r.trip != null) Text(r.trip, color = c.secondary, fontSize = 18.sp, lineHeight = 24.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (r.onStop != null) RoundIconButton(PanoIcons.Close, "Rotayı bitir", r.onStop, Color.Transparent, c.text, size = 72.dp, iconSize = 28.dp)
    }
}

@Composable
private fun RowScope.MusicModule(weight: Float) {
    val c = LocalPano.current
    val context = LocalContext.current
    val now by MediaHub.state.collectAsState()
    val p = now
    val progress by trackProgress(p)
    val accent = activeColor()
    Column(
        Modifier.weight(weight).fillMaxHeight().trackSwipe().module()
            .drawBehind {
                if (p != null && p.durationMs > 0) {
                    val h = 4.dp.toPx()
                    drawRect(Color(0xFF39434B), Offset(0f, size.height - h), Size(size.width, h))
                    drawRect(accent, Offset(0f, size.height - h), Size(size.width * progress, h))
                }
            }
            .clickable(role = Role.Button, onClickLabel = "Şimdi çalıyor") { openMusic(context) }.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (p == null) {
            Text("Çalan bir şey yok", color = c.text, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text("Müziği açmak için dokun", color = c.secondary, fontSize = 18.sp, lineHeight = 24.sp, maxLines = 1)
            return@Column
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val art = p.art
            if (art != null) Image(
                art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.padding(end = 14.dp).size(52.dp).clip(RoundedCornerShape(3.dp)),
            )
            Column(Modifier.weight(1f)) {
                Text(p.displayTitle, color = c.text, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p.displaySubtitle.isNotBlank()) Text(p.displaySubtitle, color = c.secondary, fontSize = 18.sp, lineHeight = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val unit = if (p.radio != null) " istasyon" else ""
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundIconButton(PanoIcons.Previous, "Önceki$unit", { MediaHub.previous() }, Color.Transparent, c.text, size = 72.dp, iconSize = 28.dp)
            RoundIconButton(if (p.isPlaying) PanoIcons.Pause else PanoIcons.Play, if (p.isPlaying) "Duraklat" else "Çal", { MediaHub.playPause() }, Color.Transparent, accent, size = 72.dp, iconSize = 36.dp)
            RoundIconButton(PanoIcons.Next, "Sonraki$unit", { MediaHub.next() }, Color.Transparent, c.text, size = 72.dp, iconSize = 28.dp)
        }
    }
}

@Composable
private fun RowScope.ClockModule(v: VehicleState, weight: Float) {
    val c = LocalPano.current
    val outside = outsideTemp(v)
    Column(
        Modifier.weight(weight).fillMaxHeight().module().clickable(role = Role.Button, onClickLabel = "Hızlı ayarlar") { toggleQuick() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Thin(clockText(), 50.sp, c.text)
        Text(
            outside?.let { "$it°" } ?: "–", color = if (outside != null) c.secondary else c.tertiary, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.semantics { contentDescription = "Dış sıcaklık ${outside?.let { "$it derece" } ?: "bilinmiyor"}" },
        )
    }
}
