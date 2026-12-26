package app.pano.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.vehicle.AirMode
import app.pano.launcher.vehicle.ClimateState

/*
 * Panoramik'in klima ekranı: şerit, ray ve alt çubuk yerinde kalır; harita alanını kaplar. İki yanda
 * büyük sıcaklıklar, ortada ön koltuklar ve gerçekten açık olan hava çıkışlarının akışı, altta eğik
 * mod tuşları. Bütün değerler tekil [ClimateState]'ten; araca bağlı değilken "Önizleme" yazar.
 */

@Composable
internal fun PanoramaClimate(climate: ClimateState, modifier: Modifier) {
    val c = LocalPano.current
    val air = AirMode.of(climate.airMode) ?: AirMode.FaceFeet
    fun toggleAir(o: AirMode.Outlet) {
        // BYD'de yön seçmek otomatik klimadan çıkarır.
        climate.airMode = air.toggle(o, climate.airModeCount).code
        climate.auto = false
    }
    Column(
        // Boş yere dokunmak alttaki haritaya geçmesin.
        modifier.background(Brush.verticalGradient(listOf(Color(0xFF050B16), Color(0xFF0A1830), Color(0xFF050B16)))).pointerInput(Unit) {}
            .padding(horizontal = 36.dp),
    ) {
        // Üst satır yalnız durum ve saat; bölge adları bunun altında başlar (taslakta çakışıyordu).
        Row(Modifier.fillMaxWidth().height(70.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (climate.linked) "Klima" else "Klima · Önizleme, araca gönderilmiyor", color = c.secondary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            PanoramaClock(Modifier)
        }
        Row(Modifier.fillMaxWidth().weight(1f)) {
            ZoneColumn(
                if (climate.dualZone) "SÜRÜCÜ" else "KABİN", climate.driver, climate, climate.driverSeat, { climate.driverSeat = it },
                { climate.changeDriver(-0.5f) }, { climate.changeDriver(0.5f) },
            )
            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Cabin(climate, air, Modifier.weight(1f).fillMaxWidth())
                Row(Modifier.height(72.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("FAN", color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
                    Row {
                        for (level in 1..7) {
                            StepCell(level <= climate.fan, activeColor(), 56.dp, "Fan $level") { climate.setFanLevel(level) }
                        }
                    }
                    SlantButton("OTO", climate.auto, Modifier.width(124.dp).height(60.dp), Role.Switch) { climate.auto = !climate.auto }
                    Box(
                        Modifier.width(92.dp).height(60.dp).clip(SlantShape).background(TileBrush).border(1.5.dp, if (climate.isOff) c.hairline else Accent.Red.copy(alpha = 0.7f), SlantShape)
                            .clickable(role = Role.Button) { climate.powerOff() }.semantics { contentDescription = "Klimayı kapat" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(PanoIcons.Power, contentDescription = null, tint = if (climate.isOff) c.tertiary else Accent.Red, modifier = Modifier.size(28.dp)) }
                }
            }
            if (climate.dualZone) {
                ZoneColumn(
                    "YOLCU", climate.passenger, climate, climate.passengerSeat, { climate.passengerSeat = it },
                    { climate.changePassenger(-0.5f) }, { climate.changePassenger(0.5f) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val m = Modifier.weight(1f)
            ModeKey("Yüz", PanoIcons.AirFace, air.face && !climate.isOff, m) { toggleAir(AirMode.Outlet.Face) }
            ModeKey("Ayak", PanoIcons.AirFeet, air.feet && !climate.isOff, m) { toggleAir(AirMode.Outlet.Feet) }
            ModeKey("Cam", PanoIcons.Defrost, air.windshield && !climate.isOff, m) { toggleAir(AirMode.Outlet.Windshield) }
            ModeKey(if (climate.ac) "Açık" else "Kapalı", null, climate.ac, m) { climate.ac = !climate.ac }
            ModeKey("İç hava", PanoIcons.Recirculation, climate.recirculation, m) { climate.recirculation = !climate.recirculation }
            ModeKey("Buğu sil", PanoIcons.Heat, climate.defrost, m) { climate.defrost = !climate.defrost; climate.auto = false }
            ModeKey("Arka cam", PanoIcons.RearDefrost, climate.rearDefrost, m) { climate.rearDefrost = !climate.rearDefrost }
            if (climate.dualZone) ModeKey("Senkron", PanoIcons.Sync, climate.sync, m) { climate.setSyncEnabled(!climate.sync) }
        }
    }
}

/** Bir bölge: + / büyük sıcaklık / − ve (araçta varsa) koltuk ısıtma basamakları. */
@Composable
private fun ZoneColumn(title: String, temp: Float, climate: ClimateState, seat: Int, onSeat: (Int) -> Unit, onDown: () -> Unit, onUp: () -> Unit) {
    val c = LocalPano.current
    Column(Modifier.width(330.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = c.secondary, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
        StepKey(PanoIcons.Plus, "$title sıcaklığını artır", PanoramaWarm, Modifier.padding(top = 8.dp), onUp)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            GlowText(panoramaTemp(temp, climate.step), 96.sp, if (climate.isOff) c.tertiary else c.text)
            Text("°C", color = c.secondary, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Top).padding(start = 10.dp, top = 10.dp))
        }
        val at = ((temp - climate.minTemp) / (climate.maxTemp - climate.minTemp)).coerceIn(0f, 1f)
        Canvas(Modifier.width(290.dp).height(18.dp).padding(bottom = 4.dp)) {
            drawRect(Brush.horizontalGradient(TempStops), size = Size(size.width, 5.dp.toPx()), alpha = if (climate.isOff) 0.3f else 1f)
            val x = size.width * at
            val r = 9.dp.toPx()
            drawPath(Path().apply { moveTo(x, -2f); lineTo(x + r, size.height); lineTo(x - r, size.height); close() }, Color.White)
        }
        StepKey(PanoIcons.Minus, "$title sıcaklığını düşür", TempStops[0], Modifier.padding(top = 8.dp), onDown)
        if (climate.seatHeating) {
            Row(Modifier.padding(top = 4.dp).height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("KOLTUK", color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, modifier = Modifier.padding(end = 10.dp))
                // Yanan son basamağa yeniden dokunmak kapatır.
                for (level in 1..3) StepCell(level <= seat, PanoramaWarm, 68.dp, "$title koltuk ısıtma $level") { onSeat(if (seat == level) 0 else level) }
            }
        }
    }
}

@Composable
private fun StepKey(icon: ImageVector, label: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(80.dp).clip(SlantShape).background(TileBrush).border(1.5.dp, Color(0x8C4E86C0), SlantShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(36.dp)) }
}

/** Basamak: görünen eğik parça ince, dokunma alanı 60 birim yüksek. */
@Composable
private fun StepCell(on: Boolean, color: Color, width: Dp, label: String, onClick: () -> Unit) {
    val c = LocalPano.current
    Box(
        Modifier.width(width).height(60.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.width(width - 6.dp).height(32.dp).clip(SlantShape).background(if (on) color else c.raised)
                .border(1.dp, if (on) Color.Transparent else c.hairline, SlantShape),
        )
    }
}

@Composable
private fun SlantButton(text: String, on: Boolean, modifier: Modifier, role: Role, onClick: () -> Unit) {
    val c = LocalPano.current
    Box(
        modifier.clip(SlantShape).background(if (on) TileOnBrush else TileBrush).border(1.5.dp, if (on) activeColor() else c.hairline, SlantShape)
            .toggleable(on, role = role) { onClick() }.semantics { contentDescription = "Otomatik klima" },
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) c.text else c.secondary, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

/** Alttaki eğik mod tuşu; [icon] null ise A/C yazısı. Açıkken dolu, kenarı ve altı ışıklı. */
@Composable
private fun ModeKey(label: String, icon: ImageVector?, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPano.current
    val fg = if (on) c.text else c.secondary
    Column(
        modifier.height(92.dp).clip(SlantShape).background(if (on) TileOnBrush else TileBrush).border(1.5.dp, if (on) activeColor() else c.hairline, SlantShape)
            .then(if (on) Modifier.lightLine(up = 2.dp) else Modifier)
            .toggleable(on, role = Role.Switch) { onClick() }.semantics { contentDescription = if (icon == null) "A/C" else label },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = if (on) activeColor() else c.secondary, modifier = Modifier.size(38.dp))
        else Text("A/C", color = if (on) activeColor() else c.secondary, fontSize = 27.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
        Text(label, color = fg, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ───────────────────────── Kabin çizimi ─────────────────────────

private const val CabinW = 302f
private const val CabinH = 184f

/** Üfleme rengi: 18° mavi, 28° kırmızı; arası sıcaklık çizgisiyle aynı geçiş. */
private fun airColor(t: Float): Color {
    val f = ((t - 18f) / 10f).coerceIn(0f, 1f) * 2
    return if (f < 1f) lerp(TempStops[0], TempStops[1], f) else lerp(TempStops[1], TempStops[2], f - 1f)
}

@Composable
private fun Cabin(climate: ClimateState, air: AirMode, modifier: Modifier) {
    val line = Color(0xFF3B6FA8)
    Canvas(modifier.semantics { contentDescription = "Hava yönü: ${if (climate.isOff) "kapalı" else air.label}" }) {
        val s = minOf(size.width / CabinW, size.height / CabinH)
        withTransform({
            translate((size.width - CabinW * s) / 2, (size.height - CabinH * s) / 2)
            scale(s, s, Offset.Zero)
        }) {
            drawCabin(line)
            // Kapalı klimada akış yok; fan hızlandıkça akış belirginleşir.
            if (!climate.isOff) {
                val strength = 0.45f + 0.55f * climate.fan / 7f
                val left = airColor(climate.driver)
                val right = airColor(if (climate.dualZone) climate.passenger else climate.driver)
                drawAir(air, left, strength)
                withTransform({ scale(-1f, 1f, Offset(CabinW / 2, 0f)) }) { drawAir(air, right, strength) }
            }
            drawSeat(82f, if (climate.seatHeating) climate.driverSeat else null, line)
            drawSeat(CabinW - 82f, if (climate.seatHeating) climate.passengerSeat else null, line)
        }
    }
}

private fun poly(vararg p: Float) = Path().apply {
    moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close()
}

private fun DrawScope.drawCabin(line: Color) {
    val thin = Stroke(0.9f, join = StrokeJoin.Round)
    val dim = line.copy(alpha = 0.55f)
    // Ön cam ve gövde.
    drawPath(Path().apply {
        moveTo(18f, 36f); lineTo(30f, 14f); quadraticTo(151f, -6f, 272f, 14f); lineTo(284f, 36f)
        lineTo(302f, 92f); lineTo(288f, 178f); lineTo(14f, 178f); lineTo(0f, 92f); close()
    }, dim, style = thin)
    // Gösterge paneli.
    val dash = Path().apply {
        moveTo(12f, 36f); quadraticTo(151f, 14f, 290f, 36f); lineTo(281f, 62f); quadraticTo(151f, 44f, 21f, 62f); close()
    }
    drawPath(dash, Brush.verticalGradient(listOf(Color(0xFF14294A), Color(0xFF0A1629)), 20f, 62f))
    drawPath(dash, line, style = thin)
    drawPath(Path().apply { moveTo(34f, 42f); quadraticTo(151f, 24f, 268f, 42f) }, dim, style = Stroke(0.8f))
    // Orta konsol.
    val console = poly(132f, 60f, 170f, 60f, 174f, 172f, 128f, 172f)
    drawPath(console, Color(0x66091426)); drawPath(console, dim, style = thin)
    listOf(46f to 47f, 112f to 41f, 160f to 41f, 226f to 47f).forEach { (x, y) ->
        drawRect(Color(0xFF16305A), Offset(x, y), Size(30f, 7f)); drawRect(line, Offset(x, y), Size(30f, 7f), style = Stroke(0.7f))
    }
}

/** Sol yarının akışı; sağ yarı bunun aynası. Yalnızca açık çıkışlar çizilir. */
private fun DrawScope.drawAir(air: AirMode, color: Color, strength: Float) {
    fun flow(p: Path) {
        drawPath(p, color.copy(alpha = 0.16f * strength), style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, color.copy(alpha = 0.4f * strength), style = Stroke(4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, lerp(color, Color.White, 0.35f).copy(alpha = strength), style = Stroke(1.5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 3f))))
    }
    fun arrow(x: Float, y: Float, down: Boolean) {
        val d = if (down) -5f else 5f
        drawPath(Path().apply { moveTo(x - 4.5f, y + d); lineTo(x, y); lineTo(x + 4.5f, y + d) }, lerp(color, Color.White, 0.35f).copy(alpha = strength), style = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    if (air.face) {
        flow(Path().apply { moveTo(61f, 55f); quadraticTo(56f, 76f, 60f, 100f) })
        flow(Path().apply { moveTo(126f, 49f); quadraticTo(116f, 78f, 103f, 100f) })
        listOf(46f to 47f, 112f to 41f).forEach { (x, y) -> drawRect(color.copy(alpha = 0.55f * strength), Offset(x, y), Size(30f, 7f)) }
    }
    if (air.feet) {
        flow(Path().apply { moveTo(32f, 62f); quadraticTo(22f, 100f, 32f, 142f) }); arrow(32f, 146f, down = true)
    }
    if (air.windshield) listOf(58f to 27f, 92f to 23f, 126f to 21f).forEach { (x, y) ->
        flow(Path().apply { moveTo(x, y); lineTo(x, y - 14f) }); arrow(x, y - 17f, down = false)
    }
}

/** Önden görünen koltuk; [heat] kadar dalga yanar (null = araçta ısıtma yok). */
private fun DrawScope.drawSeat(cx: Float, heat: Int?, line: Color) {
    val back = Path().apply {
        moveTo(cx - 26f, 108f); quadraticTo(cx, 98f, cx + 26f, 108f); lineTo(cx + 32f, 158f)
        quadraticTo(cx + 31f, 165f, cx + 24f, 166f); lineTo(cx - 24f, 166f); quadraticTo(cx - 31f, 165f, cx - 32f, 158f); close()
    }
    drawPath(back, Brush.verticalGradient(listOf(Color(0xFF1B3357), Color(0xFF0B1628)), 100f, 166f))
    drawPath(back, Color(0xFF5B93D0), style = Stroke(1.1f, join = StrokeJoin.Round))
    val inner = poly(cx - 20f, 114f, cx + 20f, 114f, cx + 25f, 156f, cx - 25f, 156f)
    val warm = (heat ?: 0) > 0
    drawPath(inner, if (warm) PanoramaWarm.copy(alpha = 0.10f) else Color(0x33050B16))
    drawPath(inner, if (warm) PanoramaWarm.copy(alpha = 0.8f) else line.copy(alpha = 0.6f), style = Stroke(0.9f, join = StrokeJoin.Round))
    val foot = poly(cx - 16f, 166f, cx + 16f, 166f, cx + 14f, 177f, cx - 14f, 177f)
    drawPath(foot, Color(0xFF10203A)); drawPath(foot, Color(0xFF5B93D0), style = Stroke(0.9f, join = StrokeJoin.Round))
    if (heat != null) for (i in 0..2) {
        val x = cx - 10f + i * 10f
        drawPath(
            Path().apply { moveTo(x, 144f); quadraticTo(x + 5f, 139f, x, 135f); quadraticTo(x - 5f, 130f, x, 125f) },
            if (i < heat) PanoramaWarm else line.copy(alpha = 0.45f), style = Stroke(1.9f, cap = StrokeCap.Round),
        )
    }
}
