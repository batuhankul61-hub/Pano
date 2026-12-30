package app.pano.launcher.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.pano.launcher.settings.LayoutStyle
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.VisualTheme
import app.pano.launcher.ui.DesignCanvas
import app.pano.launcher.ui.ClearBarHeight
import app.pano.launcher.ui.ClearChargeHeight
import app.pano.launcher.ui.ClearPortraitBarHeight
import app.pano.launcher.ui.HyperPortraitBarHeight
import app.pano.launcher.ui.LocalPortrait
import app.pano.launcher.ui.PanoIcons
import app.pano.launcher.ui.theme.LocalPano

/**
 * Dock düğmesinin işi: oturum açıksa kapatır; anahtar yoksa ayarlara yönlendirir ([onNeedKey]);
 * mikrofon izni yoksa ister, verilince başlatır.
 */
@Composable
fun rememberAssistantLauncher(onNeedKey: () -> Unit): () -> Unit {
    val context = LocalContext.current
    AssistantKey.load(context)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) PanoAssistant.start(context)
        else Toast.makeText(context, "Pano Asistan için mikrofon izni gerekli", Toast.LENGTH_SHORT).show()
    }
    return remember(context) {
        {
            when {
                PanoAssistant.isActive -> PanoAssistant.stop()
                !AssistantKey.hasKey.value -> {
                    Toast.makeText(context, "Önce Pano Asistan için API anahtarını gir", Toast.LENGTH_SHORT).show()
                    onNeedKey()
                }
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                    PanoAssistant.start(context)
                else -> permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
}

/**
 * Asistan açıkken ekranın altında, dock'un üstünde görünen büyük ve sade gösterge: ne yaptığı
 * (dinliyor / düşünüyor / konuşuyor), duyduğu ve cevabı, ✕ ile kapatma. İskelet her temada aynı,
 * görünüm temadan ([assistantSkin]); sürüşte de kullanılabilir (yalnızca okunur, büyük ✕).
 */
@Composable
fun AssistantOverlay() {
    val live by PanoAssistant.ui.collectAsState()
    val visible = live.phase != AssistantPhase.Idle
    // Kapanırken panel boşalmasın: son görünen durum geçiş bitene kadar kalır.
    val last = remember { arrayOf(live) }
    if (visible) last[0] = live
    val skin = assistantSkin()
    val style = LocalStyle.current
    DesignCanvas(portraitAware = style.layout == LayoutStyle.Ufuk) {
        val portrait = LocalPortrait.current
        val bottom = when {
            style.look == VisualTheme.Clear -> (if (portrait) ClearPortraitBarHeight else ClearBarHeight) + ClearChargeHeight + 16.dp
            !portrait -> 150.dp
            style.look == VisualTheme.HyperX -> HyperPortraitBarHeight + 24.dp
            else -> 208.dp
        }
        Box(Modifier.fillMaxSize().padding(bottom = bottom), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(visible, enter = skin.enter, exit = skin.exit) {
                Panel(last[0], skin, if (portrait) 852.dp else 980.dp)
            }
        }
    }
}

@Composable
private fun Panel(ui: AssistantUi, skin: AssistantSkin, width: Dp) {
    val c = LocalPano.current
    val (title, target) = when (ui.phase) {
        AssistantPhase.Connecting -> "Bağlanıyor…" to skin.think
        AssistantPhase.Listening -> "Dinliyorum" to skin.listen
        AssistantPhase.Thinking -> "Düşünüyorum…" to skin.think
        AssistantPhase.Speaking -> "Konuşuyor" to skin.speak
        AssistantPhase.Error -> "Bağlanamadım" to skin.fail
        AssistantPhase.Idle -> "" to skin.listen
    }
    val color by animateColorAsState(target, tween(200), label = "asistan rengi")
    val failed = ui.phase == AssistantPhase.Error
    val line = when {
        failed -> ui.error.orEmpty()
        ui.reply.isNotEmpty() && ui.phase != AssistantPhase.Listening -> ui.reply
        ui.heard.isNotEmpty() -> "“${ui.heard}”"
        ui.phase == AssistantPhase.Listening -> "Klima, navigasyon, müzik ya da araç durumu için konuş"
        else -> ""
    }
    Row(
        // Gündüz beyaz kartların üstünde ayrışsın.
        Modifier.width(width).then(if (c.isDark) Modifier else Modifier.shadow(24.dp, skin.shape)).clip(skin.shape).background(skin.fill).drawBehind { skin.decor(this, color) }.border(skin.edge, skin.shape)
            // Göstergeye dokunmak arkadaki haritaya geçmesin.
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .padding(horizontal = skin.side, vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        Orb(ui, color, skin.orb)
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
            if (line.isNotEmpty()) {
                Text(
                    line, color = c.secondary, fontSize = 22.sp, lineHeight = 28.sp,
                    // Hata nedeni kesilmesin: Google'ın metni de sığsın.
                    maxLines = if (failed) 5 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Box(
            Modifier.size(88.dp).clip(skin.key).background(skin.keyFill).then(skin.keyEdge?.let { Modifier.border(it, skin.key) } ?: Modifier)
                .clickable(role = Role.Button, onClickLabel = "Asistanı kapat") { PanoAssistant.stop() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(PanoIcons.Close, contentDescription = "Asistanı kapat", tint = c.text, modifier = Modifier.size(36.dp))
        }
    }
}

/** Duruma göre renk alan, sesle büyüyüp küçülen simge; biçimi temadan. */
@Composable
private fun Orb(ui: AssistantUi, color: Color, shape: Shape) {
    val target = when (ui.phase) {
        AssistantPhase.Listening -> 1f + (ui.level * 8f).coerceAtMost(0.35f)
        AssistantPhase.Speaking -> 1.15f
        AssistantPhase.Thinking -> 0.92f
        else -> 1f
    }
    val s by animateFloatAsState(target, tween(140), label = "asistan seviyesi")
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(104.dp).scale(s).clip(shape).background(color.copy(alpha = 0.28f)))
        Box(Modifier.size(68.dp).clip(shape).background(color), contentAlignment = Alignment.Center) {
            // Açık renkli zeminde koyu simge.
            Icon(PanoIcons.Assistant, contentDescription = null, tint = if (color.luminance() > 0.4f) Color(0xFF111316) else Color.White, modifier = Modifier.size(32.dp))
        }
    }
}
