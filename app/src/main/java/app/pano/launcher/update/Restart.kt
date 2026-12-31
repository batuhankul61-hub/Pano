package app.pano.launcher.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.pano.launcher.BuildConfig
import app.pano.launcher.MainActivity

/**
 * Güncelleme kurulunca Android eski Pano'yu kapatır ve kendisi yeniden açmaz. Kurulum Pano'nun içinden
 * başlatıldıysa yeni sürüm kendini öne getirir. Arka plandan etkinlik açmak için "diğer uygulamaların üzerinde"
 * izni gerekir (araçta var). BYD bu yayını engellerse Pano elle açılır; araçta denenmedi.
 */
object Restart {
    private const val TAG = "Updater"
    private const val KEY_FROM = "reopen_from"
    private const val KEY_AT = "reopen_at"
    /** Onay ekranında bekleyen eski bir kurulum, çok sonra ekranı kapmasın. */
    internal const val WINDOW_MS = 10 * 60_000L

    /** Kurulumdan hemen önce; süreç kurulumda öldüğü için diske hemen yazılır. */
    fun expect(context: Context) {
        prefs(context).edit().putInt(KEY_FROM, BuildConfig.VERSION_CODE).putLong(KEY_AT, System.currentTimeMillis()).commit()
    }

    internal fun shouldReopen(from: Int, at: Long, current: Int, now: Long): Boolean =
        from in 1 until current && now - at in 0..WINDOW_MS

    /** Pano'yu kapatıp baştan açar (Ayarlar › Güncelleme). */
    fun now(context: Context) {
        Log.i(TAG, "Pano yeniden başlatılıyor")
        context.startActivity(intent(context))
        Runtime.getRuntime().exit(0)
    }

    private fun intent(context: Context) =
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("pano_update", Context.MODE_PRIVATE)

    class Replaced : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
            val p = prefs(context)
            val open = shouldReopen(p.getInt(KEY_FROM, 0), p.getLong(KEY_AT, 0), BuildConfig.VERSION_CODE, System.currentTimeMillis())
            p.edit().remove(KEY_FROM).remove(KEY_AT).apply()
            Log.i(TAG, "yeni sürüm kuruldu (${BuildConfig.VERSION_CODE}), Pano açılacak=$open")
            if (open) runCatching { context.startActivity(intent(context)) }.onFailure { Log.w(TAG, "Pano açılamadı: $it") }
        }
    }
}
