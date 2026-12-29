package app.pano.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.Corner
import app.pano.launcher.ui.theme.corner
import app.pano.launcher.vehicle.ChargeReminder

/** Akşam şarj uyarısı ([ChargeReminder]); kapatılana, şarj başlayana ya da araç hareket edene kadar durur. */
@Composable
fun ChargeReminderCard() {
    val percent = ChargeReminder.percent.collectAsState().value ?: return
    val context = LocalContext.current
    val colors = LocalPano.current
    DesignCanvas(portraitAware = true) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Row(
                Modifier.width(760.dp).height(148.dp)
                    .surface(corner(Corner.Panel, 30.dp), colors.card, colors.isDark, colors.hairline, elevation = 28.dp)
                    .padding(start = 26.dp, end = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Box(Modifier.size(80.dp).clip(corner(Corner.Control, 22.dp)).background(Accent.Red), contentAlignment = Alignment.Center) {
                    Icon(PanoIcons.Bolt, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Batarya %$percent", color = colors.text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                    Text("Aracı şarja takmayı unutma.", color = colors.secondary, fontSize = 21.sp)
                }
                RoundIconButton(
                    PanoIcons.Close, "Şarj uyarısını kapat", { ChargeReminder.dismiss(context) },
                    background = colors.raised, tint = colors.text, size = 72.dp, iconSize = 28.dp,
                )
            }
        }
    }
}
