package app.pano.launcher.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import app.pano.launcher.BuildConfig
import app.pano.launcher.Launch

/**
 * BYD araçta Pano varsayılan ana ekranken güncelleme kurulmuyor; aracın kendi ana ekranı seçilince kuruluyor
 * (kullanıcı araçta 28.12.2026'da buldu; aynı akış standart Android 10'da sorunsuz, asıl engelin yeri bulunamadı).
 * Uygulamalar varsayılan ana ekranı kendileri değiştiremez: Android'in seçim ekranı açılır, gerisini [Updater] sürdürür.
 * Güncelleme bitince Pano'yu yeniden seçmek için [askReturn] açılır.
 */
object HomeSwitch {
    private const val TAG = "Updater"
    private const val PREFS = "pano_update"
    private const val KEY = "home_before_update"

    private val _askReturn = mutableStateOf(false)
    /** Güncelleme bitti, Pano önceden ana ekrandı ve şimdi değil: yeniden seçmesi önerilir. */
    val askReturn: State<Boolean> = _askReturn

    private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    private fun settingsIntent() = Intent(Settings.ACTION_HOME_SETTINGS)

    fun isPanoHome(context: Context): Boolean =
        context.packageManager.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == context.packageName

    /** Güncellemeden önce ana ekranın araca verilmesi gerekiyor mu. Seçim ekranı yoksa kullanıcı takılmasın diye false. */
    fun needed(context: Context): Boolean {
        val byd = Launch.hasCarSettings(context) || (BuildConfig.DEBUG &&
            context.getSharedPreferences("pano_debug", Context.MODE_PRIVATE).getBoolean("byd_home_switch", false))
        return byd && isPanoHome(context) && settingsIntent().resolveActivity(context.packageManager) != null
    }

    fun openSettings(context: Context) = Launch.intent(context, settingsIntent())

    /** Pano'nun güncellemeden önce ana ekran olduğunu kaydeder; süreç kurulumda öldüğü için diske hemen yazılır. */
    fun remember(context: Context) {
        prefs(context).edit().putInt(KEY, BuildConfig.VERSION_CODE).commit()
    }

    /** Pano öne gelince: güncelleme kurulduysa ve ana ekran hâlâ araçtaysa öneriyi açar; Pano ana ekransa kaydı siler. */
    fun refresh(context: Context) {
        val before = prefs(context).getInt(KEY, 0)
        if (before == 0) return
        val home = isPanoHome(context)
        val action = returnAction(before, BuildConfig.VERSION_CODE, home)
        Log.i(TAG, "ana ekran: önceki sürüm $before, Pano ana ekran=$home → $action")
        if (action == Return.Done) prefs(context).edit().remove(KEY).apply()
        _askReturn.value = action == Return.Ask
    }

    fun dismiss(context: Context) {
        prefs(context).edit().remove(KEY).apply()
        _askReturn.value = false
    }

    internal enum class Return { Wait, Ask, Done }

    /** [before] sürümünde kaydedildi. Sürüm değişmediyse güncelleme sürüyordur (ya da kurulmamıştır): beklenir. */
    internal fun returnAction(before: Int, current: Int, panoHome: Boolean): Return = when {
        current <= before -> Return.Wait
        panoHome -> Return.Done
        else -> Return.Ask
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
