package app.pano.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.update.HomeSwitch

/** Güncelleme bittikten sonra Pano'yu yeniden varsayılan ana ekran yapma önerisi ([HomeSwitch]). */
@Composable
fun HomeReturnPrompt() {
    val ask by HomeSwitch.askReturn
    if (!ask) return
    val context = LocalContext.current
    val colors = LocalPano.current
    DesignCanvas {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(720.dp).clip(RoundedCornerShape(28.dp)).background(colors.raised).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Pano güncellendi", color = colors.text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Güncelleme için ana ekran araca verilmişti. Açılan listeden Pano'yu yeniden seç.",
                    color = colors.secondary, fontSize = 20.sp, lineHeight = 27.sp,
                )
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PromptButton("Ana ekranı seç", Accent.Green) { HomeSwitch.openSettings(context) }
                    PromptButton("Şimdi değil", colors.text) { HomeSwitch.dismiss(context) }
                }
            }
        }
    }
}

@Composable
private fun PromptButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.height(76.dp).clip(RoundedCornerShape(20.dp)).background(LocalPano.current.background)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = color, fontSize = 21.sp, fontWeight = FontWeight.SemiBold) }
}
