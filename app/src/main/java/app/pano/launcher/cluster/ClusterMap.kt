package app.pano.launcher.cluster

import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import app.pano.launcher.system.AdbShell
import app.pano.launcher.vehicle.BydSignals
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.ConnectException

/**
 * DENEYSEL, yalnızca P'de: Pano'nun harita ekranını ([ClusterActivity]) sürücü göstergesinde açar (Ayarlar › Araç).
 * Kalıcı ayar değildir; her seferinde elle açılır.
 *
 * Göstergeyi değiştiren çağrı uygulamalara kapalı olduğu için komutlar cihazın kendi ADB kabuğundan gider ([AdbShell]).
 * Sıra `scripts/gosterge-dene.sh` ile aynı: önce bekçi, sonra Pano ekranı, sonra 16 → 3 sn → 35; dönüşte 18 → 1 sn → 0,
 * en son Pano ekranı kapanır (göstergede donuk kare kalmasın). Yalnızca bu dört komut kullanılır ([CODES]).
 *
 * Geri dönüş Pano'ya bağlı değildir: kabukta ayrı oturumda bir bekçi süreci çalışır ([guard]). Pano saniyede bir işaret
 * yazar; süreç ölürse ~1 sn, ana iş parçacığı donarsa ~[MISSES] sn içinde bekçi aracın göstergesini getirir. Her görünüm
 * komutu, bekçi yaşıyorsa çalışır. Sınır: aracın ADB'si kapatılırsa bekçi de ölebilir; o durumda harita ekranı (canlı hızla)
 * açık bırakılır ve ADB dönene kadar geri getirme yinelenir.
 */
object ClusterMap {
    private const val TAG = "ClusterMap"
    internal const val WAIT = 16
    internal const val SHOW = 35
    internal const val BACK = 18
    internal const val NORMAL = 0
    /** Göstergeye gönderilebilecek komutların tamamı. 29/30/31 (boyut) ve 1 (Qt bağlantısını koparır) asla eklenmez. */
    internal val CODES = setOf(WAIT, SHOW, BACK, NORMAL)

    /** Bekçinin işaretsiz beklediği tur (her tur ~1 sn). */
    internal const val MISSES = 8
    /** BYD'nin gösterge sanal ekranı (araçta 26.12.2026'da denendi). */
    private const val DISPLAY = 1
    private const val CHECK_MS = 500L
    private const val BEAT_MS = 1_000L

    enum class Phase { Off, Connecting, Opening, Shown, Closing }
    data class Status(val phase: Phase = Phase.Off, val message: String? = null)

    /** Oturumu bitiren neden; [message] ayar satırında görünür. */
    private class Stop(override val message: String) : Exception(message)

    // Bilerek ana iş parçacığı: arayüz donarsa işaret de kesilir ve bekçi göstergeyi geri getirir.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private var shell: AdbShell? = null
    private var token = ""
    private var activity: ClusterActivity? = null
    private var stopReason: String? = null
    private var beats = 0
    private var beatAt = 0L
    private var gearMisses = 0

    /** Vites kesin P okunmalı; bilinmeyen vites ya da örnek veri yetmez. */
    fun isParked(): Boolean {
        val v = VehicleHub.state.value
        return v.gear == Gear.P && !v.isPreview && !VehicleHub.isDriving.value
    }

    /** Ana iş parçacığından çağrılmalı. */
    fun start(context: Context) {
        if (_status.value.phase != Phase.Off) return
        if (!isParked()) { _status.value = Status(message = "Yalnızca P'deyken açılır"); return }
        VehicleHub.start(context)
        stopReason = null
        gearMisses = 0
        token = SystemClock.elapsedRealtime().toString(36)
        _status.value = Status(Phase.Connecting)
        scope.launch { session() }
    }

    /** Göstergeyi araca geri verir. Açık değilse bir şey yapmaz. */
    fun stop(reason: String) {
        val phase = _status.value.phase
        if (phase == Phase.Off || phase == Phase.Closing) return
        stopReason = reason
    }

    /** [ClusterActivity] açıldı; yalnızca süren oturumun ekranı kabul edilir. */
    internal fun attach(a: ClusterActivity, session: String?): Boolean {
        if (_status.value.phase != Phase.Opening || session != token || activity != null) return false
        activity = a
        return true
    }

    internal fun detach(a: ClusterActivity) { if (activity === a) activity = null }

    private suspend fun session() {
        var switched = false
        val reason = try {
            shell = withContext(Dispatchers.IO) { AdbShell.connect(approvalMs = 30_000) }
            requireSafe()
            unsupported(sh(PROBE, 8_000))?.let { throw Stop(it) }
            if (!alive(sh(guard(token, Process.myPid())))) throw Stop("Geri getirme görevi kurulamadı; göstergeye dokunulmadı.")
            _status.value = Status(Phase.Opening)
            beat()
            sh(open(token), 7_000)
            if (!hold(8_000) { activity != null }) throw Stop("Harita ekranı açılamadı; göstergeye dokunulmadı.")
            hold(3_000) // harita yüklensin
            requireSafe()
            switched = true
            change(WAIT)
            hold(3_000)
            requireSafe()
            change(SHOW)
            _status.value = Status(Phase.Shown)
            hold(null)
            "Kapatıldı"
        } catch (e: Stop) {
            e.message
        } catch (e: ConnectException) {
            if (switched) "Araç bağlantısı kesildi" else "Aracın kablosuz ADB'si kapalı. Pano onu kendisi açmaz."
        } catch (e: Exception) {
            Log.w(TAG, "oturum kesildi: $e")
            if (switched) "Araç bağlantısı kesildi" else "Bağlanılamadı. Ekranda ADB izni sorulduysa onayla ve yeniden dene."
        }
        Log.i(TAG, "kapanıyor: $reason")
        _status.value = Status(Phase.Closing)
        val back = !switched || bringBack()
        // Bekçi artık gerekmiyor. Geri getirme doğrulanmadıysa bırakılır, işini kendisi bitirir.
        if (back) runCatching { sh(release(token)) }
        activity?.finish()
        activity = null
        val s = shell
        shell = null
        withContext(Dispatchers.IO) { s?.close() }
        _status.value = Status(
            message = if (back) reason else "$reason. Geri getirme araçtaki göreve bırakıldı; gösterge düzelmediyse aracın ekranını yeniden başlat.",
        )
    }

    /** [ms] boyunca (null = süresiz) güvenlik koşullarını izler ve işaret gönderir. [done] gerçekleşirse true. */
    private suspend fun hold(ms: Long?, done: (() -> Boolean)? = null): Boolean {
        val end = ms?.let { SystemClock.elapsedRealtime() + it }
        val needsScreen = done == null
        while (true) {
            requireSafe()
            if (needsScreen && activity == null) throw Stop("Harita ekranı kapandı")
            if (done?.invoke() == true) return true
            if (SystemClock.elapsedRealtime() - beatAt >= BEAT_MS) beat()
            val left = end?.let { it - SystemClock.elapsedRealtime() } ?: CHECK_MS
            if (left <= 0) return false
            delay(minOf(CHECK_MS, left))
        }
    }

    /** P'den çıkıldıysa, vites okunamıyorsa ya da kapatma istendiyse [Stop]. */
    private suspend fun requireSafe() {
        stopReason?.let { throw Stop(it) }
        // Vites doğrudan da okunur: VehicleHub saniyede bir yenileniyor, takılırsa son değerde kalır.
        val gear = withContext(Dispatchers.IO) { runCatching { BydSignals.gear() }.getOrNull() }
        gearMisses = if (gear == null) gearMisses + 1 else 0
        if (gear != null && gear != Gear.P || VehicleHub.isDriving.value) throw Stop("Vites P'den çıktı, aracın göstergesi geri geldi")
        if (gearMisses >= 2) throw Stop("Vites okunamadı, aracın göstergesi geri geldi")
        stopReason?.let { throw Stop(it) }
    }

    private suspend fun beat() {
        if (!alive(sh(beat(token, ++beats)))) throw Stop("Geri getirme görevi durdu")
        beatAt = SystemClock.elapsedRealtime()
    }

    private suspend fun change(code: Int) {
        val reply = sh("${beat(token, ++beats)} && ${call(code)}")
        Log.i(TAG, "komut $code: $reply")
        if (!alive(reply)) throw Stop("Geri getirme görevi durdu")
        if (!accepted(reply, 1)) throw Stop("Araç komutu kabul etmedi ($code)")
    }

    /**
     * Aracın göstergesini getirir; bağlantı koptuysa yeniden bağlanır. Vites ne olursa olsun çalışır.
     * false = Pano getiremedi, ama ADB ayakta kaldığı için bekçi getirmiş olmalı. ADB kapandıysa bekçiye güvenilmez:
     * harita ekranı canlı kalır ve ADB dönene kadar denenir.
     */
    private suspend fun bringBack(): Boolean {
        var adbClosed = false
        var tries = 0
        while (true) {
            val result = runCatching {
                val s = shell ?: withContext(Dispatchers.IO) { AdbShell.connect(approvalMs = 30_000) }.also { shell = it }
                withContext(Dispatchers.IO) { s.run(RESTORE, 6_000) }
            }
            Log.i(TAG, "geri: $result")
            if (result.getOrNull()?.let { accepted(it, 2) } == true) return true
            if (result.isFailure) {
                val s = shell
                shell = null
                withContext(Dispatchers.IO) { s?.close() }
            }
            if (result.exceptionOrNull() is ConnectException) adbClosed = true
            if (++tries >= 5 && !adbClosed) return false
            if (adbClosed) _status.value = Status(Phase.Closing, "Aracın ADB'si kapandı; göstergeyi geri getirmek için yeniden aç")
            delay(3_000)
        }
    }

    private suspend fun sh(command: String, timeoutMs: Int = 4_000): String {
        val s = shell ?: throw ConnectException("bağlantı yok")
        return withContext(Dispatchers.IO) { s.run(command, timeoutMs) }
    }

    // ---- Kabuk komutları (birim testli) -------------------------------------

    internal const val PROBE = "echo sdk=\$(getprop ro.build.version.sdk); service check AutoContainer"

    /** Araç uygun değilse nedeni, uygunsa null. */
    internal fun unsupported(output: String): String? {
        val lines = output.lines().map { it.trim() }
        return when {
            "sdk=29" !in lines -> "Yalnızca Android 10 araçlarda çalışır. Göstergeye dokunulmadı."
            "Service AutoContainer: found" !in lines -> "Bu cihazda gösterge hizmeti yok. Göstergeye dokunulmadı."
            else -> null
        }
    }

    internal fun call(code: Int): String {
        require(code in CODES) { "izinsiz gösterge komutu: $code" }
        return "service call AutoContainer 2 i32 1000 i32 $code s16 \"\""
    }

    internal val RESTORE = "${call(BACK)}; sleep 1; ${call(NORMAL)}"

    internal fun open(token: String) =
        "am start --display $DISPLAY -n app.pano.launcher/.cluster.ClusterActivity --es ${ClusterActivity.EXTRA_SESSION} $token"

    private fun file(token: String) = "/data/local/tmp/pano_gosterge_$token"

    /**
     * Ayrı oturumda (setsid) çalışan bekçi: Pano'nun süreci ([pid]) yok olursa ya da işaret [MISSES] tur değişmezse
     * aracın göstergesini iki kez getirir (geç kalan komuta karşı). "bitti" yazılırsa dokunmadan çıkar.
     * Çıktısı boşa gider; yoksa ham ADB kanalı bekçi bitene kadar açık kalır. Gövdede tek tırnak kullanılamaz.
     */
    internal fun guard(token: String, pid: Int): String {
        val f = file(token)
        val body = "echo \$\$ > $f.pid; son=; bos=0; " +
            "while [ \$bos -lt $MISSES ]; do sleep 1; simdi=\$(cat $f 2>/dev/null); " +
            "if [ \"\$simdi\" = bitti ]; then rm -f $f $f.pid; exit 0; fi; " +
            "[ -d /proc/$pid ] || break; " +
            "if [ \"\$simdi\" = \"\$son\" ]; then bos=\$((bos+1)); else bos=0; son=\$simdi; fi; done; " +
            "rm -f $f.pid; $RESTORE; sleep 2; $RESTORE; rm -f $f"
        return "setsid sh -c '$body' </dev/null >/dev/null 2>&1 & sleep 1; ${beat(token, 0)}"
    }

    /** İşaret yazar; yalnızca bekçi yaşıyorsa başarılı olur, arkasına `&&` ile komut eklenebilir. */
    internal fun beat(token: String, n: Int): String {
        val f = file(token)
        return "kill -0 \$(cat $f.pid 2>/dev/null) 2>/dev/null && echo $n > $f && echo bekci=var"
    }

    internal fun release(token: String) = "echo bitti > ${file(token)}"

    internal fun alive(output: String) = output.lines().any { it.trim() == "bekci=var" }

    /** [count] `service call` yanıtının hepsi hatasız mı (ilk sözcük istisna kodudur, 0 = hata yok). */
    internal fun accepted(output: String, count: Int): Boolean {
        val codes = Regex("""Parcel\(\s*(?:0x[0-9a-f]+:\s*)?([0-9a-f]{8})""").findAll(output).map { it.groupValues[1] }.toList()
        return codes.size == count && codes.all { it == "00000000" }
    }
}
