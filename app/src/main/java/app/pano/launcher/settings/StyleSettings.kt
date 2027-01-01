package app.pano.launcher.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf

enum class ThemeMode(val label: String) { Auto("Otomatik"), Light("Gündüz"), Dark("Gece") }

/**
 * Kullanıcının seçtiği tek tema: yerleşim, renk ve şekil dili birlikte gelir. Ayarlar'daki kartlar bu
 * sırayla dizilir. [nightOnly] temaların yalnızca gece hâli ve kendi gece haritası var; gündüz/gece
 * seçimi ve harita stilleri onlarda gösterilmez.
 */
enum class VisualTheme(val label: String, val nightOnly: Boolean = false) {
    Ufuk("Ufuk"),
    Horizon("Gece Ufku", nightOnly = true),
    HyperX("HyperX", nightOnly = true),
    /** Kutusuz, ince rakamlı; kayıtlı seçim bozulmasın diye adı Clear (eski Okunaklı). */
    Clear("Sade"),
    /** Manzara zeminli; göstergedeki eşi "Çift Kadran" olduğu için adı paketteki gibi Cift. */
    Cift("Şafak", nightOnly = true);

    companion object {
        /** Kaldırılan temalar (0.2.185, Kızıl Alaşım 0.2.187); bunları kullanan Şafak'a geçer. */
        internal val removed = setOf("Panorama", "Titan", "CarPlay", "Classic", "Alloy")

        /**
         * Kayıtlı temanın karşılığı; hiç seçim yoksa null. Çok eski sürümde seçim "Arayüz" ([layout]) ve
         * "Görsel tema" ([look]) diye ikiye ayrılmıştı.
         */
        fun fromSaved(theme: String?, layout: String? = null, look: String? = null): VisualTheme? {
            val name = theme ?: when (layout) {
                "CarPlay" -> "CarPlay"
                "Pano" -> "Classic"
                "Ufuk" -> look?.takeIf { it == "Horizon" || it == "Panorama" || it == "HyperX" } ?: "Ufuk"
                else -> return null
            }
            return if (name in removed) Cift else entries.firstOrNull { it.name == name }
        }
    }
}

enum class MapStyle(val label: String, val dayUrl: String) {
    Clean("Sade", "https://tiles.openfreemap.org/styles/positron"),
    Colorful("Renkli", "https://tiles.openfreemap.org/styles/liberty"),
    Bright("Parlak", "https://tiles.openfreemap.org/styles/bright"),
}

/** Gece haritası. Koyu çok karanlık; Lacivert daha açık tonlu, yollar daha kolay seçiliyor. */
enum class MapNightStyle(val label: String, val url: String) {
    Dark("Koyu", "https://tiles.openfreemap.org/styles/dark"),
    Fiord("Lacivert", "https://tiles.openfreemap.org/styles/fiord"),
}

/** Yüksek kontrast: yollar sınıfına göre belirgin renklerle, yazılar kalın kenarlıkla çizilir. */
enum class MapContrast(val label: String) { Normal("Normal"), High("Yüksek") }

/** Harita yazılarının (sokak, yer adları) boyut çarpanı. */
enum class MapTextSize(val label: String, val scale: Float) {
    Normal("Normal", 1f),
    Large("Büyük", 1.25f),
    Huge("Çok büyük", 1.5f),
}

/** Temanın yazı boyutu. [scale] hem Pano'nun ekranına hem göstergeye uygulanır; her tema kendi seçimini hatırlar. */
enum class ThemeTextSize(val label: String, val scale: Float) {
    Normal("Normal", 1f),
    Large("Büyük", 1.15f),
    Huge("Çok büyük", 1.3f),
}

/** Pano navigasyonunda rota çizgisinin rengi: dış kenar ve iç çizgi. */
enum class RouteColor(val label: String, val casing: String, val line: String) {
    Blue("Mavi", "#0B3D91", "#2F8CFF"),
    Orange("Turuncu", "#8A3A00", "#FF8A00"),
    Green("Yeşil", "#0B5A2A", "#2FD36B"),
    Purple("Mor", "#4A1670", "#C060FF"),
}

data class StyleSettings(
    /** Araç ekranında WhatsApp / SMS mesajları için kısa banner. */
    val showMessages: Boolean = true,
    /** Aracın alt sistem çubuğunu (BYD: geri, ev, klima) gizler; alttan kaydırınca kısa süre görünür. */
    val hideSystemBar: Boolean = false,
    /**
     * Sürüşte kısıtlama: araç hareket ederken kartları gizler, Uygulamalar/Ayarlar ve web
     * içeriğini kilitler. Geliştirme sırasında her şeyin test edilebilmesi için varsayılan kapalı;
     * son kullanıcı sürümünde açık olması düşünülecek.
     */
    val drivingLock: Boolean = false,
    /**
     * Araca sürüş modu / rejen komutu gönderilebilsin mi. Henüz araçta denenmedi; varsayılan kapalı
     * ve yalnızca park halinde çalışır.
     */
    val vehicleCommands: Boolean = false,
    /** Navigasyon yönü sürücü göstergesine gönderilsin mi (`navigation/ClusterNav.kt`). Araçta denenmedi; varsayılan kapalı. */
    val clusterGuidance: Boolean = false,
    /** Yalnızca göstergedeki haritanın yakınlığı: hıza göre seçilen yakınlığa eklenen yarım kademeler, -4…4 (`cluster/ClusterScreen.kt`). */
    val clusterZoom: Int = 0,
    /** Göstergedeki haritada kaynak yazısı (© OpenStreetMap…). Pano herkese açık dağıtıldığı için varsayılan açık; kişisel araçta kapatılabilir. */
    val clusterCredit: Boolean = true,
    /** Görüşmede BYD'nin arama penceresi gizlensin (`system/BydCallHide.kt`). Araçta denenmedi; varsayılan kapalı. */
    val hideBydCall: Boolean = false,
    /** Pano'da rota başlayınca göstergeye harita gelsin, bitince gitsin (`cluster/ClusterRoute.kt`). Araçta denenmedi; varsayılan kapalı. */
    val clusterMapOnRoute: Boolean = false,
    /** Akşam, araç park hâlindeyken batarya bu yüzdenin altındaysa uyar (`vehicle/ChargeReminder.kt`). */
    val chargeReminder: Boolean = true,
    val chargeReminderPercent: Int = 30,
    /** Araçta denenmemiş seçenekleri gösterir (Ayarlar › Araç). */
    val developerMode: Boolean = false,
    val theme: ThemeMode = ThemeMode.Auto,
    val look: VisualTheme = VisualTheme.Ufuk,
    val map: MapStyle = MapStyle.Clean,
    val mapNight: MapNightStyle = MapNightStyle.Dark,
    val mapContrast: MapContrast = MapContrast.Normal,
    val mapText: MapTextSize = MapTextSize.Normal,
    val routeColor: RouteColor = RouteColor.Blue,
    /** Şafak'ın duvar kağıdı: cihazdaki dosyanın adı, boş = şafak manzarası (`ui/Wallpapers.kt`). */
    val wallpaper: String = "",
    /** Normal'den farklı seçilen temalar. */
    val textSizes: Map<VisualTheme, ThemeTextSize> = emptyMap(),
) {
    /** Seçili temanın yazı boyutu. */
    val textSize: ThemeTextSize get() = textSizes[look] ?: ThemeTextSize.Normal

    fun withTextSize(size: ThemeTextSize): StyleSettings =
        copy(textSizes = if (size == ThemeTextSize.Normal) textSizes - look else textSizes + (look to size))
}

val LocalStyle = compositionLocalOf { StyleSettings() }

/**
 * Stil ayarlarını cihazda saklar. Uygulama yeniden açıldığında son seçim geri gelir.
 */
object Settings {
    private const val PREFS = "pano_style"
    private const val THEME = "visualTheme"
    private const val TEXT_SIZE = "textSize_"

    /** Kaldırılan ayarların anahtarları; ilk kayıtta silinir. */
    private val obsolete = listOf("layout", "look", "dock", "accent", "font") + VisualTheme.removed.map { TEXT_SIZE + it }
    private var prefs: SharedPreferences? = null
    private val _state = mutableStateOf(StyleSettings())
    val state: State<StyleSettings> = _state

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val d = StyleSettings()
        _state.value = StyleSettings(
            showMessages = p.getBoolean("showMessages", d.showMessages),
            hideSystemBar = p.getBoolean("hideSystemBar", d.hideSystemBar),
            drivingLock = p.getBoolean("drivingLock", d.drivingLock),
            vehicleCommands = p.getBoolean("vehicleCommands", d.vehicleCommands),
            clusterGuidance = p.getBoolean("clusterGuidance", d.clusterGuidance),
            clusterZoom = p.getInt("clusterZoom", d.clusterZoom),
            clusterCredit = p.getBoolean("clusterCredit", d.clusterCredit),
            hideBydCall = p.getBoolean("hideBydCall", d.hideBydCall),
            clusterMapOnRoute = p.getBoolean("clusterMapOnRoute", d.clusterMapOnRoute),
            chargeReminder = p.getBoolean("chargeReminder", d.chargeReminder),
            chargeReminderPercent = p.getInt("chargeReminderPercent", d.chargeReminderPercent),
            developerMode = p.getBoolean("developerMode", d.developerMode),
            theme = enumOr(p.getString("theme", null), d.theme),
            look = VisualTheme.fromSaved(p.getString(THEME, null), p.getString("layout", null), p.getString("look", null)) ?: d.look,
            map = enumOr(p.getString("map", null), d.map),
            mapNight = enumOr(p.getString("mapNight", null), d.mapNight),
            mapContrast = enumOr(p.getString("mapContrast", null), d.mapContrast),
            mapText = enumOr(p.getString("mapText", null), d.mapText),
            routeColor = enumOr(p.getString("routeColor", null), d.routeColor),
            wallpaper = p.getString("wallpaper", null) ?: d.wallpaper,
            textSizes = VisualTheme.entries.associateWith { enumOr(p.getString(TEXT_SIZE + it.name, null), ThemeTextSize.Normal) }
                .filterValues { it != ThemeTextSize.Normal },
        )
    }

    fun update(transform: (StyleSettings) -> StyleSettings) {
        val s = transform(_state.value)
        _state.value = s
        prefs?.edit()
            ?.putBoolean("showMessages", s.showMessages)
            ?.putBoolean("hideSystemBar", s.hideSystemBar)
            ?.putBoolean("drivingLock", s.drivingLock)
            ?.putBoolean("vehicleCommands", s.vehicleCommands)
            ?.putBoolean("clusterGuidance", s.clusterGuidance)
            ?.putInt("clusterZoom", s.clusterZoom)
            ?.putBoolean("clusterCredit", s.clusterCredit)
            ?.putBoolean("hideBydCall", s.hideBydCall)
            ?.putBoolean("clusterMapOnRoute", s.clusterMapOnRoute)
            ?.putBoolean("chargeReminder", s.chargeReminder)
            ?.putInt("chargeReminderPercent", s.chargeReminderPercent)
            ?.putBoolean("developerMode", s.developerMode)
            ?.putString("theme", s.theme.name)
            ?.putString(THEME, s.look.name)
            ?.putString("map", s.map.name)
            ?.putString("mapNight", s.mapNight.name)
            ?.putString("mapContrast", s.mapContrast.name)
            ?.putString("mapText", s.mapText.name)
            ?.putString("routeColor", s.routeColor.name)
            ?.putString("wallpaper", s.wallpaper)
            ?.apply { VisualTheme.entries.forEach { putString(TEXT_SIZE + it.name, (s.textSizes[it] ?: ThemeTextSize.Normal).name) } }
            ?.apply { obsolete.forEach { remove(it) } }
            ?.apply()
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback
}
