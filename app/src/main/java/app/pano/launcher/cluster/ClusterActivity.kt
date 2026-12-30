package app.pano.launcher.cluster

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.pano.launcher.media.MediaHub
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.settings.Settings
import app.pano.launcher.settings.VisualTheme
import app.pano.launcher.ui.ProvideMapHolder
import app.pano.launcher.ui.theme.PanoTheme
import app.pano.launcher.vehicle.VehicleHub

/**
 * DENEYSEL: sürücü göstergesi için Pano ekranı ([ClusterScreen], 1280×480 tasarım).
 *
 * Göstergeye kendisi geçemez: BYD'nin `AutoContainer.sendInfo` çağrısı uygulamalara kapalı
 * (`checkSendPermissionAndAllowType`), yalnızca ADB kabuğu (uid 2000) yapabiliyor. Sıra, araçta 26.12.2026'da
 * denendi (DiLink 3.0, Atto 2; kaynak: byd-dashcast ve BYDMate belgeleri):
 * ```
 * adb shell service call AutoContainer 2 i32 1000 i32 16 s16 '""'   # BYD göstergesi bekleme
 * adb shell service call AutoContainer 2 i32 1000 i32 35 s16 '""'   # 1280×480 sanal ekran (display 1)
 * adb shell am start --display 1 -n app.pano.launcher/.cluster.ClusterActivity --ei sure 15
 * # geri: 18, 1 sn, 0  (her durumda gönder)
 * ```
 * 29/30/31 (gösterge boyutu) ve 1 (Qt bağlantısını koparır) asla gönderilmez.
 *
 * Ayarlar › Araç'tan açılınca bu sırayı [ClusterMap] yapar (`oturum`).
 *
 * Güvenlik: `sure` saniye sonra kendini kapatır (varsayılan 15, en çok 120). Ana ekranda (display 0) açılırsa
 * `onizleme` verilmedikçe hemen kapanır; orta ekranı örtmesin.
 */
class ClusterActivity : ComponentActivity() {
    companion object {
        private const val TAG = "ClusterScreen"
        const val EXTRA_SECONDS = "sure"
        /** [ClusterMap] oturumu: süre sınırı yok, ekranı o kapatır. Geçerli oturum değilse hemen kapanır. */
        const val EXTRA_SESSION = "oturum"
        const val EXTRA_PREVIEW = "onizleme"
        /** Ölçüm ızgarasını tasarımın üstüne çizer (BYD katmanlarının yerini fotoğraftan ölçmek için). */
        const val EXTRA_GRID = "izgara"
        /** Yalnızca `onizleme` ile: ayarı değiştirmeden başka bir temayı göster ([VisualTheme] adı). */
        const val EXTRA_THEME = "tema"
        /** Yalnızca `onizleme` ile: örnek hız (bu değer), vites ve yön; ekranda "Örnek veri" yazar. */
        const val EXTRA_SAMPLE = "ornek"
        /** Yalnızca `ornek` ile: örnek hız sınırı; örnek hız bunu aşınca rakam kırmızı olur. */
        const val EXTRA_LIMIT = "sinir"
        /** Yalnızca `onizleme` ile: gösterge paketi kuruluymuş gibi yalnız haritayı göster. */
        const val EXTRA_PACKAGE = "paket"
        private const val DEFAULT_SECONDS = 15
        private const val MAX_SECONDS = 120
    }

    private val handler = Handler(Looper.getMainLooper())
    private var session: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val displayId = display?.displayId ?: Display.DEFAULT_DISPLAY
        val preview = intent.getBooleanExtra(EXTRA_PREVIEW, false)
        if (displayId == Display.DEFAULT_DISPLAY && !preview) {
            Log.w(TAG, "ana ekranda açıldı, kapatılıyor (önizleme için --ez $EXTRA_PREVIEW true)")
            finish()
            return
        }
        session = intent.getStringExtra(EXTRA_SESSION)
        if (session != null) {
            if (!ClusterMap.attach(this, session)) {
                Log.w(TAG, "geçersiz oturum, kapanıyor")
                finish()
                return
            }
            Log.i(TAG, "açıldı: ekran $displayId, Ayarlar'dan")
        } else {
            val seconds = intent.getIntExtra(EXTRA_SECONDS, DEFAULT_SECONDS).coerceIn(1, MAX_SECONDS)
            Log.i(TAG, "açıldı: ekran $displayId, $seconds sn")
            handler.postDelayed({ Log.i(TAG, "süre doldu, kapanıyor"); finish() }, seconds * 1000L)
        }

        // Pano'nun süreci genelde zaten çalışıyor; değilse veri kaynakları burada başlar (hepsi tekrar çağrıya dayanıklı).
        Settings.load(this)
        VehicleHub.start(this)
        MediaHub.start(this)
        PanoNav.init(this)
        ClusterPackage.start(this)

        val grid = intent.getBooleanExtra(EXTRA_GRID, false)
        val other = if (preview) VisualTheme.entries.find { it.name == intent.getStringExtra(EXTRA_THEME) } else null
        val sample = intent.getIntExtra(EXTRA_SAMPLE, -1).takeIf { preview && session == null && displayId == Display.DEFAULT_DISPLAY && it >= 0 }
        val sampleLimit = intent.getIntExtra(EXTRA_LIMIT, -1).takeIf { sample != null && it > 0 }
        val mapOnly = preview && intent.getBooleanExtra(EXTRA_PACKAGE, false)
        if (preview) WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        setContent {
            // Tema Pano'da değişince gösterge de anında değişir.
            val style = Settings.state.value.let { if (other != null) it.copy(look = other) else it }
            PanoTheme(style) { ProvideMapHolder { ClusterScreen(grid, liveSpeed = session != null, sampleSpeed = sample, sampleLimit = sampleLimit, previewPackage = mapOnly) } }
        }
    }

    /** Gösterge ekranı kaldırılırsa Android etkinliği orta ekrana taşır; orada kalmasın. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (session != null && display?.displayId == Display.DEFAULT_DISPLAY) finish()
    }

    override fun onDestroy() {
        if (session != null) ClusterMap.detach(this)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
