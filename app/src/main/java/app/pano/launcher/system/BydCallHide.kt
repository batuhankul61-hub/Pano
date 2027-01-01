package app.pano.launcher.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Process
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import app.pano.launcher.phone.CallHub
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Görüşme sürerken BYD'nin arama penceresini gizler (ayar `hideBydCall`, varsayılan kapalı, **araçta denenmedi**).
 *
 * BYD'nin pencereleri tümden kapatılamıyor ve tasarımları değiştirilemiyor (uygulama BYD imzalı). Ama "diğer uygulamaların
 * üzerinde" penceresi oldukları için `SYSTEM_ALERT_WINDOW` izni `ignore` yapılınca Android onları çizmiyor. Komut cihazın kendi
 * ADB kabuğundan ([AdbShell]) gider ve yalnız [PKG] için bu tek izni değiştirir.
 *
 * Kurallar:
 *  - İzin **yalnızca görüşme boyunca** kapalı kalır. Kabuktaki bekçi ([hide]) Pano'nun süreci ölürse ya da işaret [MISSES] sn
 *    kesilirse izni geri açar; Pano açılışta da yarım kalmış gizlemeyi toplar.
 *  - Pano aramayı kendi yolundan cevaplayıp kapatabildiğini görmeden ([proven]) gizlemez. Gizliyken bir eylem işe yaramazsa
 *    pencere hemen geri gelir ve kanıt silinir.
 *  - Kamera, geri vites, acil çağrı ve sistem uyarısında ([blocked]) pencere geri gelir, Pano kartını çeker: BYD kendi
 *    penceresini o ekranlara göre yerleştiriyor.
 */
object BydCallHide {
    private const val TAG = "BydCallHide"
    private const val PKG = "com.byd.bluetoothcall"
    private const val PREFS = "pano_call"
    private const val KEY_ANSWER = "own_answer"
    private const val KEY_END = "own_end"
    private const val KEY_NAMES = "own_names"
    private const val KEY_DIRTY = "byd_hidden"

    /** [Hiding]: komut yolda; kart şimdiden kendi yerinde çizilir. */
    enum class State { Shown, Hiding, Hidden }

    private val _state = MutableStateFlow(State.Shown)
    val state: StateFlow<State> = _state.asStateFlow()

    /** BYD'nin penceresi görünmeli ve Pano çekilmeli (kamera, geri vites, uyarı). Yalnız ayar açıkken kullanılır. */
    private val _blocked = MutableStateFlow(false)
    val blocked: StateFlow<Boolean> = _blocked.asStateFlow()

    /** Ayar satırında yazan son durum. */
    private val _note = MutableStateFlow<String?>(null)
    val note: StateFlow<String?> = _note.asStateFlow()

    private val _proven = MutableStateFlow(false to false)
    /** Pano'nun kendi yolundan: cevapladı mı, kapattı mı. */
    val proven: StateFlow<Pair<Boolean, Boolean>> = _proven.asStateFlow()

    private val _ownNames = MutableStateFlow(true)
    /** Kişi adını Pano rehberden kendisi bulabiliyor; false ise son adı yalnızca BYD'nin penceresi yazmıştı. */
    val ownNames: StateFlow<Boolean> = _ownNames.asStateFlow()

    private var app: Context? = null
    private var prefs: SharedPreferences? = null
    private var scope: CoroutineScope? = null
    private var job: Job? = null
    private var inCall = false
    private var failedThisCall = false
    private val lock = Mutex()
    private var shell: AdbShell? = null
    private var token = ""

    private var camera = false
    private var health = false
    private var cloud = false
    private var warning = false
    private var reverse = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            when (i?.action) {
                ACTION_CAMERA -> camera = i.getIntExtra("pano_state", 0) != 0
                ACTION_HEALTH -> health = i.getIntExtra("healthdialog_show", 0) != 0
                ACTION_CLOUD -> cloud = i.getIntExtra("close_compulsory_registration", 0) != 0
                ACTION_APP -> warning = i.getStringExtra("packageName") == "com.byd.warning"
            }
            updateBlocked()
        }
    }

    fun installed(context: Context) = runCatching { context.packageManager.getPackageInfo(PKG, 0) }.isSuccess

    fun attach(context: Context) {
        if (app != null) return
        val a = context.applicationContext
        app = a
        val p = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _proven.value = p.getBoolean(KEY_ANSWER, false) to p.getBoolean(KEY_END, false)
        _ownNames.value = p.getBoolean(KEY_NAMES, true)
        if (!installed(a)) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        val filter = IntentFilter().apply { listOf(ACTION_CAMERA, ACTION_HEALTH, ACTION_CLOUD, ACTION_APP).forEach(::addAction) }
        runCatching { ContextCompat.registerReceiver(a, receiver, filter, ContextCompat.RECEIVER_EXPORTED) }
        s.launch { VehicleHub.state.map { it.gear == Gear.R }.distinctUntilChanged().collect { reverse = it; updateBlocked() } }
        s.launch {
            snapshotFlow { Settings.state.value.hideBydCall }.distinctUntilChanged().collect { on ->
                if (!on) { _note.value = null; show() }
                // Bağlantı önceden kurulur: aramada beklenmesin, Android'in izin sorusu da ayar açılınca gelsin.
                else if (run("echo tamam") == null) _note.value = "Aracın kablosuz ADB'sine bağlanılamadı; pencere gizlenemez"
            }
        }
        // Pano görüşme ortasında öldüyse ve bekçi de çalışamadıysa.
        if (p.getBoolean(KEY_DIRTY, false)) s.launch { if (run(SHOW) != null) dirty(false) }
    }

    private fun updateBlocked() {
        val b = camera || health || cloud || warning || reverse
        if (b == _blocked.value) return
        _blocked.value = b
        if (!inCall || !Settings.state.value.hideBydCall) return
        Log.i(TAG, "kamera/uyarı: $b")
        if (b) show() else begin()
    }

    /** Ayar açık ve Pano aramayı kendisi yönetebiliyor. */
    private fun ready() = Settings.state.value.hideBydCall && _proven.value.let { it.first && it.second }

    /** Görüşme başladı (ya da kamera kapandı). */
    fun begin() {
        if (!inCall) failedThisCall = false
        inCall = true
        val s = scope ?: return
        if (!ready() || _blocked.value || failedThisCall) return
        job?.cancel()
        _state.value = State.Hiding
        job = s.launch {
            val t = System.nanoTime().toString(36)
            dirty(true)
            val out = run(hide(t, Process.myPid()))
            if (out == null || !hiddenIn(out)) {
                Log.w(TAG, "gizlenemedi: $out")
                _note.value = if (out == null) "Son aramada ADB'ye bağlanılamadı; pencere gizlenmedi" else "Son aramada araç pencereyi gizlemedi"
                failedThisCall = true
                show()
                return@launch
            }
            token = t
            _state.value = State.Hidden
            _note.value = "Son aramada pencere gizlendi"
            Log.i(TAG, "BYD penceresi gizlendi")
            var n = 0
            while (true) {
                delay(1_000)
                // İşaret yazılamıyorsa bekçi pencereyi geri açar; Pano da eski düzenine döner.
                if (run(beat(t, ++n))?.contains("bekci=var") != true) { failedThisCall = true; show(); return@launch }
            }
        }
    }

    /** Görüşme bitti. BYD penceresi kapanana kadar biraz beklenir; yoksa bir an görünür. */
    fun end() {
        inCall = false
        if (_state.value == State.Shown) return
        job?.cancel()
        job = scope?.launch { delay(3_000); restore() }
    }

    /** Pencereyi hemen geri getirir. */
    fun show() {
        if (_state.value == State.Shown && token.isEmpty()) return
        job?.cancel()
        job = scope?.launch { restore() }
    }

    private suspend fun restore() {
        val t = token
        val done = if (t.isEmpty()) SHOW else release(t)
        // Yazılamazsa işaret de kesilmiştir: bekçi açar, sonraki açılışta Pano yine dener.
        if (run(done) != null) dirty(false)
        token = ""
        _state.value = State.Shown
        Log.i(TAG, "BYD penceresi geri açıldı")
    }

    /** [CallHub] bir eylemin sonucunu gördü. */
    internal fun onProof(action: CallHub.Action, worked: Boolean) {
        val answer = action == CallHub.Action.Answer
        Log.i(TAG, "kendi yolu: $action → $worked")
        val old = _proven.value
        _proven.value = if (answer) old.copy(first = worked) else old.copy(second = worked)
        prefs?.edit()?.putBoolean(if (answer) KEY_ANSWER else KEY_END, worked)?.apply()
        if (!worked && _state.value != State.Shown) {
            failedThisCall = true
            _note.value = "Pano son aramayı yönetemedi; pencere geri getirildi"
            show()
        }
    }

    internal fun onNames(own: Boolean) {
        _ownNames.value = own
        prefs?.edit()?.putBoolean(KEY_NAMES, own)?.apply()
    }

    private fun dirty(on: Boolean) { prefs?.edit()?.putBoolean(KEY_DIRTY, on)?.commit() }

    /** Kabuk komutu; bağlantı koptuysa bir kez yeniden bağlanır. Olmazsa null. */
    private suspend fun run(command: String): String? = withContext(Dispatchers.IO) {
        lock.withLock {
            repeat(2) {
                val s = shell ?: runCatching { AdbShell.connect(approvalMs = 30_000) }.getOrNull()?.also { shell = it } ?: return@withLock null
                runCatching { s.run(command) }.onSuccess { return@withLock it }
                    .onFailure { Log.w(TAG, "ADB: $it"); s.close(); shell = null }
            }
            null
        }
    }

    // ── Komutlar ──

    private const val ACTION_CAMERA = "byd.intent.action.pano"
    private const val ACTION_HEALTH = "byd.intent.action.HEALTHDIALOG_SHOW"
    private const val ACTION_CLOUD = "byd.intent.close_compulsory_registration"
    private const val ACTION_APP = "android.intent.action.POWERON_APP_CHANGE"

    /** Bekçi bu kadar sn yeni işaret görmezse izni geri açar. */
    private const val MISSES = 6
    private const val FILE = "/data/local/tmp/pano_arama"
    internal const val SHOW = "cmd appops set $PKG SYSTEM_ALERT_WINDOW default"
    private const val HIDE = "cmd appops set $PKG SYSTEM_ALERT_WINDOW ignore"

    /**
     * Önce bekçi (ayrı oturumda), o ayaktaysa gizleme. Bekçi "bitti" görünce dokunmadan çıkar. Eski bekçi yeni aramanın
     * gizlemesini bozmasın diye yalnız son [token] onunsa izni açar. Gövdede tek tırnak kullanılamaz.
     */
    internal fun hide(token: String, pid: Int): String {
        val f = "${FILE}_$token"
        val body = "echo \$\$ > $f.pid; son=; bos=0; while [ \$bos -lt $MISSES ]; do sleep 1; simdi=\$(cat $f 2>/dev/null); " +
            "if [ \"\$simdi\" = bitti ]; then rm -f $f $f.pid; exit 0; fi; [ -d /proc/$pid ] || break; " +
            "if [ \"\$simdi\" = \"\$son\" ]; then bos=\$((bos+1)); else bos=0; son=\$simdi; fi; done; " +
            "[ \"\$(cat $FILE)\" = $token ] && $SHOW; rm -f $f $f.pid"
        return "echo $token > $FILE; setsid sh -c '$body' </dev/null >/dev/null 2>&1 & " +
            "i=0; while [ ! -s ${FILE}_$token.pid ] && [ \$i -lt 40 ]; do sleep 0.02; i=\$((i+1)); done; " +
            "${beat(token, 0)} && $HIDE && cmd appops get $PKG SYSTEM_ALERT_WINDOW"
    }

    /** İşaret yazar; yalnızca bekçi yaşıyorsa başarılı olur. */
    internal fun beat(token: String, n: Int): String {
        val f = "${FILE}_$token"
        return "kill -0 \$(cat $f.pid 2>/dev/null) 2>/dev/null && echo $n > $f && echo bekci=var"
    }

    internal fun release(token: String) = "$SHOW; [ -f ${FILE}_$token.pid ] && echo bitti > ${FILE}_$token"

    internal fun hiddenIn(output: String) = output.lines().any { it.trim().startsWith("SYSTEM_ALERT_WINDOW: ignore") }
}
