package app.pano.launcher.cluster

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.util.Log
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.ClusterGuide
import app.pano.launcher.navigation.ClusterNav
import app.pano.launcher.navigation.NavHub
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.navigation.formatDistance
import app.pano.launcher.navigation.formatDuration
import app.pano.launcher.settings.Settings
import app.pano.launcher.settings.ThemeMode
import app.pano.launcher.settings.VisualTheme
import app.pano.launcher.ui.theme.AutoTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * Pano'nun gösterge paketine (BYD'nin gösterge yazılımı üstünde çalışan QML tasarımlarımız) temayı, yönü ve müziği iletir.
 * Paket `durum.json` dosyasını okur; hızı, vitesi, ikazları araçtan kendisi alır, onlar buradan geçmez.
 *
 * Yalnızca [DIR] klasörü varsa çalışır; klasörü paketi araca kuran adım açar, geri dönüş adımı siler. Klasör yoksa ya da
 * depolama izni yoksa hiçbir şey yazılmaz ve gösterge ekranı eskisi gibi çizilir. İzin [missingPermissions] ile istenir.
 * Paket, sayaç 8 sn ilerlemezse yönü, müziği ve haritayı bırakır; Pano kapanınca eski bilgi göstergede kalmaz.
 */
object ClusterPackage {
    private const val TAG = "ClusterPackage"
    private const val DIR = ".cluster/pano"
    private const val WRITE_MS = 1_000L
    private const val IDLE_MS = 15_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private val _active = MutableStateFlow(false)
    /** Paket araçta kurulu ve ona yazılabiliyor: gösterge ekranı yalnızca haritayı çizer, gerisini paket. */
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private fun dir(): File {
        @Suppress("DEPRECATION")
        return File(Environment.getExternalStorageDirectory(), DIR)
    }

    /**
     * Paket klasörü varken eksik olan depolama izinleri; klasör yoksa boş (paketi olmayan kullanıcıya sorulmaz).
     * İkisi birlikte gerekir: 28.12.2026'da araçta yalnız yazma izniyle Pano klasöre yazamadı, okuma izni eklenince yazdı.
     * Uygulama güncellemesi elle (`pm grant`) verilmiş okuma iznini geri alabildiği için her açılışta yeniden bakılır.
     */
    fun missingPermissions(context: Context): List<String> {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.Q) return emptyList()
        val missing = PERMISSIONS.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        return if (missing.isNotEmpty() && dir().isDirectory) missing else emptyList()
    }

    private val PERMISSIONS = listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)

    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        Settings.load(app)
        val dir = dir()
        scope.launch {
            var n = 0
            while (true) {
                val ok = dir.isDirectory && runCatching { write(dir, current(app, ++n)) }
                    .onFailure { if (_active.value || n == 1) Log.w(TAG, "yazılamadı: $it") }.isSuccess
                if (ok != _active.value) Log.i(TAG, "paket etkin=$ok")
                _active.value = ok
                if (ok) runCatching { readChoice(app, dir) }.onFailure { Log.w(TAG, "menü seçimi okunamadı: $it") }
                delay(if (ok) WRITE_MS else IDLE_MS)
            }
        }
    }

    private var autoDay = false
    private var autoDayAt = 0L

    /**
     * Pano'nun kendi gündüz/gece seçimi; "Otomatik" kararı 5 sn'de bir yenilenir: açılışta konum ve hava
     * gelmeden verilen karar sistemin gece moduna bakar, uzun saklanırsa gece göstergeye gündüz bilgisi gider. Paket ayrıca BYD'nin gece bilgisine ve kısa farlara bakar.
     */
    private fun isDay(context: Context): Boolean {
        val style = Settings.state.value
        if (style.look.nightOnly || style.theme == ThemeMode.Dark) return false
        if (style.theme == ThemeMode.Light) return true
        val now = SystemClock.elapsedRealtime()
        if (autoDayAt == 0L || now - autoDayAt > 5_000L) {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            autoDay = !AutoTheme.now(context, night).dark
            autoDayAt = now
        }
        return autoDay
    }

    private fun current(context: Context, n: Int): String {
        val music = MediaHub.state.value?.takeIf { it.isPlaying }
        return json(
            n, if (bydLook(context) == Settings.state.value.look.name) BYD else packageTheme(Settings.state.value.look), ClusterMap.status.value.phase == ClusterMap.Phase.Shown, isDay(context),
            ClusterNav.guideOf(PanoNav.state.value, NavHub.state.value), music?.title, music?.artist,
            textPercent = Math.round(Settings.state.value.textSize.scale * 100),
        )
    }

    // ── Direksiyondaki tema menüsü ──
    // Paket seçimi `secim.json`'a yazar ({"n":"…","tema":"HyperX"}); her seçim bir kez uygulanır. Araçta yazabildiği HENÜZ DOĞRULANMADI:
    // yazamazsa seçim yalnızca göstergede kalır.

    private const val BYD = "BYD"
    private const val CHOICE_PREFS = "pano_cluster_choice"

    internal data class Choice(val id: String, val theme: String)

    /** Yarım, bozuk ya da tanınmayan temalı dosya null. */
    internal fun parseChoice(text: String): Choice? {
        if (text.length > 200) return null
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val theme = o.optString("tema")
        val id = o.optString("n")
        return if (id.isNotEmpty() && (theme == BYD || VisualTheme.entries.any { packageTheme(it) == theme })) Choice(id, theme) else null
    }

    private fun prefs(context: Context) = context.getSharedPreferences(CHOICE_PREFS, Context.MODE_PRIVATE)

    /** Menüden BYD'nin kendi ekranı seçildiyse o andaki Pano teması; Pano'da başka tema seçilince geçersiz kalır. */
    private fun bydLook(context: Context): String? = prefs(context).getString("byd", null)

    private fun readChoice(context: Context, dir: File) {
        val file = File(dir, "secim.json")
        if (!file.isFile) return
        val choice = parseChoice(file.readText()) ?: return
        val p = prefs(context)
        if (p.getString("n", null) == choice.id) return
        val look = VisualTheme.entries.firstOrNull { packageTheme(it) == choice.theme }
        Log.i(TAG, "direksiyon menüsünden tema: ${choice.theme}")
        p.edit().putString("n", choice.id).putString("byd", if (look == null) Settings.state.value.look.name else null).apply()
        if (look != null && look != Settings.state.value.look) Settings.update { it.copy(look = look) }
    }

    /** Paketteki tema adı. `Clear` (Sade) `gosterge-modlar` dalındaki paketle geldi; daha eski paket onu tanımaz, önceki temada kalır. */
    internal fun packageTheme(look: VisualTheme): String = look.name

    /** Paket dosyayı her an okuyabilir: önce yanına yazılır, sonra tek adımda yerine geçer. */
    private fun write(dir: File, text: String) {
        val tmp = File(dir, "durum.tmp")
        tmp.writeText(text)
        check(tmp.renameTo(File(dir, "durum.json"))) { "dosya yerine geçemedi" }
    }

    internal fun json(n: Int, theme: String, map: Boolean, day: Boolean, guide: ClusterGuide?, title: String?, artist: String?, textPercent: Int = 100): String =
        JSONObject().apply {
            put("s", n)
            put("tema", theme)
            put("harita", map)
            put("gunduz", day)
            // Yazı boyutu yüzdesi (100, 115, 130); eski paket okumaz.
            put("yazi", textPercent)
            if (guide != null) put("yon", JSONObject().put("ok", guide.icon).put("mesafe", guide.distance.take(12)).put("yol", guide.road.take(60)).apply {
                // Yalnızca Pano'nun kendi rotasında bilinir; eski paket okumaz.
                if (guide.remainingM != null && guide.remainingS != null) put("kalan", "${formatDistance(guide.remainingM)} · ${formatDuration(guide.remainingS)}")
            })
            if (!title.isNullOrBlank()) put("muzik", JSONObject().put("ad", title.take(80)).put("kisi", artist.orEmpty().take(80)))
        }.toString()
}
