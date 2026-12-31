package app.pano.launcher.ui

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import app.pano.launcher.Launch
import app.pano.launcher.assistant.PanoAssistant
import app.pano.launcher.assistant.AssistantKey
import app.pano.launcher.media.MediaHub
import app.pano.launcher.cluster.CLUSTER_ZOOM_MAX
import app.pano.launcher.cluster.ClusterMap
import app.pano.launcher.navigation.ClusterNav
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.MapContrast
import app.pano.launcher.settings.MapNightStyle
import app.pano.launcher.settings.MapStyle
import app.pano.launcher.settings.MapTextSize
import app.pano.launcher.settings.RouteColor
import app.pano.launcher.settings.Settings
import app.pano.launcher.ui.theme.Corner
import app.pano.launcher.ui.theme.corner
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.linkColor

private val VERSION get() = "${app.pano.launcher.update.Updater.currentName} (${app.pano.launcher.update.Updater.currentCode})"

/** Ayarlar ekranının bölümleri. Soldaki listede bu sırayla görünür. */
private enum class SettingsSection(val title: String, val icon: ImageVector) {
    Appearance("Görünüm", PanoIcons.Display),
    Map("Harita", PanoIcons.Map),
    System("Ekran ve sistem", PanoIcons.Sun),
    Car("Araç", PanoIcons.Car),
    Messages("Bildirim ve asistan", PanoIcons.Message),
    Update("Güncelleme", PanoIcons.Sync),
}

/**
 * Solda bölüm listesi, sağda seçili bölümün ayarları. Geniş ve basık alanda
 * başlık listenin üstünde durur ki sağdaki alan kartın boyunu tam kullansın; dar alanda en üstte.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(SettingsSection.Appearance) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sideHeader = maxWidth > 1250.dp
        val navWidth = if (sideHeader) 300.dp else if (maxWidth > 900.dp) 250.dp else 214.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (!sideHeader) ScreenHeader("Ayarlar", onBack)
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.width(navWidth).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (sideHeader) ScreenHeader("Ayarlar", onBack)
                    SectionList(section, { section = it }, Modifier.weight(1f).fillMaxWidth())
                }

                if (section == SettingsSection.Appearance) {
                    ThemePicker(Modifier.weight(1f).fillMaxHeight())
                } else {
                    // Her bölüm kendi kaydırma durumuyla açılır (bölüm değişince en üstten başlar).
                    key(section) {
                        Column(
                            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            when (section) {
                                SettingsSection.Appearance -> {}
                                SettingsSection.Map -> MapSection()
                                SettingsSection.System -> SystemSection()
                                SettingsSection.Car -> CarSection()
                                SettingsSection.Messages -> MessagesSection()
                                SettingsSection.Update -> {
                                    Group("Pano güncellemesi") { UpdateSettings() }
                                    val context = LocalContext.current
                                    if (remember { app.pano.launcher.cluster.ClusterInstaller.relevant(context) }) {
                                        Group("Gösterge tasarımı") { ClusterPackageSettings() }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** HyperX'te seçili tuş: beyaz yazı okunsun diye temanın kırmızısından koyu. */
private val HyperSelectedBrush = Brush.verticalGradient(listOf(Color(0xFFD3152F), Color(0xFFA30D20)))

/**
 * Bölüm listesi temanın şekil diliyle çizilir: HyperX'te klavye
 * tuşu, diğerlerinde yumuşak köşeli kart. Satırlar alana yayılır (en az 60 birim).
 */
@Composable
private fun SectionList(selected: SettingsSection, onSelect: (SettingsSection) -> Unit, modifier: Modifier) {
    val c = LocalPano.current
    val sections = SettingsSection.entries
    BoxWithConstraints(modifier) {
        val gap = if (c.hyper) 10.dp else 6.dp
        val rowH = ((maxHeight - gap * (sections.size - 1)) / sections.size).coerceIn(60.dp, 78.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(gap)) {
            sections.forEach { s ->
                val on = s == selected
                val look = when {
                    c.hyper -> Modifier.clip(HyperKeyShape).background(if (on) HyperSelectedBrush else HyperKeyBrush)
                        .border(2.dp, if (on) HyperRed else c.hairline, HyperKeyShape)
                    else -> {
                        val shape = corner(Corner.Control, 20.dp)
                        if (on) Modifier.surface(shape, c.raised, c.isDark, c.hairline, elevation = 8.dp) else Modifier.clip(shape)
                    }
                }
                val tint = when {
                    c.hyper -> if (on) Color.White else c.secondary
                    c.accent != null -> c.accent
                    else -> if (on) c.text else c.secondary
                }
                Row(
                    Modifier.fillMaxWidth().height(rowH).then(look)
                        .clickable(role = Role.Tab) { onSelect(s) }
                        .semantics { this.selected = on }
                        .padding(start = 18.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(s.icon, contentDescription = null, tint = tint, modifier = Modifier.size(30.dp))
                    Text(
                        s.title, color = if (on) c.text else c.secondary, fontSize = 18.sp, lineHeight = 22.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2,
                        modifier = Modifier.padding(start = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MapSection() {
    val style = LocalStyle.current
    val nightOnly = style.look.nightOnly
    Group("Okunabilirlik") {
        OptionRow("Yazı boyutu") {
            Segmented(MapTextSize.entries.map { it.label }, style.mapText.ordinal, { i ->
                Settings.update { it.copy(mapText = MapTextSize.entries[i]) }
            }, Modifier.width(440.dp))
        }
        Divider()
        OptionRow("Kontrast") {
            Segmented(MapContrast.entries.map { it.label }, style.mapContrast.ordinal, { i ->
                Settings.update { it.copy(mapContrast = MapContrast.entries[i]) }
            }, Modifier.width(440.dp))
        }
        Divider()
        OptionRow("Rota rengi") {
            // Gece temalarında ilk seçenek temanın kendi rota rengini çizer (bkz. drawRoute).
            Segmented(RouteColor.entries.map { if (nightOnly && it == RouteColor.Blue) "Tema" else it.label }, style.routeColor.ordinal, { i ->
                Settings.update { it.copy(routeColor = RouteColor.entries[i]) }
            }, Modifier.width(440.dp))
        }
    }
    Group("Harita stili") {
        if (nightOnly) {
            InfoRow("${style.look.label} haritası", "Bu temanın kendi gece haritası var; stil seçilmez.")
        } else {
            OptionRow("Gündüz") {
                Segmented(MapStyle.entries.map { it.label }, style.map.ordinal, { i ->
                    Settings.update { it.copy(map = MapStyle.entries[i]) }
                }, Modifier.width(440.dp))
            }
            Divider()
            OptionRow("Gece") {
                Segmented(MapNightStyle.entries.map { it.label }, style.mapNight.ordinal, { i ->
                    Settings.update { it.copy(mapNight = MapNightStyle.entries[i]) }
                }, Modifier.width(440.dp))
            }
        }
    }
}

@Composable
private fun SystemSection() {
    val style = LocalStyle.current
    val context = LocalContext.current
    // Hızlı ayarlar kartının ekran bölümü (parlaklık, ekranı kapat, bağlantılar).
    QuickSettingsScreen(scroll = false, part = QuickPart.Screen, onClose = {})
    Group("Sistem") {
        val everywhere = app.pano.launcher.system.SystemBars.canApplyGlobal(context)
        SwitchRowSetting(
            "Sistem çubuklarını gizle",
            if (everywhere) "Her yerde gizli; görmek için ekran kenarından kaydır" else "Yalnızca Pano'da gizler",
            style.hideSystemBar,
            detail = if (everywhere) null
            else "Diğer uygulamalarda da gizlemek için bilgisayardan bir kez:\nadb shell pm grant app.pano.launcher android.permission.WRITE_SECURE_SETTINGS",
        ) { on -> Settings.update { it.copy(hideSystemBar = on) } }
        Divider()
        var keyboard by remember { mutableStateOf(app.pano.launcher.keyboard.PanoKeyboard.isOn(context)) }
        SwitchRowSetting(
            "Pano klavyesi",
            "Türkçe klavye; dokunarak ya da harflerin üstünden kaydırarak yazılır",
            keyboard,
        ) { on -> keyboard = app.pano.launcher.keyboard.PanoKeyboard.set(context, on) }
        Divider()
        LinkRow("Android ayarları", "Wi-Fi, Bluetooth, ses, ekran") { Launch.settings(context) }
        Divider()
        LinkRow("Varsayılan ana ekran", "Pano'yu ana ekran olarak seç") {
            Launch.intent(context, Intent(AndroidSettings.ACTION_HOME_SETTINGS))
        }
    }
}

@Composable
private fun CarSection() {
    val style = LocalStyle.current
    Group("Sürüş güvenliği") {
        SwitchRowSetting(
            "Sürüşte kısıtla",
            "Araç hareket ederken Uygulamalar, Ayarlar ve videoyu kilitler",
            style.drivingLock,
        ) { on -> Settings.update { it.copy(drivingLock = on) } }
    }
    Group("Araç komutları") {
        SwitchRowSetting(
            "Araca komut gönder (deneysel)",
            "Yalnızca park halinde çalışır",
            style.vehicleCommands,
            detail = "Sürüş modunu, rejen seviyesini, koltuk ve direksiyon ısıtmasını değiştirmeye izin verir. Araçta henüz denenmedi.",
        ) { on -> Settings.update { it.copy(vehicleCommands = on) } }
        if (style.vehicleCommands) DriveCommandRows()
    }
    Group("Şarj") {
        SwitchRowSetting(
            "Akşam şarj uyarısı",
            "19.00'dan sonra araç P'deyken ve şarj olmuyorken bir kez hatırlatır",
            style.chargeReminder,
        ) { on -> Settings.update { it.copy(chargeReminder = on) } }
        if (style.chargeReminder) {
            Divider()
            val limits = app.pano.launcher.vehicle.ChargeReminder.LIMITS
            ChoiceRowSetting(
                "Uyarı sınırı", "Batarya bu yüzdede ya da altındayken", limits.map { "%$it" }, limits.indexOf(style.chargeReminderPercent),
            ) { i -> Settings.update { it.copy(chargeReminderPercent = limits[i]) } }
        }
    }
    Group("Sürücü göstergesi") {
        ClusterMapSetting()
        Divider()
        ClusterRouteSetting()
        Divider()
        ClusterZoomSetting()
        Divider()
        ClusterGuidanceSetting()
    }
    // Kapı kilidi, koltuk ve direksiyon ısıtma: yalnızca araçtan okunabiliyorsa çizilir.
    QuickSettingsScreen(scroll = false, part = QuickPart.Vehicle, onClose = {})
    Group("Geliştirici") { DeveloperSettings() }
}

@Composable
private fun MessagesSection() {
    val style = LocalStyle.current
    val context = LocalContext.current
    val access = MediaHub.hasAccess(context)
    Group("Bildirimler") {
        // Erişim açıkken ayar ekranına gitmeye gerek yok; BYD o ekranı açmıyor ("IVI sistemi bu işlemi desteklemiyor").
        if (access) InfoRow("Bildirim erişimi", "Açık · çalan şarkı gösteriliyor")
        else {
            LinkRow("Bildirim erişimi", "Kapalı · çalan şarkı ve mesajlar görünmez") { Launch.notificationAccess(context) }
            Detail(
                "Ayar ekranı açılmazsa bilgisayardan bir kez:\n" +
                    "adb shell cmd notification allow_listener app.pano.launcher/app.pano.launcher.media.MediaListenerService",
            )
        }
        Divider()
        SwitchRowSetting(
            "Mesaj bildirimlerini göster",
            "WhatsApp ve SMS ekranın üstünde kısa süre görünür",
            style.showMessages,
        ) { on -> Settings.update { it.copy(showMessages = on) } }
        Divider()
        val apps = remember { app.pano.launcher.messages.MessageSources.installedApps(context) }
        InfoRow("Mesaj kaynağı", app.pano.launcher.messages.MessageSources.statusText(access, apps))
    }
    Group("Pano Asistan") {
        AssistantKeySettings()
        Divider()
        VoiceKeySetting()
        Divider()
        ContactHintSetting()
    }
    Group("Konuşma günlüğü") { AssistantLogSettings() }
    Group("Müzik klipleri") { ClipKeySettings() }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalPano.current
    Column {
        Text(
            title, color = colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 20.dp, bottom = 10.dp),
        )
        Column(
            Modifier.fillMaxWidth().surface(corner(Corner.Control, 26.dp), colors.card, colors.isDark, colors.hairline),
            content = content,
        )
    }
}

/**
 * Gemini API anahtarı. Kullanıcı kendisi girer; anahtar yalnızca bu cihazda şifreli saklanır
 * ([AssistantKey]) ve ekranda hiçbir zaman tamamı gösterilmez.
 */
@Composable
private fun AssistantKeySettings() {
    val colors = LocalPano.current
    val context = LocalContext.current
    AssistantKey.load(context)
    val hasKey by AssistantKey.hasKey
    val hint by AssistantKey.hint
    var draft by remember { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text("Gemini API anahtarı", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(
            if (hasKey) "Kayıtlı ($hint). Dock'taki Pano Asistan düğmesiyle konuş."
            else "Anahtar yok. aistudio.google.com → Get API key ile al, kopyala ve Yapıştır'a bas.",
            color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 3.dp),
        )
        val lastError by PanoAssistant.lastError.collectAsState()
        lastError?.let { Text("Son hata: $it", color = Accent.Red, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp)) }
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it.trim() },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                textStyle = TextStyle(color = colors.text, fontSize = 18.sp * LocalTextScale.current),
                cursorBrush = SolidColor(colors.text),
                modifier = Modifier.weight(1f).height(60.dp).clip(corner(Corner.Control, 16.dp)).background(colors.raised)
                    .semantics { contentDescription = "Gemini API anahtarı" },
                decorationBox = { field ->
                    Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) Text(if (hasKey) "Değiştir" else "Anahtarı yapıştır", color = colors.tertiary, fontSize = 18.sp, maxLines = 1)
                        field()
                    }
                },
            )
            // Bazı araç klavyelerinde (BYD) alanın kendi "Yapıştır" menüsü çıkmıyor: panodan doğrudan al.
            if (draft.isEmpty()) SmallButton("Yapıştır", enabled = true, color = colors.text) {
                val key = clipboardText(context)?.filterNot { it.isWhitespace() }.orEmpty()
                when {
                    key.isEmpty() ->
                        android.widget.Toast.makeText(context, "Panoda metin yok. Anahtarı önce bu cihazda kopyala.", android.widget.Toast.LENGTH_LONG).show()
                    else -> {
                        AssistantKey.set(context, key)
                        focus.clearFocus()
                        val warn = if (!app.pano.launcher.assistant.LiveProtocol.looksLikeKey(key)) " Bu bir Gemini anahtarına benzemiyor, kontrol et." else ""
                        android.widget.Toast.makeText(context, "Anahtar kaydedildi (••••${key.takeLast(4)}).$warn", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
            else SmallButton("Kaydet", enabled = true, color = colors.text) {
                AssistantKey.set(context, draft)
                focus.clearFocus()
                draft = ""
            }
            if (hasKey) SmallButton("Sil", enabled = true, color = Accent.Red) { AssistantKey.clear(context) }
        }
    }
    Detail(
        "Ses yalnızca düğmeye basınca açılır ve Google'a (Gemini Live) gider. Konuşma günlüğü açık değilse kayıt tutulmaz. " +
            "Kullanım Google hesabına ücretlendirilir. Anahtar bu cihazda şifreli saklanır.",
    )
}

/** Şafak'ın müzik ekranındaki YouTube klipleri için arama anahtarı ([app.pano.launcher.media.ClipFinder]). */
@Composable
private fun ClipKeySettings() {
    val colors = LocalPano.current
    val context = LocalContext.current
    val key = app.pano.launcher.media.ClipFinder.key
    LaunchedEffect(Unit) { key.load(context) }
    val has by key.hasValue
    val hint by key.hint
    var draft by remember { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text("YouTube anahtarı", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(
            if (has) "Kayıtlı ($hint). Şafak temasının müzik ekranında, araç P'deyken Klibi oynat'a dokun."
            else "Anahtar yok. console.cloud.google.com'da YouTube Data API v3'ü aç, bir API anahtarı oluştur.",
            color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 3.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicTextField(
                value = draft, onValueChange = { v -> draft = v.filterNot { it.isWhitespace() } }, singleLine = true,
                // Araçta elle yazılıyor (39 karakter): yazılırken görünür, kaydedilince yalnızca son 4 karakteri.
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                textStyle = TextStyle(color = colors.text, fontSize = 18.sp * LocalTextScale.current),
                cursorBrush = SolidColor(colors.text),
                modifier = Modifier.weight(1f).height(60.dp).clip(corner(Corner.Control, 16.dp)).background(colors.raised).semantics { contentDescription = "YouTube anahtarı" },
                decorationBox = { field ->
                    Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) Text(if (has) "Değiştir" else "Anahtarı yaz ya da yapıştır", color = colors.tertiary, fontSize = 18.sp, maxLines = 1)
                        field()
                    }
                },
            )
            if (draft.isEmpty()) SmallButton("Yapıştır", enabled = true, color = colors.text) {
                val v = clipboardText(context)?.filterNot { it.isWhitespace() }.orEmpty()
                if (v.isEmpty()) android.widget.Toast.makeText(context, "Panoda metin yok.", android.widget.Toast.LENGTH_LONG).show()
                else key.set(context, v)
            } else SmallButton("Kaydet", enabled = true, color = colors.text) {
                key.set(context, draft)
                focus.clearFocus()
                draft = ""
            }
            if (has) SmallButton("Sil", enabled = true, color = Accent.Red) { key.clear(context) }
        }
    }
    Detail(
        "Klip ararken Google'a yalnızca parça ve sanatçı adı gider; klibi YouTube oynatır, reklam çıkabilir ve mobil internet harcar. " +
            "Günde en çok 100 arama yapılabilir. Kullanınca YouTube Hizmet Şartları (youtube.com/t/terms) ve Google Gizlilik Politikası (policies.google.com/privacy) geçerlidir. " +
            "Anahtar bu cihazda şifreli saklanır.",
    )
}

/** Rehberdeki adlar asistana tanıtılsın mı ([app.pano.launcher.assistant.ContactHints]). */
@Composable
private fun ContactHintSetting() {
    val context = LocalContext.current
    app.pano.launcher.assistant.ContactHints.init(context)
    val on by app.pano.launcher.assistant.ContactHints.enabled
    SwitchRowSetting(
        "Rehberdeki adları tanısın",
        "Kişi adları, numaralar olmadan, konuşma başında Google'a gider",
        on,
    ) { app.pano.launcher.assistant.ContactHints.setEnabled(context, it) }
}

/**
 * Direksiyondaki sesli asistan tuşu Pano Asistan'ı açsın mı. Kapalıyken (ya da API anahtarı yokken)
 * tuş aracın kendi asistanını açar. Ayrıntı: [app.pano.launcher.assistant.VoiceKey].
 */
@Composable
private fun VoiceKeySetting() {
    val context = LocalContext.current
    app.pano.launcher.assistant.VoiceKey.init(context)
    val on by app.pano.launcher.assistant.VoiceKey.enabled
    val hasKey by AssistantKey.hasKey
    SwitchRowSetting(
        "Direksiyondaki sesli asistan tuşu",
        when {
            !on -> "Kapalı: tuş aracın kendi asistanını açar."
            !hasKey -> "Açık, ama API anahtarı girilene kadar tuş aracın kendi asistanını açar."
            else -> "Tuş Pano Asistan'ı açar ve kapatır. Aracın kendi asistanı ekrandaki mikrofon düğmesinden açılır."
        },
        on,
    ) { app.pano.launcher.assistant.VoiceKey.setEnabled(context, it) }
}

/**
 * Konuşma günlüğü: açılıp kapatılır, son konuşmalar burada okunur. Asistanın neden "bilmiyorum /
 * erişimim yok" dediğini görmek için araç çağrılarının sonuçları da yazılır. Yalnızca bu cihazda.
 */
@Composable
private fun AssistantLogSettings() {
    val colors = LocalPano.current
    val context = LocalContext.current
    app.pano.launcher.assistant.ConversationLog.init(context)
    val enabled by app.pano.launcher.assistant.ConversationLog.enabled
    var open by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }

    SwitchRowSetting(
        "Konuşmaları kaydet",
        "Söylediklerin, cevaplar ve asistanın kullandığı araçların sonuçları yalnızca bu cihazda saklanır.",
        enabled,
    ) { app.pano.launcher.assistant.ConversationLog.setEnabled(context, it) }
    Divider()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Son konuşmalar", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        SmallButton(if (open) "Gizle" else "Göster", enabled = true, color = colors.text) { open = !open; reload++ }
        SmallButton("Temizle", enabled = true, color = Accent.Red) {
            app.pano.launcher.assistant.ConversationLog.clear { reload++ }
            text = ""
        }
    }
    if (open) {
        // Dosya okuma arka planda; açıkken birkaç saniyede bir tazelenir (yeni oturum düşsün diye).
        androidx.compose.runtime.LaunchedEffect(reload) {
            while (true) {
                text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.pano.launcher.assistant.ConversationLog.tail()
                }
                kotlinx.coroutines.delay(3_000)
            }
        }
        val scroll = rememberScrollState()
        // Yeni satırlar altta: açılınca ve metin değişince en alta in.
        androidx.compose.runtime.LaunchedEffect(text) { scroll.scrollTo(scroll.maxValue) }
        Box(
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 20.dp).fillMaxWidth().height(380.dp)
                .clip(corner(Corner.Control, 16.dp)).background(colors.raised)
                .verticalScroll(scroll).padding(16.dp),
        ) {
            Text(
                text?.takeIf { it.isNotBlank() } ?: if (text == null) "Yükleniyor…"
                else if (enabled) "Henüz kayıt yok. Asistanla konuşunca burada görünür."
                else "Kayıt yok. Yukarıdan \"Konuşmaları kaydet\"i aç.",
                color = colors.text, fontSize = 14.sp, lineHeight = 20.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            )
        }
    }
}

/** Panodaki düz metin; yoksa ya da okunamazsa null. Değer loglanmaz (API anahtarı olabilir). */
private fun clipboardText(context: android.content.Context): String? = runCatching {
    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
    val clip = cm?.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    clip.getItemAt(0).coerceToText(context)?.toString()
}.getOrNull()

@Composable
internal fun SmallButton(label: String, enabled: Boolean, color: Color, onClick: () -> Unit) {
    val colors = LocalPano.current
    Box(
        Modifier.height(60.dp).clip(corner(Corner.Control, 16.dp)).background(colors.raised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) color else colors.tertiary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Divider() {
    Box(Modifier.padding(start = 24.dp).fillMaxWidth().height(1.dp).background(LocalPano.current.hairline))
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    val colors = LocalPano.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.Normal, modifier = Modifier.padding(top = 3.dp))
        }
        Icon(PanoIcons.ChevronRight, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(20.dp))
    }
}

/** Göstergenin ortasında bilgi mi, Pano'nun haritası mı ([ClusterMap]). "Harita" seçimi haritayı açar, "Bilgi" kapatır. Vitesten bağımsızdır; yalnızca araç kapandığı için gittiyse kendiliğinden geri gelir. */
@Composable
private fun ClusterMapSetting() {
    val context = LocalContext.current
    val status by ClusterMap.status.collectAsState()
    ChoiceRowSetting(
        "Göstergenin ortası (deneysel)",
        when (status.phase) {
            ClusterMap.Phase.Off -> status.message ?: "Bilgi: göstergenin kendi ekranı. Harita: Pano'nun haritası"
            ClusterMap.Phase.Waiting -> "Harita bekliyor: hız okunuyor ve uyarı yoksa kendiliğinden gelecek"
            ClusterMap.Phase.Connecting -> "Bağlanılıyor… Ekranda ADB izni sorulursa onayla"
            ClusterMap.Phase.Opening -> "Açılıyor…"
            ClusterMap.Phase.Shown ->
                if (status.warningsReadable == true) status.notice?.let { "Göstergede · $it" } ?: "Göstergede" else "Göstergede · araç uyarıları okunamıyor, uyarıda kendiliğinden kapanmaz"
            ClusterMap.Phase.Closing -> status.message ?: "Aracın göstergesi geri getiriliyor…"
        },
        listOf("Bilgi", "Harita"),
        if (status.phase != ClusterMap.Phase.Off && status.phase != ClusterMap.Phase.Closing) 1 else 0,
        detail = "Harita her viteste açık kalır. Hız 3 saniyeden uzun okunamazsa, araç fren ya da arıza gibi bir uyarı verirse, Pano kapanırsa ya da hata olursa aracın kendi göstergesi geri gelir; sonra elle açman gerekir. Harita açıkken aracı kapatırsan sonraki açılışta kendiliğinden gelir. Düşük şarj ve tanınmayan ikaz kodları haritayı kapatmaz, yalnızca yazılır. " +
            "Aracın kablosuz ADB'si açık olmalı; Pano onu kendisi açmaz. İlk açılışta Android izin sorar. " +
            "Harita göstergedeyken ADB'yi kapatma: geri dönüş ona bağlı. ADB açıkken aynı ağdaki cihazlar da bağlanmayı deneyebilir; tanımadığın izin isteğini onaylama.",
    ) { i -> if (i == 1) ClusterMap.start(context) else ClusterMap.stop("Kapatıldı") }
}

/** Rota başlayınca haritanın kendiliğinden gelmesi ([app.pano.launcher.cluster.ClusterRoute]). Vites koşulu bilerek yok. */
@Composable
private fun ClusterRouteSetting() {
    SwitchRowSetting(
        "Rota başlayınca harita gelsin (deneysel)", "Rota bitince göstergenin kendi ekranı geri gelir", LocalStyle.current.clusterMapOnRoute,
        detail = "Yalnızca Pano'da başlattığın rotada çalışır. Harita, hız okunup uyarı olmadığı görüldükten sonra birkaç saniye içinde gelir. " +
            "Rota sürerken haritayı kapatırsan aynı rotada yeniden açılmaz. Elle açtığın harita rota bitince de kalır. Aracın kablosuz ADB'si açık olmalı.",
    ) { on -> Settings.update { it.copy(clusterMapOnRoute = on) } }
}

/** Yalnızca göstergedeki haritanın yakınlığı; ana ekrandaki haritanın kendi +/− düğmeleri var. Harita göstergedeyken hemen uygulanır. */
@Composable
private fun ClusterZoomSetting() {
    val colors = LocalPano.current
    val steps = LocalStyle.current.clusterZoom
    fun change(by: Int) = Settings.update { it.copy(clusterZoom = (it.clusterZoom + by).coerceIn(-CLUSTER_ZOOM_MAX, CLUSTER_ZOOM_MAX)) }
    @Composable
    fun Button(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, by: Int) {
        val usable = steps + by in -CLUSTER_ZOOM_MAX..CLUSTER_ZOOM_MAX
        RoundIconButton(icon, label, { change(by) }, colors.hairline, if (usable) colors.text else colors.tertiary, size = 60.dp)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Göstergedeki harita yakınlığı", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text("Yalnızca göstergedeki harita. Hızlanınca harita yine biraz uzaklaşır.", color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 3.dp))
        }
        Button(PanoIcons.Minus, "Göstergedeki haritayı küçült", -1)
        Text(
            if (steps == 0) "Normal" else if (steps > 0) "+$steps" else "−${-steps}",
            color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(92.dp),
        )
        Button(PanoIcons.Plus, "Göstergedeki haritayı büyüt", 1)
    }
}

/** Araçta denenmemiş seçenekler. Vites ya da park koşulu bilerek yok. */
@Composable
private fun DeveloperSettings() {
    val style = LocalStyle.current
    SwitchRowSetting(
        "Geliştirici modu", "Araçta denenmemiş seçenekleri gösterir", style.developerMode,
    ) { on ->
        if (!on) ClusterMap.showAllOverlays()
        Settings.update { it.copy(developerMode = on) }
    }
    if (!style.developerMode) return
    val status by ClusterMap.status.collectAsState()
    val hidden by ClusterMap.hidden.collectAsState()
    val replies by ClusterMap.replies.collectAsState()
    @Composable
    fun Hide(overlays: List<ClusterMap.Overlay>, title: String, what: String, detail: String? = null) {
        val on = overlays.all { it in hidden }
        Divider()
        SwitchRowSetting(
            title,
            when {
                status.phase != ClusterMap.Phase.Shown -> if (on) "Harita göstergeye gelince uygulanır" else what
                overlays.any { replies[it] == false } -> "Araç komutu kabul etmedi"
                overlays.all { replies[it] == true } -> if (on) "Kapatma komutu gitti; göstergeye bak" else "Geri açma komutu gitti; göstergeye bak"
                else -> what
            },
            on,
            detail = detail,
        ) { hide -> overlays.forEach { ClusterMap.setHidden(it, hide) } }
    }
    Hide(listOf(ClusterMap.Overlay.AdasBox), "Sürüş destek kutusunu gizle", "Göstergenin sağındaki kutu; kapatınca geri açılır")
    Hide(
        listOf(ClusterMap.Overlay.AdasIcons),
        "Sürüş destek simgelerini gizle", "Göstergedeki destek simgeleri; kapatınca geri açılır",
        detail = "İkisi de yalnızca harita göstergedeyken çalışır; harita kapanınca kendiliğinden geri açılır. Simgeler gizliyken gerçek uyarılar da görünmeyebilir.",
    )
}

/** Navigasyon yönünü göstergeye gönderme; köprü yoksa anahtar yerine nedeni yazar. */
@Composable
private fun ClusterGuidanceSetting() {
    val style = LocalStyle.current
    val context = LocalContext.current
    if (!remember { ClusterNav.isAvailable(context) }) {
        InfoRow("Yönü göstergede göster (deneysel)", "Bu cihazda göstergeye aktaran BYD uygulaması yok")
        return
    }
    val driving by app.pano.launcher.vehicle.VehicleHub.isDriving.collectAsState()
    val v by app.pano.launcher.vehicle.VehicleHub.state.collectAsState()
    val testing by ClusterNav.testing.collectAsState()
    val parked = remember(driving, v.gear) { ClusterNav.isParked() }
    SwitchRowSetting(
        "Yönü göstergede göster (deneysel)",
        if (parked || style.clusterGuidance) "Dönüş oku, mesafe ve sokak adı" else "Yalnızca park halinde açılır",
        style.clusterGuidance,
        detail = "Pano'nun rotasını, yoksa navigasyon uygulamasının bildirimini kullanır. Bu araçta henüz denenmedi: önce park halinde " +
            "\"Göstergede dene\"ye bas. Beklenmedik bir şey görürsen bu ayarı kapat.",
    ) { on -> if (!on || ClusterNav.isParked()) Settings.update { it.copy(clusterGuidance = on) } }
    if (style.clusterGuidance && parked) {
        Divider()
        LinkRow("Göstergede dene", if (testing) "Gösteriliyor: sağa dön, 300 m, Deneme" else "10 saniye örnek bir ok gösterir") { ClusterNav.test() }
    }
}

/** Dokunulmayan bilgi satırı (durum açıklaması). */
@Composable
private fun InfoRow(title: String, subtitle: String) {
    val colors = LocalPano.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text(title, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = colors.secondary, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun SwitchRowSetting(title: String, subtitle: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    val colors = LocalPano.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 3.dp))
        }
        PanoSwitch(checked, title, onChange)
    }
    if (detail != null) Detail(detail)
}

/** [SwitchRowSetting] gibi, ama aç/kapa yerine adlandırılmış seçenekler. */
@Composable
private fun ChoiceRowSetting(title: String, subtitle: String, options: List<String>, selected: Int, detail: String? = null, onSelect: (Int) -> Unit) {
    val colors = LocalPano.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 20.dp)) {
            Text(title, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 3.dp))
        }
        Segmented(options, selected, onSelect, Modifier.width((options.size * 130).dp))
    }
    if (detail != null) Detail(detail)
}

/** Kapalı duran uzun açıklama ya da bilgisayarda yazılacak komut; "Ayrıntı"ya dokununca açılır. */
@Composable
private fun Detail(text: String) = Expandable("Ayrıntı") {
    Text(
        text, color = LocalPano.current.secondary, fontSize = 15.sp, lineHeight = 21.sp,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 18.dp),
    )
}

/** Dokununca açılan alt bölüm. */
@Composable
internal fun Expandable(title: String, content: @Composable () -> Unit) {
    val colors = LocalPano.current
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(56.dp).clickable(role = Role.Button) { open = !open }.padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = linkColor(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Icon(
            if (open) PanoIcons.ChevronUp else PanoIcons.ChevronDown, contentDescription = if (open) "Kapat" else "Aç",
            tint = linkColor(), modifier = Modifier.padding(start = 8.dp).size(18.dp),
        )
    }
    if (open) content()
}

/**
 * Sürüş modu ve rejen seçimi. Seçili olan araçtan okunan değerdir (okunamıyorsa hiçbiri seçili değil);
 * dokununca araca komut gider. BYD yoksa ya da araç hareket ediyorsa yalnızca sebep yazılır.
 */
@Composable
private fun DriveCommandRows() {
    val v by app.pano.launcher.vehicle.VehicleHub.state.collectAsState()
    val driving by app.pano.launcher.vehicle.VehicleHub.isDriving.collectAsState()
    Divider()
    if (v.isPreview || driving) {
        Text(
            if (v.isPreview) "Araç verisi yok (önizleme); komut gönderilemez" else "Araç hareket halinde; komutlar park halinde açılır",
            color = LocalPano.current.secondary, fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
        )
        return
    }
    val modes = app.pano.launcher.vehicle.DriveMode.entries
    OptionRow("Sürüş modu") {
        Segmented(modes.map { it.label }, modes.indexOf(v.driveMode), { i ->
            app.pano.launcher.vehicle.BydDrive.setMode(modes[i])
        })
    }
    Divider()
    val levels = app.pano.launcher.vehicle.RegenLevel.entries
    OptionRow("Rejen") {
        Segmented(levels.map { it.label }, levels.indexOf(v.regen), { i ->
            app.pano.launcher.vehicle.BydDrive.setRegen(levels[i])
        })
    }
}

@Composable
private fun OptionRow(title: String, control: @Composable () -> Unit) {
    val colors = LocalPano.current
    Row(
        Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Etiket sabit genişlikte; kontrol kalan alana sığar (sağ ekran gibi dar alanlarda ezilmez).
        Text(
            title, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            modifier = Modifier.widthIn(min = 130.dp).padding(end = 16.dp),
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { control() }
    }
}

/**
 * Pano'nun kendini güncellemesi: "Denetle" ve varsa "Güncelle"; isteğe bağlı GitHub erişim anahtarı
 * (depo herkese açık, anahtarsız da çalışır). Kurulum Android'in yükleyicisiyle olur; kullanıcı onaylar.
 */
@Composable
private fun UpdateSettings() {
    val colors = LocalPano.current
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val up = app.pano.launcher.update.Updater
    up.token.load(context)
    val hasToken by up.token.hasValue
    val hint by up.token.hint
    val status by up.status.collectAsState()
    var draft by remember { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current

    // Ayarlar açılınca bir kez kendiliğinden denetle.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (status is app.pano.launcher.update.Updater.Status.Idle) up.check(context)
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text("Bu sürüm: $VERSION", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        val line = when (val s = status) {
            app.pano.launcher.update.Updater.Status.Idle -> "Denetlenmedi"
            app.pano.launcher.update.Updater.Status.Checking -> "Denetleniyor…"
            app.pano.launcher.update.Updater.Status.UpToDate -> "Güncel"
            is app.pano.launcher.update.Updater.Status.Available -> "Yeni sürüm var: ${s.release.name}"
            is app.pano.launcher.update.Updater.Status.NeedsHome ->
                "Pano varsayılan ana ekranken araç güncellemeyi kurmuyor. Açılan listeden aracın kendi ana ekranını seç, sonra Pano'ya dön; güncelleme kendiliğinden sürer."
            is app.pano.launcher.update.Updater.Status.Downloading -> "İndiriliyor… %${(s.progress * 100).toInt()}"
            app.pano.launcher.update.Updater.Status.Installing -> "Yükleniyor… Ekrandaki onayı ver."
            is app.pano.launcher.update.Updater.Status.Failed -> s.message
        }
        Text(line, color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 3.dp))

        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val s = status
            if (s is app.pano.launcher.update.Updater.Status.Available) {
                SmallButton("Güncelle", enabled = true, color = Accent.Green) {
                    up.startDownload(context, s.release)
                }
            }
            if (s is app.pano.launcher.update.Updater.Status.NeedsHome) {
                SmallButton("Ana ekranı seç", enabled = true, color = Accent.Green) {
                    app.pano.launcher.update.HomeSwitch.openSettings(context)
                }
            }
            SmallButton(
                "Denetle",
                enabled = s !is app.pano.launcher.update.Updater.Status.Checking &&
                    s !is app.pano.launcher.update.Updater.Status.Downloading,
                color = colors.text,
            ) { scope.launch { up.check(context) } }
            SmallButton(
                "Pano'yu yeniden başlat",
                enabled = s !is app.pano.launcher.update.Updater.Status.Downloading &&
                    s !is app.pano.launcher.update.Updater.Status.Installing,
                color = colors.text,
            ) { app.pano.launcher.update.Restart.now(context) }
        }
        if (status is app.pano.launcher.update.Updater.Status.Available) {
            val notes = (status as app.pano.launcher.update.Updater.Status.Available).release.notes
            if (notes.isNotBlank()) {
                Text(notes.take(400), color = colors.secondary, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }

    }
    Divider()
    Expandable("Gelişmiş") { Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 18.dp)) {
        Text(
            if (hasToken) "GitHub erişim anahtarı kayıtlı ($hint)" else "GitHub erişim anahtarı (isteğe bağlı)",
            color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Medium,
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it.trim() },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                textStyle = TextStyle(color = colors.text, fontSize = 18.sp * LocalTextScale.current),
                cursorBrush = SolidColor(colors.text),
                modifier = Modifier.weight(1f).height(60.dp).clip(corner(Corner.Control, 16.dp)).background(colors.raised)
                    .semantics { contentDescription = "GitHub erişim anahtarı" },
                decorationBox = { field ->
                    Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) Text(if (hasToken) "Değiştir" else "github_pat_… yapıştır", color = colors.tertiary, fontSize = 18.sp, maxLines = 1)
                        field()
                    }
                },
            )
            SmallButton("Kaydet", enabled = draft.isNotEmpty(), color = colors.text) {
                up.token.set(context, draft)
                focus.clearFocus()
                draft = ""
                scope.launch { up.check(context) }
            }
            if (hasToken) SmallButton("Sil", enabled = true, color = Accent.Red) { up.token.clear(context) }
        }
        Text(
            "Güncelleme anahtarsız çalışır. Yalnızca GitHub sınıra takılırsa ya da depo özel olursa gerekir: " +
                "GitHub → Settings → Developer settings → Fine-grained tokens, yalnızca \"Pano\" deposu, " +
                "Contents: Read-only. Anahtar bu cihazda şifreli saklanır.",
            color = colors.secondary, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 12.dp),
        )
    } }
}
