package app.pano.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.cluster.ClusterInstaller
import app.pano.launcher.cluster.ClusterInstaller.Status
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.Corner
import app.pano.launcher.ui.theme.corner

private enum class Ask(val text: String, val yes: String) {
    Install("Yeni tasarım araca kopyalanıp seçilecek. Eskisi silinmez. Araç P'de kalmalı.", "Kur"),
    Restart("Orta ekran ve gösterge yaklaşık bir dakika kapanır; hız ve ikazlar o sırada görünmez. Hemen yola çıkmayacaksan devam et.", "Yeniden başlat"),
    Remove("Pano göstergesi kaldırılır, BYD'nin kendi göstergesi gelir. Ardından yeniden başlatman gerekir.", "Kaldır"),
}

/** Gösterge tasarım paketinin güncellemesi ([ClusterInstaller]): yazan her adım ayrı onay ister. */
@Composable
internal fun ClusterPackageSettings() {
    val c = LocalPano.current
    val context = LocalContext.current
    val status by ClusterInstaller.status.collectAsState()
    val hasToken by ClusterInstaller.token.hasValue
    val hint by ClusterInstaller.token.hint
    val installed = remember(status) { ClusterInstaller.installed() }
    var ask by remember { mutableStateOf<Ask?>(null) }
    LaunchedEffect(Unit) { if (hasToken && status is Status.Idle) ClusterInstaller.check(context) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text(if (installed != null) "Araçtaki paket: $installed" else "Araçta Pano göstergesi yok", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        val s = status
        Text(
            when (s) {
                Status.Idle -> if (hasToken) "Denetlenmedi" else "Gelişmiş bölümüne gizli deponun anahtarını gir."
                is Status.Working -> "${s.text}…"
                is Status.UpToDate -> "Güncel: ${s.name}"
                is Status.Available -> "Yeni tasarım var: ${s.name}"
                is Status.NeedsRestart -> s.message
                is Status.Restarting -> s.message
                is Status.Failed -> s.message
            },
            color = c.secondary, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 3.dp),
        )
        if (s is Status.Available && s.notes.isNotBlank()) {
            Text(s.notes, color = c.secondary, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp))
        }
        val question = ask
        if (question != null) {
            Text(question.text, color = c.text, fontSize = 17.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 14.dp))
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp)) {
                SmallButton(question.yes, enabled = true, color = if (question == Ask.Remove) Accent.Red else Accent.Green) {
                    ask = null
                    when (question) {
                        Ask.Install -> ClusterInstaller.install(context)
                        Ask.Restart -> ClusterInstaller.restart(context)
                        Ask.Remove -> ClusterInstaller.remove(context)
                    }
                }
                SmallButton("Vazgeç", enabled = true, color = c.text) { ask = null }
            }
        } else Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp)) {
            if (s is Status.Available) SmallButton("Güncelle", enabled = true, color = Accent.Green) { ask = Ask.Install }
            if (s is Status.NeedsRestart) SmallButton("Göstergeyi yeniden başlat", enabled = true, color = Accent.Green) { ask = Ask.Restart }
            else SmallButton("Denetle", enabled = hasToken && s !is Status.Working && s !is Status.Restarting, color = c.text) { ClusterInstaller.check(context) }
        }
    }
    Divider()
    Expandable("Gelişmiş: gösterge") {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 18.dp)) {
            Text(if (hasToken) "Gizli deponun anahtarı kayıtlı ($hint)" else "Gizli deponun anahtarı", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            TokenField(hasToken)
            Text(
                "GitHub › Settings › Developer settings › Fine-grained tokens. Yalnızca \"pano-devir-ozel\" deposunu seç, " +
                    "Contents: Read-only ver. Anahtar bu cihazda şifreli saklanır. Kurulum için aracın kablosuz ADB'si açık olmalı.",
                color = c.secondary, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 12.dp),
            )
            if (installed != null) Row(Modifier.padding(top = 16.dp)) {
                SmallButton("BYD göstergesine dön", enabled = status !is Status.Working && status !is Status.Restarting, color = Accent.Red) { ask = Ask.Remove }
            }
        }
    }
}

@Composable
private fun TokenField(hasToken: Boolean) {
    val c = LocalPano.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var draft by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        BasicTextField(
            value = draft, onValueChange = { draft = it.trim() }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            textStyle = TextStyle(color = c.text, fontSize = 18.sp * LocalTextScale.current), cursorBrush = SolidColor(c.text),
            modifier = Modifier.weight(1f).height(60.dp).clip(corner(Corner.Control, 16.dp)).background(c.raised)
                .semantics { contentDescription = "Gizli deponun anahtarı" },
            decorationBox = { field ->
                Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                    if (draft.isEmpty()) Text(if (hasToken) "Değiştir" else "github_pat_… yapıştır", color = c.tertiary, fontSize = 18.sp, maxLines = 1)
                    field()
                }
            },
        )
        SmallButton("Kaydet", enabled = draft.isNotEmpty(), color = c.text) {
            ClusterInstaller.token.set(context, draft)
            focus.clearFocus()
            draft = ""
            ClusterInstaller.check(context)
        }
        if (hasToken) SmallButton("Sil", enabled = true, color = Accent.Red) { ClusterInstaller.token.clear(context) }
    }
}
