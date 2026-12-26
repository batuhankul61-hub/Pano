package app.pano.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.vehicle.AirMode
import app.pano.launcher.vehicle.ClimateState
import app.pano.launcher.vehicle.VehicleHub

/*
 * HyperX'in klima ekranı: üst bar ve alt çubuk yerinde kalır, yarık iki bölgeyi ayırır. İki yanda dev
 * italik sıcaklıklar, yarığın üstünde eğik fan kartı, altta klavye sırası gibi mod tuşları. Bütün
 * değerler tekil [ClimateState]'ten; araca bağlı değilken "Önizleme" yazar.
 */

@Composable
internal fun HyperClimate(climate: ClimateState, modifier: Modifier) {
    val c = LocalPano.current
    val air = AirMode.of(climate.airMode) ?: AirMode.FaceFeet
    fun toggleAir(o: AirMode.Outlet) {
        // BYD'de yön seçmek otomatik klimadan çıkarır.
        climate.airMode = air.toggle(o, climate.airModeCount).code
        climate.auto = false
    }
    val v by VehicleHub.state.collectAsState()
    val driving by VehicleHub.isDriving.collectAsState()
    Box(modifier.hyperClimateGround(rememberCarbon()).pointerInput(Unit) {}) {
    // Zemin ekranın tepesinden başlar; üst bar ana ekrandakiyle aynı yerde yeniden çizilir.
    HyperTop(v, driving, portrait = false, Modifier.align(Alignment.TopCenter))
    Column(Modifier.fillMaxSize().padding(start = 44.dp, end = 44.dp, top = HyperTopHeight + 14.dp, bottom = 22.dp)) {
        Text(
            if (climate.linked) "Klima" else "Klima · Önizleme, araca gönderilmiyor", color = c.secondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(HyperSlant).background(c.raised).padding(horizontal = 20.dp, vertical = 7.dp),
        )
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 22.dp)) {
            Zone(
                if (climate.dualZone) "Sürücü" else "Kabin", climate.driver, climate, climate.driverSeat, { climate.driverSeat = it },
                { climate.changeDriver(-0.5f) }, { climate.changeDriver(0.5f) }, Alignment.Start,
            )
            FanCard(climate, Modifier.weight(1f).fillMaxHeight().padding(horizontal = 20.dp))
            if (climate.dualZone) {
                Zone(
                    "Yolcu", climate.passenger, climate, climate.passengerSeat, { climate.passengerSeat = it },
                    { climate.changePassenger(-0.5f) }, { climate.changePassenger(0.5f) }, Alignment.End,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
}

/** Bir bölge: dev sıcaklık, − / + ve (araçta varsa) koltuk ısıtma basamakları. */
@Composable
private fun Zone(
    title: String, temp: Float, climate: ClimateState, seat: Int, onSeat: (Int) -> Unit, onDown: () -> Unit, onUp: () -> Unit, align: Alignment.Horizontal,
) {
    val c = LocalPano.current
    val end = align == Alignment.End
    Column(Modifier.width(460.dp).fillMaxHeight(), horizontalAlignment = align, verticalArrangement = Arrangement.SpaceBetween) {
        Column(horizontalAlignment = align) {
            HyperLabel(title, size = 22.sp)
            Box(
                Modifier.padding(top = 6.dp).width(170.dp).height(3.dp)
                    .background(Brush.horizontalGradient(if (end) listOf(Color.Transparent, HyperRed) else listOf(HyperRed, Color.Transparent))),
            )
        }
        Row(Modifier.height(150.dp), verticalAlignment = Alignment.CenterVertically) {
            HyperText(
                panoramaTemp(temp, climate.step), if (climate.step >= 1f) 150.sp else 138.sp, if (climate.isOff) c.tertiary else c.text,
                spacing = -0.02f, weight = 0.045f, shadow = !climate.isOff,
            )
            Text("°C", color = HyperRed, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Top).padding(start = 18.dp, top = 10.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            StepKey(PanoIcons.Minus, "$title sıcaklığını düşür", c.text, onDown)
            StepKey(PanoIcons.Plus, "$title sıcaklığını artır", HyperRed, onUp)
        }
        if (climate.seatHeating) {
            Row(Modifier.height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                HyperLabel("Koltuk", Modifier.padding(end = 14.dp), size = 18.sp)
                // Yanan son basamağa yeniden dokunmak kapatır.
                for (level in 1..3) StepCell(level <= seat, 78.dp, "$title koltuk ısıtma $level") { onSeat(if (seat == level) 0 else level) }
            }
        }
    }
}

@Composable
private fun StepKey(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.width(170.dp).height(84.dp).clip(HyperSlant).background(HyperKeyBrush).border(2.dp, Color(0xFF3D3F4A), HyperSlant)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(40.dp)) }
}

/** Basamak: görünen eğik parça ince, dokunma alanı 60 birim yüksek. */
@Composable
private fun StepCell(on: Boolean, width: Dp, label: String, height: Dp = 34.dp, onClick: () -> Unit) {
    val c = LocalPano.current
    Box(
        Modifier.width(width).height(60.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.width(width - 4.dp).height(height).clip(HyperSlant).then(if (on) Modifier.background(HyperRedBrush) else Modifier.background(c.raised))
                .border(1.5.dp, if (on) Color.Transparent else c.hairline, HyperSlant),
        )
    }
}

/** Yarığın üstüne binen fan kartı; altında otomatik ve kapat. */
@Composable
private fun FanCard(climate: ClimateState, modifier: Modifier) {
    val c = LocalPano.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Column(
            Modifier.width(530.dp).height(200.dp).clip(HyperSlant).background(Brush.verticalGradient(listOf(Color(0xFA1B1C23), Color(0xFA0B0B0F)))).border(2.dp, HyperRed, HyperSlant),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(PanoIcons.Fan, contentDescription = null, tint = if (climate.isOff) c.tertiary else HyperRed, modifier = Modifier.size(52.dp))
                HyperLabel("Fan", Modifier.padding(start = 14.dp), size = 22.sp)
                HyperText(if (climate.isOff) "Kapalı" else climate.fan.toString(), if (climate.isOff) 34.sp else 64.sp, if (climate.isOff) c.tertiary else c.text, Modifier.padding(start = 20.dp))
            }
            Row(Modifier.padding(top = 10.dp)) {
                for (level in 1..7) StepCell(level <= climate.fan, 58.dp, "Fan $level", 40.dp) { climate.setFanLevel(level) }
            }
        }
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(
                Modifier.width(210.dp).height(76.dp).clip(HyperSlant).background(if (climate.auto) HyperRedBrush else HyperKeyBrush).border(2.dp, if (climate.auto) HyperRed else Color(0xFF3D3F4A), HyperSlant)
                    .toggleable(climate.auto, role = Role.Switch) { climate.auto = !climate.auto }.semantics { contentDescription = "Otomatik klima" },
                contentAlignment = Alignment.Center,
            ) { HyperLabel("Otomatik", Modifier.clearAndSetSemantics {}, if (climate.auto) Color.White else c.secondary, 20.sp) }
            Box(
                Modifier.width(210.dp).height(76.dp).clip(HyperSlant).background(HyperKeyBrush).border(2.dp, Color(0xFF3D3F4A), HyperSlant)
                    .clickable(role = Role.Button) { climate.powerOff() }.semantics { contentDescription = "Klimayı kapat" },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(PanoIcons.Power, contentDescription = null, tint = if (climate.isOff) c.tertiary else HyperRed, modifier = Modifier.size(28.dp))
                    HyperLabel("Kapat", Modifier.padding(start = 10.dp).clearAndSetSemantics {}, if (climate.isOff) c.tertiary else c.text, 20.sp)
                }
            }
        }
    }
}

/** Alttaki mod tuşu; açıkken kırmızı. [icon] null ise A/C yazısı. */
@Composable
private fun ModeKey(label: String, icon: ImageVector?, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPano.current
    val fg = if (on) Color.White else c.secondary
    Column(
        modifier.height(100.dp).clip(HyperKeyShape).background(if (on) HyperRedBrush else HyperKeyBrush).border(2.dp, if (on) Color(0xFFFF3D55) else Color(0xFF3D3F4A), HyperKeyShape)
            .toggleable(on, role = Role.Switch) { onClick() }.semantics { contentDescription = if (icon == null) "A/C" else label },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(40.dp))
        else HyperText("A/C", 32.sp, fg, Modifier.clearAndSetSemantics {})
        HyperLabel(label, Modifier.padding(top = 5.dp).clearAndSetSemantics {}, fg, 17.sp)
    }
}
