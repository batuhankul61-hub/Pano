package app.pano.launcher.navigation

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import app.pano.launcher.settings.Settings
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Göstergeye giden tek yönlendirme. Bilinmeyen alan null'dır ve gönderilmez. */
internal data class ClusterGuide(
    /** AutoNavi manevra kodu; 0 = ok yok. */
    val icon: Int,
    val distance: String,
    val distanceM: Int?,
    val road: String,
    val remainingM: Double? = null,
    val remainingS: Double? = null,
)

/**
 * DENEYSEL, varsayılan kapalı (`StyleSettings.clusterGuidance`): navigasyon yönünü sürücü göstergesine gönderir.
 *
 * DiLink 3.0'da BYD'nin `com.example.amapservice` sistem uygulaması AutoNavi yayınını izinsiz dinleyip göstergeye
 * aktarır. Protokol topluluk bulgusudur (Yuan Up = Atto 2, 13.1.33: ok, mesafe, sokak göründü; sokak ~8 harfte
 * kesiliyor; https://github.com/AndyShaman/BYDMate/issues/301). Bu araçta DENENMEDİ.
 * Pano veri yoluna ya da göstergenin görünüm moduna dokunmaz; yalnızca bu yayını gönderir ve bitince kaldırır.
 *
 * Şarkı adı bu yolla gitmez: `BYDAUTO_INSTRUMENT_SET` imza ister, `BYDAUTO_INSTRUMENT_COMMON` yazmaya yetmez.
 */
object ClusterNav {
    private const val TAG = "ClusterNav"
    internal const val BRIDGE = "com.example.amapservice"
    private const val ACTION_GUIDE = "AUTONAVI_STANDARD_BROADCAST_SEND"
    private const val ACTION_CLEAR = "byd.intent.action.KILL_BydAutoMap"
    /** Gizli `FLAG_RECEIVER_INCLUDE_BACKGROUND`. */
    private const val INCLUDE_BACKGROUND = 0x01000000
    private const val PERIOD_MS = 1_000L
    private const val TEST_SECONDS = 10
    /** Göstergede Pano'nun yönü kaldı: süreç ölürse sonraki açılışta silinir. */
    private const val LEFT = "cluster_guide_left"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var app: Context? = null
    private var prefs: SharedPreferences? = null
    private var testJob: Job? = null
    private var shown = false

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()

    /** Göstergeye aktaran BYD uygulaması bu araçta var mı. */
    fun isAvailable(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(BRIDGE, 0) }.isSuccess

    fun start(context: Context) {
        if (app != null) return
        val c = context.applicationContext
        app = c
        val p = c.getSharedPreferences("pano_nav", Context.MODE_PRIVATE)
        prefs = p
        if (!isAvailable(c)) return
        if (p.getBoolean(LEFT, false)) { shown = true; clear() }
        scope.launch {
            combine(snapshotFlow { Settings.state.value.clusterGuidance }, PanoNav.state, NavHub.state) { on, own, other ->
                if (on) guideOf(own, other) else null
            }.collectLatest { guide ->
                if (guide == null) {
                    if (!_testing.value) clear()
                    return@collectLatest
                }
                stopTest()
                // Köprü son yayını kısa süre tutuyor; yön değişmese de saniyede bir yinelenir.
                while (true) { send(guide); delay(PERIOD_MS) }
            }
        }
    }

    /** Deneme ve ilk açma yalnızca park halinde. */
    fun isParked(): Boolean = !VehicleHub.isDriving.value && VehicleHub.state.value.gear.let { it == null || it == Gear.P }

    /** Göstergede [TEST_SECONDS] saniye örnek bir ok gösterir. Araç hareket ederse hemen kaldırılır. */
    fun test() {
        if (app == null || _testing.value || !Settings.state.value.clusterGuidance || !isParked()) return
        if (guideOf(PanoNav.state.value, NavHub.state.value) != null) return
        _testing.value = true
        testJob = scope.launch {
            try {
                for (i in 0 until TEST_SECONDS) {
                    if (!isParked() || !Settings.state.value.clusterGuidance) break
                    send(ClusterGuide(icon = 3, distance = "300 m", distanceM = 300, road = "Deneme"))
                    delay(PERIOD_MS)
                }
                clear()
            } finally {
                _testing.value = false
            }
        }
    }

    private fun stopTest() { testJob?.cancel(); testJob = null }

    private fun send(guide: ClusterGuide) {
        val c = app ?: return
        val intent = Intent(ACTION_GUIDE).setPackage(BRIDGE).addFlags(Intent.FLAG_RECEIVER_FOREGROUND or INCLUDE_BACKGROUND)
        for ((key, value) in extras(guide)) when (value) {
            is Int -> intent.putExtra(key, value)
            is Boolean -> intent.putExtra(key, value)
            else -> intent.putExtra(key, value.toString())
        }
        if (runCatching { c.sendBroadcast(intent) }.onFailure { Log.w(TAG, "gönderilemedi: $it") }.isFailure) return
        if (!shown) {
            shown = true
            prefs?.edit()?.putBoolean(LEFT, true)?.apply()
            Log.i(TAG, "gösterge yönü başladı ok=${guide.icon}")
        }
    }

    /** Yalnızca Pano bir şey gösterdiyse kaldırır; aracın kendi navigasyonuna dokunmaz. */
    private fun clear() {
        val c = app ?: return
        if (!shown) return
        val intent = Intent(ACTION_CLEAR).setPackage(BRIDGE).addFlags(Intent.FLAG_RECEIVER_FOREGROUND or INCLUDE_BACKGROUND)
        if (runCatching { c.sendBroadcast(intent) }.isFailure) return
        shown = false
        prefs?.edit()?.remove(LEFT)?.apply()
        Log.i(TAG, "gösterge yönü kaldırıldı")
    }

    // ---- Dönüşüm (birim testli) ---------------------------------------------

    /** Önce Pano'nun kendi rotası, yoksa navigasyon uygulamasının bildirimi. */
    internal fun guideOf(own: NavSession?, other: NavInstruction?): ClusterGuide? = fromSession(own) ?: fromNotification(other)

    internal fun fromSession(s: NavSession?): ClusterGuide? {
        if (s == null || s.phase != NavPhase.Active) return null
        val p = s.progress ?: return null
        val m = s.route?.maneuvers?.getOrNull(p.nextIndex) ?: return null
        return ClusterGuide(
            icon = iconOf(m.type),
            distance = formatDistance(p.distanceToNextM),
            distanceM = p.distanceToNextM.toInt().coerceAtLeast(0),
            road = m.street.orEmpty(),
            remainingM = p.remainingM,
            remainingS = p.remainingS,
        )
    }

    /** Bildirimde mesafe yoksa gönderilmez: köprü eksik mesafeyi "-1" yazıyor. */
    internal fun fromNotification(n: NavInstruction?): ClusterGuide? {
        val distance = n?.distance ?: return null
        return ClusterGuide(iconOf(n.maneuver), distance, meters(distance), n.street.orEmpty())
    }

    /** Valhalla manevra türü → AutoNavi kodu. */
    internal fun iconOf(type: Int): Int = when (type) {
        4, 5, 6 -> 15
        9, 18, 20, 23, 37 -> 5
        10 -> 3
        11 -> 7
        12 -> 19
        13 -> 8
        14 -> 6
        15 -> 2
        16, 19, 21, 24, 38 -> 4
        26 -> 11
        27 -> 12
        else -> 9
    }

    /** Bildirim metninden kod; anlaşılmazsa 0 (yanlış ok göstermektense ok yok). */
    internal fun iconOf(text: String): Int {
        val t = text.lowercase(java.util.Locale.forLanguageTag("tr")).replace('ı', 'i')
        fun has(vararg words: String) = words.any { it in t }
        val right = has("sağ", "right")
        val left = has("sol", "left")
        val slight = has("hafif", "slight", "keep", "bear", "tarafta kal", "şerit")
        return when {
            has("u dönüş", "u-dönüş", "u-turn", "u turn") -> 8
            has("dönel", "göbek", "kavşaktan", "roundabout") -> 11
            right && left -> 0
            right -> if (slight) 5 else 3
            left -> if (slight) 4 else 2
            has("hedef", "vardin", "destination", "arrive") -> 15
            has("düz", "devam", "straight", "continue") -> 9
            else -> 0
        }
    }

    internal fun meters(text: String): Int? {
        val m = Regex("""^(\d+(?:[.,]\d+)?)\s?(km|m)$""", RegexOption.IGNORE_CASE).find(text.trim()) ?: return null
        val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return (if (m.groupValues[2].equals("km", ignoreCase = true)) value * 1000 else value).toInt()
    }

    internal fun extras(g: ClusterGuide): Map<String, Any> = buildMap {
        put("KEY_TYPE", 10001)
        // Köprü yalnızca 0 ve 1'i okuyor.
        put("TYPE", 0)
        // false: aracın kendi haritası yönlendiriyorsa öncelik onda kalır.
        put("IS_BYD_MAP", false)
        put("IS_BYD_BAIDU_MAP", false)
        put("NEW_ICON", g.icon)
        // Gösterge hazır metni olduğu gibi yazar.
        put("SEG_REMAIN_DIS_AUTO", g.distance)
        g.distanceM?.let { put("SEG_REMAIN_DIS", it) }
        put("NEXT_ROAD_NAME", g.road)
        g.remainingM?.let { put("ROUTE_REMAIN_DIS", it.toInt()); put("ROUTE_REMAIN_DIS_AUTO", formatDistance(it)) }
        g.remainingS?.let {
            val min = Math.ceil(it / 60).toInt()
            put("ROUTE_REMAIN_TIME", it.toInt())
            put("ROUTE_REMAIN_TIME_AUTO", if (min < 60) "$min dk" else "${min / 60} sa ${min % 60} dk")
        }
    }
}
