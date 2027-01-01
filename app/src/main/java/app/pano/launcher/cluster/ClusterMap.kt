package app.pano.launcher.cluster

import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import app.pano.launcher.system.AdbShell
import app.pano.launcher.vehicle.BydBus
import app.pano.launcher.vehicle.BydSignals
import app.pano.launcher.vehicle.BydWarnings
import app.pano.launcher.vehicle.VehicleHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.ConnectException

/**
 * DENEYSEL: Pano'nun harita ekranını ([ClusterActivity]) sürücü göstergesinde açar (Ayarlar › Araç). Vitesten bağımsızdır.
 * Harita göstergedeyken araç kapanırsa (BYD o sırada Pano'yu durduruyor) sonraki açılışta, hız okunuyor ve uyarı yoksa
 * kendiliğinden geri gelir ([resume], [ClusterMemory]). Kullanıcı, güvenlik ya da hata kapattıysa elle açılır.
 *
 * Harita açıkken BYD kendi hızını gizliyor, bu yüzden hız Pano'nun sorumluluğu: [speed] doğrudan araçtan okunur (GPS'e
 * düşmez) ve gösterge ekranı aynı değeri yazar. Hız [SPEED_LOST_MS]'den uzun okunamazsa ya da araç bir uyarı verirse
 * ([BydWarnings]) aracın göstergesi kendiliğinden geri gelir. Araçtan hiç hız okunmadan göstergeye geçilmez.
 *
 * Göstergeyi değiştiren çağrı uygulamalara kapalı olduğu için komutlar cihazın kendi ADB kabuğundan gider ([AdbShell]).
 * Göstergenin sanal ekranını BYD (`com.xdja.containerservice`) ancak gösterge harita kipine geçince oluşturur; araç yeniden
 * başladıktan sonra yoktur, numarası da sabit değildir ([gaugeDisplay]). Sıra: önce bekçi; ekran varsa Pano ekranı, sonra
 * 16 → 3 sn → 35; ekran yoksa 16 → 3 sn → 35 → ekran oluşunca Pano ekranı (açılmazsa hemen geri dönüş). Dönüşte 18 → 1 sn → 0,
 * en son Pano ekranı kapanır (göstergede donuk kare kalmasın). Bu dört komut ([CODES]) ve geliştirici
 * modundaki gizleme komutları ([Overlay]) dışında komut gönderilmez.
 *
 * Geri dönüş Pano'ya bağlı değildir: kabukta ayrı oturumda bir bekçi süreci çalışır ([guard]). Pano saniyede bir işaret
 * yazar; süreç ölürse ~1 sn, harita göstergedeyken ana iş parçacığı donarsa ~[SHOWN_MISSES] sn içinde bekçi aracın göstergesini getirir. Her görünüm
 * komutu, bekçi yaşıyorsa çalışır. Sınır: aracın ADB'si kapatılırsa bekçi de ölebilir; o durumda harita ekranı (canlı hızla)
 * açık bırakılır ve ADB dönene kadar geri getirme yinelenir.
 */
object ClusterMap {
    private const val TAG = "ClusterMap"
    internal const val WAIT = 16
    internal const val SHOW = 35
    internal const val BACK = 18
    internal const val NORMAL = 0
    /** Haritayı açıp kapatan komutlar; bunların dışında yalnızca [Overlay] komutları gönderilebilir. 29/30/31 (boyut), 1 (Qt bağlantısını koparır) ve 257 (ışık simgeleri; gösterge basit moda düşüyor) asla eklenmez. */
    internal val CODES = setOf(WAIT, SHOW, BACK, NORMAL)

    /**
     * Geliştirici modu: BYD'nin haritanın üstüne çizdiği katmanları gizleme denemesi (ClusterDebug komut listesinden;
     * Atto 2'de DENENMEDİ, etkisiz kalabilir). Yalnızca harita göstergedeyken gönderilir; harita kapanınca geri açılır.
     */
    enum class Overlay(val hide: Int, val show: Int) { AdasBox(13, 12), AdasIcons(259, 260) }

    private val OVERLAY_CODES = Overlay.entries.flatMap { listOf(it.hide, it.show) }.toSet()

    /** Bekçinin işaretsiz beklediği tur (her tur ~1 sn): açılırken uzun, harita göstergedeyken ("s" önekli işaret) kısa. */
    internal const val MISSES = 8
    internal const val SHOWN_MISSES = 3
    /** Araç hızı bundan uzun okunamazsa gösterge araca geri verilir. */
    internal const val SPEED_LOST_MS = 3_000L
    /** Gösterge harita kipindeyken sanal ekranın oluşması ve Pano'nun orada açılması için en uzun süreler; aşılırsa geri dönülür. */
    private const val DISPLAY_MS = 5_000L
    private const val SCREEN_MS = 5_000L
    private const val CHECK_MS = 500L
    private const val BEAT_MS = 1_000L
    private const val SHOWN_BEAT_MS = 500L
    private const val WARN_MS = 500L
    /** Tek seferlik bozuk okuma göstergeyi kapatmasın: uyarı art arda bu kadar turda görülmeli ([BydWarnings.confirmed]). */
    private const val WARN_READS = 2
    /** Araç kapanışı bu aralıkla yoklanır; BYD, uykudan ~0,7 sn sonra Pano'yu durduruyor. */
    private const val POWER_MS = 100L
    /** Kendiliğinden açmadan önce koşullar kesintisiz bu kadar sağlanmalı (kontak açılırken ikazlar kısa süre yanar). */
    internal const val SETTLE_MS = 5_000L
    /** Pano'nun göstergedeki haritası bu süreden önce hazırsa beklenmez (çoğu zaman önbellekten hemen gelir). */
    private const val MAP_MS = 3_000L
    private const val QUICK_MS = 100L
    /** Araç açıldıktan sonra koşullar bu sürede sağlanmazsa vazgeçilir. */
    private const val RESUME_MS = 60_000L
    private const val RESUME_TRIES = 3
    private const val RETRY_MS = 10_000L

    /** [Waiting]: araç yeniden açıldı, harita güvenlik koşulları sağlanınca kendiliğinden gelecek. */
    enum class Phase { Off, Waiting, Connecting, Opening, Shown, Closing }
    /** [warningsReadable] false: araç ikaz sinyali vermiyor, uyarıda kendiliğinden dönüş çalışmaz (null = henüz bilinmiyor). [notice] göstergeyi kapatmayan ikaz ve kodu. */
    data class Status(val phase: Phase = Phase.Off, val message: String? = null, val warningsReadable: Boolean? = null, val notice: String? = null)

    /** Oturumu bitiren neden; [message] ayar satırında görünür. */
    private class Stop(override val message: String, val safety: Boolean = false) : Exception(message)

    // Bilerek ana iş parçacığı: arayüz donarsa işaret de kesilir ve bekçi göstergeyi geri getirir.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private var shell: AdbShell? = null
    private var token = ""
    private var activity: ClusterActivity? = null
    private var stopReason: String? = null
    private var stopByUser = false
    private var memory: ClusterMemory? = null
    private var power: PowerManager? = null
    private var resuming: Job? = null
    private var startupChecked = false
    private var beats = 0
    private var beatAt = 0L
    @Volatile private var shown = false

    private val _hidden = MutableStateFlow<Set<Overlay>>(emptySet())
    /** Gizlenmesi istenen katmanlar. Kalıcı değil: Pano yeniden başlayınca boşalır. */
    val hidden: StateFlow<Set<Overlay>> = _hidden.asStateFlow()
    private val _replies = MutableStateFlow<Map<Overlay, Boolean>>(emptyMap())
    /** Aracın son komuta yanıtı: true = kabul etti (görüntünün değiştiği anlamına gelmez), false = reddetti. */
    val replies: StateFlow<Map<Overlay, Boolean>> = _replies.asStateFlow()
    /** Bu oturumda araca gönderilmiş son hâl; içindeki her katman kapanışta geri açılır. */
    private val sent = LinkedHashMap<Overlay, Boolean>()

    /** Ana iş parçacığından çağrılmalı. Harita göstergede değilse gösterildiğinde uygulanır. */
    fun setHidden(overlay: Overlay, hide: Boolean) {
        _hidden.value = if (hide) _hidden.value + overlay else _hidden.value - overlay
    }

    fun showAllOverlays() { _hidden.value = emptySet() }

    // Okuyucular ayrı iş parçacığında: araç servisi takılırsa yalnızca okuma durur, süre denetimi sürer.
    private var watchers: List<Job> = emptyList()
    private val _speed = MutableStateFlow<Int?>(null)
    /** Araçtan okunan canlı hız (km/s); okunamıyorsa null. GPS kullanılmaz. */
    val speed: StateFlow<Int?> = _speed.asStateFlow()
    @Volatile private var speedAt = 0L
    /** Göstergeyi araca geri verdiren ikazlar; art arda iki okumada görülmüş olanlar. */
    @Volatile private var warnings: List<BydWarnings.Signal> = emptyList()
    private val _notices = MutableStateFlow<List<BydWarnings.Signal>>(emptyList())
    /** Göstergeyi kapatmayan, yalnızca ekrana yazılan ikazlar. */
    internal val notices: StateFlow<List<BydWarnings.Signal>> = _notices.asStateFlow()
    @Volatile private var warningsRead: Boolean? = null
    @Volatile private var warningsAt = 0L
    /** Başarılı ikaz okuması sayısı; [WARN_READS] olmadan "uyarı yok" denmez. */
    @Volatile private var warningReads = 0
    /** Göstergedeki harita çizildi mi ([mapReady]). */
    private var mapDrawn = false
    private var askedAt = 0L
    /** İkaz sinyalleri şu an okunuyor mu (null = henüz bakılmadı); takılan okuma da "okunmuyor" sayılır. */
    private val warningsReadable: Boolean?
        get() = warningsRead?.let { it && !readingLost(SystemClock.elapsedRealtime(), warningsAt) }

    /** Ana iş parçacığından çağrılmalı. */
    fun start(context: Context) {
        if (_status.value.phase != Phase.Off) return
        prepare(context)
        memory?.forRoute = false
        askedAt = SystemClock.elapsedRealtime()
        VehicleHub.start(context)
        startWatchers(context.applicationContext)
        begin()
        scope.launch { if (session() == End.CarOff) waitForCar(context.applicationContext) }
    }

    /** Son açılışı kullanıcı değil, başlayan rota yaptı. */
    internal val openedForRoute: Boolean get() = memory?.forRoute == true

    /** Rota için kendiliğinden açar ([ClusterRoute]): önce hızın okunduğu ve uyarı olmadığı görülür. Ana iş parçacığından çağrılmalı. */
    internal fun startWhenSafe(context: Context) {
        if (_status.value.phase != Phase.Off) return
        prepare(context)
        memory?.forRoute = true
        VehicleHub.start(context)
        // Araç zaten açık ve kullanılıyor: ikazların kontak açılışındaki gibi durulması beklenmez.
        waitForCar(context.applicationContext, carRunning = true)
    }

    private fun prepare(context: Context) {
        if (memory == null) memory = ClusterMemory(context)
        if (power == null) power = context.applicationContext.getSystemService(PowerManager::class.java)
    }

    private fun begin() {
        stopReason = null
        stopByUser = false
        shown = false
        mapDrawn = false
        sent.clear()
        _replies.value = emptyMap()
        token = SystemClock.elapsedRealtime().toString(36)
        _status.value = Status(Phase.Connecting)
    }

    private fun awake() = power?.isInteractive != false

    /**
     * Süreç başına bir kez, Pano başlarken (ana iş parçacığı): harita araç kapandığı için gittiyse araç açılınca geri getirir.
     * Pano araç açıkken ölmüşse (çökme) getirmez, yalnızca nedeni yazar.
     */
    fun resume(context: Context) {
        if (startupChecked) return
        startupChecked = true
        prepare(context)
        val m = memory ?: return
        if (_status.value.phase != Phase.Off) return
        // Rota Pano yeniden başlayınca kalmaz; onun için açılmış harita da kendiliğinden dönmez.
        if (m.forRoute) { m.forget(); m.forRoute = false }
        val what = ClusterMemory.atStartup(m.open, m.carOff, awake())
        Log.i(TAG, "başlangıç: $what")
        when (what) {
            ClusterMemory.Startup.Resume -> {
                if (!m.carOff) m.carTurnedOff(System.currentTimeMillis())
                VehicleHub.start(context)
                waitForCar(context.applicationContext)
            }
            ClusterMemory.Startup.Unexpected -> m.closed(ClusterMemory.UNEXPECTED_REASON, System.currentTimeMillis())
            ClusterMemory.Startup.Nothing -> Unit
        }
        if (_status.value.phase == Phase.Off) _status.value = Status(message = m.lastClosing?.text)
    }

    /** Aracın açılmasını ve güvenlik koşullarını bekler, sonra haritayı açar. Göstergeye dokunulmadan olan hatalarda yeniden dener. */
    private fun waitForCar(app: Context, carRunning: Boolean = false) {
        askedAt = SystemClock.elapsedRealtime()
        resuming?.cancel()
        _status.value = Status(Phase.Waiting)
        resuming = scope.launch {
            var tries = 0
            var running = carRunning
            while (true) {
                _status.value = Status(Phase.Waiting)
                awaitSafeCar(app, running)?.let { giveUp(it); return@launch }
                running = false // yeniden denemede ve araç kapanıp açıldıktan sonra uzun gözlem
                begin()
                // Oturum ayrı işte: kapatma isteği onu yarıda kesmesin, geri dönüş her zaman tamamlansın.
                val end = scope.async { session() }.await()
                when {
                    end == End.CarOff -> tries = 0
                    end == End.Untouched && ++tries < RESUME_TRIES -> { _status.value = Status(Phase.Waiting); delay(RETRY_MS) }
                    else -> { if (end == End.Untouched) memory?.forget(); return@launch }
                }
            }
        }
    }

    private fun giveUp(why: String) {
        memory?.forget()
        stopWatchers()
        Log.i(TAG, "kendiliğinden açılmadı: $why")
        _status.value = Status(message = "Kendiliğinden açılmadı: $why. Elle açabilirsin.")
    }

    /**
     * Koşullar kesintisiz bu kadar sağlanmalı: araç yeni açıldıysa [SETTLE_MS]. Araç zaten çalışırken hız ve iki temiz ikaz
     * okuması yeter; elle açmada da aynısı aranır ([awaitVehicle]).
     */
    internal fun settleMs(carRunning: Boolean, slept: Boolean) = if (carRunning && !slept) 0L else SETTLE_MS

    /** Koşullar [settleMs] boyunca kesintisiz sağlanınca null; araç açıkken [RESUME_MS] içinde sağlanmazsa nedeni. */
    private suspend fun awaitSafeCar(app: Context, carRunning: Boolean): String? {
        var slept = false
        var awakeAt: Long? = null
        var goodAt: Long? = null
        while (true) {
            val now = SystemClock.elapsedRealtime()
            if (!awake()) {
                slept = true
                if (awakeAt != null) stopWatchers()
                awakeAt = null
                goodAt = null
                delay(CHECK_MS)
                continue
            }
            // Araç uykudayken sinyal okunmaz; açılınca okuma sıfırdan başlar, eski değer sayılmaz.
            val since = awakeAt ?: now.also { awakeAt = it; startWatchers(app) }
            val why = blocker(readingLost(now, speedAt), warningsReadable, warnings.firstOrNull()?.detail)
            if (why == null) {
                val good = goodAt ?: now.also { goodAt = it }
                if (warningReads >= WARN_READS && now - good >= settleMs(carRunning, slept)) return null
            } else {
                goodAt = null
                if (now - since >= RESUME_MS) return why
            }
            delay(if (settleMs(carRunning, slept) == 0L) QUICK_MS else CHECK_MS)
        }
    }

    /** Haritanın kendiliğinden açılmasını engelleyen neden; engel yoksa null. İkazlar okunamıyorsa "uyarı yok" sayılmaz. */
    internal fun blocker(speedLost: Boolean, warningsReadable: Boolean?, warning: String?): String? = when {
        speedLost -> "hız araçtan okunamıyor"
        warning != null -> "araç uyarısı: $warning"
        warningsReadable != true -> "araç uyarıları okunamıyor"
        else -> null
    }

    private fun stopWatchers() {
        watchers.forEach { it.cancel() }
        watchers = emptyList()
        _speed.value = null
    }

    private fun startWatchers(app: Context) {
        watchers.forEach { it.cancel() }
        _speed.value = null
        speedAt = 0L
        warnings = emptyList()
        _notices.value = emptyList()
        warningsRead = null
        warningReads = 0
        watchers = listOf(
            scope.launch(Dispatchers.IO) {
                BydBus.init(app)
                while (isActive) {
                    val kmh = runCatching { BydSignals.speedKmh() }.getOrNull()
                    if (kmh != null) speedAt = SystemClock.elapsedRealtime()
                    _speed.value = kmh
                    delay(CHECK_MS)
                }
            },
            scope.launch(Dispatchers.IO) {
                // Harita göstergedeyken araç kapanırsa Pano durdurulmadan önce yazılmalı.
                while (isActive) {
                    if (shown) {
                        val m = memory
                        val off = !awake()
                        if (m != null && off != m.carOff) if (off) m.carTurnedOff(System.currentTimeMillis()) else m.shown()
                    }
                    delay(POWER_MS)
                }
            },
            scope.launch(Dispatchers.IO) {
                BydBus.init(app)
                var last: BydWarnings.Reading? = null
                while (isActive) {
                    val r = runCatching { BydWarnings.read() }.getOrNull()
                    if (r != null) {
                        warnings = BydWarnings.confirmed(last?.critical.orEmpty(), r.critical)
                        _notices.value = BydWarnings.confirmed(last?.notices.orEmpty(), r.notices)
                        last = r
                        warningsAt = SystemClock.elapsedRealtime()
                        warningsRead = r.readable
                        warningReads++
                    }
                    delay(WARN_MS)
                }
            },
        )
    }

    /**
     * Göstergeyi araca geri verir ya da kendiliğinden açılmayı iptal eder. Açık değilse bir şey yapmaz.
     * [byUser] ise harita sonraki açılışta da gelmez.
     */
    fun stop(reason: String, byUser: Boolean = true) {
        when (_status.value.phase) {
            Phase.Off, Phase.Closing -> return
            Phase.Waiting -> {
                if (!byUser) return
                resuming?.cancel()
                memory?.forget()
                stopWatchers()
                _status.value = Status(message = memory?.lastClosing?.text)
            }
            else -> { stopReason = reason; stopByUser = byUser }
        }
    }

    /** Oturumun sonu. [Untouched]: göstergeye geçilmeden bitti; [CarOff]: araç kapandı, harita geri gelecek. */
    private enum class End { Closed, CarOff, Untouched }

    /** [ClusterActivity] açıldı; yalnızca süren oturumun ekranı kabul edilir. */
    internal fun attach(a: ClusterActivity, session: String?): Boolean {
        if (_status.value.phase != Phase.Opening || session != token || activity != null) return false
        activity = a
        return true
    }

    internal fun detach(a: ClusterActivity) { if (activity === a) activity = null }

    /** [ClusterScreen]: göstergedeki haritanın stili yüklendi. Ana iş parçacığından çağrılır. */
    internal fun mapReady() { if (!mapDrawn) { mapDrawn = true; step("harita hazır") } }

    /** Açılışın hangi adımda ne kadar sürdüğü, istekten itibaren (araçta logcat'ten okunur). */
    private fun step(what: String) { Log.i(TAG, "$what: ${SystemClock.elapsedRealtime() - askedAt} ms") }

    private suspend fun session(): End {
        var switched = false
        var safety = false
        val reason = try {
            step("araç uygun")
            shell = withContext(Dispatchers.IO) { AdbShell.connect(approvalMs = 30_000) }
            step("bağlandı")
            awaitVehicle()
            requireSafe()
            unsupported(sh(PROBE, 8_000))?.let { throw Stop(it) }
            if (!alive(sh(guard(token, Process.myPid())))) throw Stop("Geri getirme görevi kurulamadı; göstergeye dokunulmadı.")
            _status.value = Status(Phase.Opening)
            beat()
            val existing = gaugeDisplay(sh(DISPLAYS))
            Log.i(TAG, "gösterge ekranı: ${existing ?: "yok, araçtan istenecek"}")
            if (existing != null) {
                openScreen(existing)
                if (!hold(8_000) { activity != null }) throw Stop("Harita ekranı açılamadı; göstergeye dokunulmadı.")
                step("ekran açıldı")
                hold(MAP_MS, screen = true) { mapDrawn }
            }
            requireSafe()
            switched = true
            change(WAIT)
            // Pano ekranı henüz yoksa eksikliği oturumu bitirmesin.
            if (existing != null) hold(3_000) else hold(3_000) { false }
            requireSafe()
            change(SHOW)
            if (existing == null) {
                val created = awaitDisplay() ?: throw Stop("Araç gösterge ekranını oluşturmadı; aracın göstergesi geri geldi")
                openScreen(created)
                if (!hold(SCREEN_MS) { activity != null }) throw Stop("Harita ekranı açılamadı; aracın göstergesi geri geldi")
            }
            memory?.shown()
            shown = true
            beat()
            step("göstergede")
            _status.value = shownStatus()
            hold(null)
            "Kapatıldı"
        } catch (e: Stop) {
            safety = e.safety
            if (switched && e.safety) "${e.message}; aracın göstergesi geri geldi" else e.message
        } catch (e: ConnectException) {
            if (switched) "Araç bağlantısı kesildi" else "Aracın kablosuz ADB'si kapalı. Pano onu kendisi açmaz."
        } catch (e: Exception) {
            Log.w(TAG, "oturum kesildi: $e")
            if (switched) "Araç bağlantısı kesildi" else "Bağlanılamadı. Ekranda ADB izni sorulduysa onayla ve yeniden dene."
        }
        Log.i(TAG, "kapanıyor: $reason")
        val wasShown = shown
        shown = false
        // Neden, geri getirmeden önce yazılır: süreç bu sırada ölse de kaybolmasın.
        val returns = wasShown && ClusterMemory.returnsAfter(stopByUser, carOff = !awake() || memory?.carOff == true)
        if (returns) { if (memory?.carOff != true) memory?.carTurnedOff(System.currentTimeMillis()) }
        else if (switched) memory?.closed(reason, System.currentTimeMillis())
        else if (stopByUser || safety) memory?.forget()
        _status.value = Status(Phase.Closing)
        val back = !switched || bringBack()
        // Bekçi artık gerekmiyor. Geri getirme doğrulanmadıysa bırakılır, işini kendisi bitirir.
        if (back) {
            // Gizlenen katmanlar geri açılmadan bekçi bırakılmaz; olmazsa bekçi kendisi açar.
            val reopened = sent.isEmpty() || runCatching { accepted(sh(reopen(sent.keys), 6_000), sent.size) }.getOrDefault(false)
            Log.i(TAG, "gizlenenler geri açıldı: $reopened")
            if (reopened) runCatching { sh(release(token)) }
        }
        sent.clear()
        _replies.value = emptyMap()
        activity?.finish()
        activity = null
        stopWatchers()
        val s = shell
        shell = null
        withContext(Dispatchers.IO) { s?.close() }
        _status.value = Status(
            message = if (back) (if (switched) memory?.lastClosing?.text ?: reason else reason) else "$reason. Geri getirme araçtaki göreve bırakıldı; gösterge düzelmediyse aracın ekranını yeniden başlat.",
        )
        return when {
            returns -> End.CarOff
            switched || stopByUser || safety -> End.Closed
            else -> End.Untouched
        }
    }

    /** [ms] boyunca (null = süresiz) güvenlik koşullarını izler ve işaret gönderir. [done] gerçekleşirse true. [screen]: Pano ekranı kapanırsa oturum biter. */
    private suspend fun hold(ms: Long?, screen: Boolean = false, done: (() -> Boolean)? = null): Boolean {
        val end = ms?.let { SystemClock.elapsedRealtime() + it }
        val needsScreen = screen || done == null
        while (true) {
            requireSafe()
            if (needsScreen && activity == null) throw Stop("Harita ekranı kapandı")
            if (done?.invoke() == true) return true
            if (shown) syncOverlays()
            if (shown && _status.value.phase == Phase.Shown) _status.value = shownStatus()
            if (SystemClock.elapsedRealtime() - beatAt >= if (shown) SHOWN_BEAT_MS else BEAT_MS) beat()
            val left = end?.let { it - SystemClock.elapsedRealtime() } ?: CHECK_MS
            if (left <= 0) return false
            delay(minOf(if (done != null) QUICK_MS else CHECK_MS, left))
        }
    }

    private suspend fun openScreen(display: Int) {
        Log.i(TAG, "ekran $display açılıyor: ${sh(open(token, display), 7_000)}")
    }

    /** Gösterge harita kipine geçince BYD'nin oluşturduğu ekranı bekler; [DISPLAY_MS] içinde gelmezse null. */
    private suspend fun awaitDisplay(): Int? {
        val end = SystemClock.elapsedRealtime() + DISPLAY_MS
        while (true) {
            gaugeDisplay(sh(DISPLAYS))?.let { return it }
            if (SystemClock.elapsedRealtime() >= end) return null
            hold(300) { false }
        }
    }

    /** Göstergeye geçmeden önce: hız araçtan okunuyor ve ikaz sinyallerine en az [WARN_READS] kez bakıldı mı. */
    private suspend fun awaitVehicle() {
        val end = SystemClock.elapsedRealtime() + SPEED_LOST_MS
        while (speedAt == 0L || warningReads < WARN_READS) {
            stopReason?.let { throw Stop(it) }
            if (SystemClock.elapsedRealtime() >= end) {
                if (speedAt == 0L) throw Stop("Hız araçtan okunamıyor. Göstergeye dokunulmadı.")
                break // uyarı okuması takıldı; durum satırı bunu söyler
            }
            delay(100)
        }
    }

    private fun shownStatus() =
        Status(Phase.Shown, warningsReadable = warningsReadable, notice = _notices.value.firstOrNull()?.detail)

    /** Kapatma istendiyse, hız uzun süredir okunamıyorsa ya da araç uyarı veriyorsa [Stop]. Vites önemsizdir. */
    private fun requireSafe() {
        stopReason?.let { throw Stop(it) }
        if (readingLost(SystemClock.elapsedRealtime(), speedAt)) {
            _speed.value = null // takılan okuma eski hızı ekranda bırakmasın
            throw Stop("Hız araçtan okunamadı", safety = true)
        }
        warnings.firstOrNull()?.let {
            Log.w(TAG, "araç uyarısı, gösterge araca veriliyor: ${warnings.joinToString { w -> w.detail }}")
            throw Stop("Araç uyarısı: ${it.detail}", safety = true)
        }
    }

    /** İstenen gizleme hâlini araca gönderir. Reddedilen komut haritayı kapatmaz, yalnızca ayar satırında yazar. */
    private suspend fun syncOverlays() {
        for (o in Overlay.entries) {
            val hide = o in _hidden.value
            if (hide == (sent[o] ?: false)) continue
            sent[o] = hide
            // Geri açma listesi komuttan önce yazılır: Pano hemen ardından ölse de bekçi katmanı açar.
            val reply = sh("${beat(token, ++beats, shown)} && ${remember(token, sent.keys)} && ${call(if (hide) o.hide else o.show)}")
            Log.i(TAG, "katman $o gizli=$hide: $reply")
            if (!alive(reply)) throw Stop("Geri getirme görevi durdu")
            beatAt = SystemClock.elapsedRealtime()
            _replies.value = _replies.value + (o to accepted(reply, 1))
        }
    }

    private suspend fun beat() {
        if (!alive(sh(beat(token, ++beats, shown)))) throw Stop("Geri getirme görevi durdu")
        beatAt = SystemClock.elapsedRealtime()
    }

    private suspend fun change(code: Int) {
        val reply = sh("${beat(token, ++beats, shown)} && ${call(code)}")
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
        require(code in CODES || code in OVERLAY_CODES) { "izinsiz gösterge komutu: $code" }
        return "service call AutoContainer 2 i32 1000 i32 $code s16 \"\""
    }

    internal val RESTORE = "${call(BACK)}; sleep 1; ${call(NORMAL)}"

    /** Gizlenen katmanları geri açan komutlar. */
    internal fun reopen(overlays: Collection<Overlay>) = overlays.joinToString("; ") { call(it.show) }

    /** Geri açma komutlarını bekçinin çalıştıracağı dosyaya yazar. */
    internal fun remember(token: String, overlays: Collection<Overlay>) = "echo '${reopen(overlays)}' > ${file(token)}.gizli"

    internal const val DISPLAYS = "dumpsys display | grep mBaseDisplayInfo="

    /** [DISPLAYS] çıktısındaki gösterge ekranının numarası: BYD hizmetinin sanal ekranı, sahibi yazmıyorsa 1280×480 olan. Yoksa null. */
    internal fun gaugeDisplay(output: String): Int? {
        val screens = output.lines().mapNotNull { line ->
            val id = Regex("""displayId (\d+)""").find(line)?.groupValues?.get(1)?.toIntOrNull()
            if (id == null || id == 0) null else id to line
        }
        return (screens.firstOrNull { "owner com.xdja.containerservice" in it.second }
            ?: screens.firstOrNull { "real 1280 x 480" in it.second })?.first
    }

    internal fun open(token: String, display: Int) =
        "am start --display $display -n app.pano.launcher/.cluster.ClusterActivity --es ${ClusterActivity.EXTRA_SESSION} $token"

    private fun file(token: String) = "/data/local/tmp/pano_gosterge_$token"

    /**
     * Ayrı oturumda (setsid) çalışan bekçi: Pano'nun süreci ([pid]) yok olursa ya da işaret [MISSES] (harita göstergedeyken
     * [SHOWN_MISSES]) tur değişmezse aracın göstergesini iki kez getirir (geç kalan komuta karşı). "bitti" yazılırsa dokunmadan çıkar.
     * Bekçi numarasını yazana kadar (en çok 20 tur) beklenir. Çıktısı boşa gider; yoksa ham ADB kanalı bekçi bitene kadar açık kalır. Gövdede tek tırnak kullanılamaz.
     */
    internal fun guard(token: String, pid: Int): String {
        val f = file(token)
        val body = "echo \$\$ > $f.pid; son=; bos=0; sinir=$MISSES; " +
            "while [ \$bos -lt \$sinir ]; do sleep 1; simdi=\$(cat $f 2>/dev/null); " +
            "if [ \"\$simdi\" = bitti ]; then rm -f $f $f.pid $f.gizli; exit 0; fi; " +
            "[ -d /proc/$pid ] || break; " +
            "if [ \"\$simdi\" = \"\$son\" ]; then bos=\$((bos+1)); else bos=0; son=\$simdi; fi; " +
            "case \"\$simdi\" in s*) sinir=$SHOWN_MISSES;; esac; done; " +
            "rm -f $f.pid; $RESTORE; sleep 2; $RESTORE; [ -f $f.gizli ] && sh $f.gizli; rm -f $f $f.gizli"
        return "setsid sh -c '$body' </dev/null >/dev/null 2>&1 & n=0; while [ ! -s $f.pid ] && [ \$n -lt 20 ]; do sleep 0.1 || sleep 1; n=\$((n+1)); done; ${beat(token, 0)}"
    }

    /** İşaret yazar; yalnızca bekçi yaşıyorsa başarılı olur, arkasına `&&` ile komut eklenebilir. */
    internal fun beat(token: String, n: Int, shown: Boolean = false): String {
        val f = file(token)
        return "kill -0 \$(cat $f.pid 2>/dev/null) 2>/dev/null && echo ${if (shown) "s" else ""}$n > $f && echo bekci=var"
    }

    internal fun release(token: String) = "echo bitti > ${file(token)}"

    /** Son başarılı araç okuması ([at]) [SPEED_LOST_MS]'den eski mi. */
    internal fun readingLost(now: Long, at: Long): Boolean = now - at > SPEED_LOST_MS

    internal fun alive(output: String) = output.lines().any { it.trim() == "bekci=var" }

    /** [count] `service call` yanıtının hepsi hatasız mı (ilk sözcük istisna kodudur, 0 = hata yok). */
    internal fun accepted(output: String, count: Int): Boolean {
        val codes = Regex("""Parcel\(\s*(?:0x[0-9a-f]+:\s*)?([0-9a-f]{8})""").findAll(output).map { it.groupValues[1] }.toList()
        return codes.size == count && codes.all { it == "00000000" }
    }
}
