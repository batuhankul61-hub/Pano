package app.pano.launcher.cluster

import android.content.Context
import android.provider.Settings
import android.util.Log
import app.pano.launcher.BuildConfig
import app.pano.launcher.update.Updater
import app.pano.launcher.system.AdbShell
import app.pano.launcher.update.SecretValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.util.concurrent.TimeUnit

/**
 * Gösterge tasarım paketinin Pano içinden güncellenmesi (Ayarlar › Güncelleme). Paket BYD dosyaları içerdiği için gizli
 * depodadır; kullanıcının yalnız o depoyu okuyabilen anahtarıyla iner. Kurulum [ClusterInstall], ADB [AdbShell]: Pano
 * ADB'yi açmaz. Yeniden başlatma ayrı onayla, bir açılışta en çok bir kez gönderilir.
 * Vites/hız şartı bilerek yok (kullanıcı kararı, 31.12.2026); onay sorusu uyarır.
 *
 * **Araçta denenmedi** (aynı adımlar 30.12.2026'da Mac'ten çalıştı).
 */
object ClusterInstaller {
    private const val TAG = "ClusterInstaller"
    private const val API = "https://api.github.com/repos/batuhankul61-hub/pano-devir-ozel/releases/latest"
    private const val PREFS = "pano_cluster_install"
    private const val MAX_SIZE = 40L * 1024 * 1024

    private const val READY = "Yeni gösterge hazır. Görünmesi için gösterge yeniden başlatılmalı."

    val token = SecretValue(PREFS, "gh_token_enc", "pano_cluster_key")

    internal class Package(val manifest: ClusterInstall.Manifest, val url: String, val size: Long)

    sealed interface Status {
        data object Idle : Status
        data class Working(val text: String) : Status
        data class UpToDate(val name: String) : Status
        class Available internal constructor(internal val pkg: Package) : Status {
            val name get() = pkg.manifest.name
            val notes get() = pkg.manifest.notes
        }
        /** Dosyalar hazır; görüntü yeniden başlatınca değişir. */
        data class NeedsRestart(val message: String) : Status
        data class Restarting(val message: String) : Status
        data class Failed(val message: String) : Status
    }

    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    /** Araca yazan ya da yazmak üzere olan iş sürüyor; Pano o sırada güncellenip kapanmamalı. */
    val busy get() = job?.isActive == true
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun boots(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /** Göstergesinde paket olmayan ve anahtar girmemiş kullanıcıya bu bölüm gösterilmez. */
    fun relevant(context: Context): Boolean {
        token.load(context)
        return token.hasValue.value || File(ClusterInstall.ROOT).isDirectory ||
            (BuildConfig.DEBUG && context.getSharedPreferences("pano_debug", Context.MODE_PRIVATE).getBoolean("cluster_install", false))
    }

    /** Araçtaki paketin kısa adı (özetin ilk 8 hanesi); yoksa ya da klasör okunamıyorsa null. */
    fun installed(): String? = File(ClusterInstall.ROOT, "translate").list()?.singleOrNull(PackageProtocol::isOurs)
        ?.removeSuffix(".rcc")?.takeLast(8)

    private fun begin(block: suspend () -> Status) {
        if (job?.isActive == true) return
        job = scope.launch {
            _status.value = try {
                block()
            } catch (e: ClusterInstall.Stop) {
                Status.Failed(e.message.orEmpty())
            } catch (e: ConnectException) {
                Status.Failed("Aracın kablosuz ADB'si kapalı görünüyor. Açıp tekrar dene.")
            } catch (e: IOException) {
                Status.Failed("Bağlantı kesildi (${e.message}). Tekrar dene.")
            } catch (e: Exception) {
                Status.Failed("Olmadı: ${e.message}")
            }
            (_status.value as? Status.Failed)?.let { Log.w(TAG, it.message) }
        }
    }

    private fun working(text: String) {
        Log.i(TAG, text)
        _status.value = Status.Working(text)
    }

    private fun request(url: String, tok: String, accept: String) = Request.Builder().url(url)
        .header("Authorization", "Bearer $tok").header("Accept", accept)
        .header("X-GitHub-Api-Version", "2022-11-28").header("User-Agent", "Pano-launcher").build()

    fun check(context: Context) {
        val app = context.applicationContext
        begin {
            val pending = prefs(app).getString("pending", null)
            if (pending != null && prefs(app).getInt("pending_boot", -1) == boots(app)) return@begin Status.NeedsRestart(pending)
            if (pending != null) prefs(app).edit().remove("pending").remove("pending_boot").apply()
            val tok = token.get(app) ?: return@begin Status.Failed("Önce Gelişmiş bölümüne gizli deponun anahtarını gir.")
            working("Denetleniyor")
            val release = http.newCall(request(API, tok, "application/vnd.github+json")).execute().use { r ->
                when (r.code) {
                    200 -> JSONObject(r.body!!.string())
                    401 -> throw ClusterInstall.Stop("Anahtar geçersiz ya da süresi dolmuş.")
                    403, 404 -> throw ClusterInstall.Stop("Bu anahtar gizli depoyu göremiyor ya da henüz paket yayınlanmadı.")
                    else -> throw ClusterInstall.Stop("GitHub yanıtı: ${r.code}")
                }
            }
            val assets = release.getJSONArray("assets").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            fun asset(name: String) = assets.firstOrNull { it.getString("name") == name } ?: throw ClusterInstall.Stop("Yayında $name yok.")
            val text = http.newCall(request(asset("paket.json").getString("url"), tok, "application/octet-stream")).execute().use { r ->
                if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                r.body!!.string()
            }
            val m = ClusterInstall.Manifest.parse(text) ?: throw ClusterInstall.Stop("Paket bilgisi okunamadı.")
            val rcc = asset("pano.rcc")
            // Kurulum sırasında Pano kapandıysa (31.12.2026: kendi güncellemesi) dosya yerindedir ama seçildiği bilinmez.
            val cut = prefs(app).getString("installing", null) == m.sha
            val sameBoot = prefs(app).getInt("installing_boot", -1) == boots(app)
            if (cut && m.sha.take(8) == installed()) {
                if (connect().use { install(app, it).selected(m) }) {
                    prefs(app).edit().remove("installing").remove("installing_boot").commit()
                    if (sameBoot) return@begin pending(app, READY)
                } else return@begin Status.Available(Package(m, rcc.getString("url"), rcc.getLong("size")))
            }
            when {
                m.sha.take(8) == installed() -> Status.UpToDate(m.name)
                BuildConfig.VERSION_CODE < m.minPano -> Status.Failed("Bu paket Pano 0.2.${m.minPano} ya da yenisini istiyor. Önce Pano'yu güncelle.")
                else -> Status.Available(Package(m, rcc.getString("url"), rcc.getLong("size")))
            }
        }
    }

    /** Harita açıkken gösterge değiştirilmez: haritayı kapatan komutlarla karışır. */
    private fun requireMapClosed() {
        if (ClusterMap.status.value.phase != ClusterMap.Phase.Off) throw ClusterInstall.Stop("Önce göstergedeki haritayı kapat (Ayarlar › Araç).")
    }

    private fun install(app: Context, adb: AdbShell) = ClusterInstall(
        apk = app.applicationInfo.sourceDir, step = ::working,
    ) { command, timeout -> adb.run(command, timeout) }

    private fun connect(): AdbShell {
        working("Araca bağlanılıyor. İzin sorulursa \"Her zaman izin ver\" de.")
        return AdbShell.connect(approvalMs = 30_000)
    }

    private fun pending(app: Context, message: String): Status {
        prefs(app).edit().putString("pending", message).putInt("pending_boot", boots(app)).commit()
        return Status.NeedsRestart(message)
    }

    fun install(context: Context) {
        val pkg = (_status.value as? Status.Available)?.pkg ?: return
        val app = context.applicationContext
        begin {
            requireMapClosed()
            if (Updater.status.value.let { it is Updater.Status.Downloading || it is Updater.Status.Installing }) {
                throw ClusterInstall.Stop("Pano güncelleniyor. Bitince tekrar dene.")
            }
            val tok = token.get(app) ?: throw ClusterInstall.Stop("Anahtar okunamadı.")
            val file = download(app, pkg, tok)
            try {
                connect().use { adb ->
                    prefs(app).edit().putString("installing", pkg.manifest.sha).putInt("installing_boot", boots(app)).commit()
                    install(app, adb).install(pkg.manifest, file.path)
                    // Paket temayı bu klasörden okur; ikisi birlikte gerekir (bkz. ClusterPackage.missingPermissions).
                    adb.run(
                        "pm grant ${app.packageName} android.permission.READ_EXTERNAL_STORAGE; " +
                            "pm grant ${app.packageName} android.permission.WRITE_EXTERNAL_STORAGE; mkdir -p ${ClusterInstall.ROOT}/pano", 15_000,
                    )
                }
                pending(app, READY)
            } finally {
                // Süreç ölürse buraya gelinmez: kayıt kalır, [check] kurulumun nerede kaldığına bakar.
                prefs(app).edit().remove("installing").remove("installing_boot").commit()
                file.delete()
            }
        }
    }

    private fun download(app: Context, pkg: Package, tok: String): File {
        val dir = app.getExternalFilesDir("gosterge") ?: throw ClusterInstall.Stop("Aracın depolaması kullanılamıyor.")
        val file = File(dir, "pano.rcc")
        working("İndiriliyor")
        http.newCall(request(pkg.url, tok, "application/octet-stream")).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            var done = 0L
            var shown = -1L
            r.body!!.byteStream().use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        done += n
                        if (done > MAX_SIZE) throw ClusterInstall.Stop("Paket beklenenden büyük.")
                        out.write(buf, 0, n)
                        val percent = if (pkg.size > 0) done * 100 / pkg.size else 0
                        if (percent != shown) { shown = percent; _status.value = Status.Working("İndiriliyor %$percent") }
                    }
                }
            }
        }
        if (PackageTool.sha256(file) != pkg.manifest.sha) { file.delete(); throw ClusterInstall.Stop("İnen paket bozuk. Tekrar dene.") }
        return file
    }

    /** BYD'nin kendi göstergesine döner (yeniden başlatınca). İnternet ve anahtar istemez. */
    fun remove(context: Context) {
        val app = context.applicationContext
        begin {
            requireMapClosed()
            connect().use { install(app, it).remove() }
            pending(app, "Pano göstergesi kaldırıldı. BYD göstergesi, yeniden başlatınca gelir.")
        }
    }

    /** Orta ekranı ve göstergeyi birlikte yeniden başlatır; aynı açılışta ikinci kez göndermez. */
    fun restart(context: Context) {
        val app = context.applicationContext
        val message = (_status.value as? Status.NeedsRestart)?.message ?: return
        begin {
            try {
                connect().use { adb ->
                    val boot = adb.run(ClusterInstall.BOOT_ID).trim()
                    if (boot.length != 36) throw ClusterInstall.Stop("Araç yanıtı okunamadı. Yeniden başlatılmadı.")
                    if (prefs(app).getString("sent_boot", null) == boot) throw ClusterInstall.Stop("Yeniden başlatma zaten gönderildi. Birkaç dakika bekle; olmadıysa aracı kapatıp aç.")
                    requireMapClosed()
                    prefs(app).edit().putString("sent_boot", boot).commit()
                    Log.i(TAG, "yeniden başlatma gönderiliyor")
                    adb.rebootAll()
                }
            } catch (e: ClusterInstall.Stop) {
                _status.value = Status.Failed(e.message.orEmpty())
                delay(6_000)
                return@begin Status.NeedsRestart(message)
            }
            Status.Restarting("Gösterge ve ekran yeniden başlıyor. Yaklaşık bir dakika sürer, bu sırada yola çıkma.")
        }
    }
}
