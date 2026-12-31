package app.pano.launcher.keyboard

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.view.inputmethod.InputMethodManager
import app.pano.launcher.system.SystemBars

/**
 * Pano klavyesini sistemin klavyesi yapar ya da eskisine döner. Güvenli ayar izni varsa
 * (bkz. [SystemBars]) doğrudan yazılır; yoksa Android'in klavye ekranı açılır.
 */
object PanoKeyboard {
    private const val TAG = "PanoKeyboard"
    private const val PREFS = "pano_keyboard"
    private const val WANTED = "wanted"
    private const val PREVIOUS = "previous"

    private fun id(context: Context) = "${context.packageName}/.keyboard.PanoKeyboardService"
    private fun current(context: Context): String? =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isOn(context: Context): Boolean = current(context) == id(context)

    /** Yeni durumu döndürür. */
    fun set(context: Context, on: Boolean): Boolean {
        if (!SystemBars.canApplyGlobal(context)) {
            choose(context)
            return isOn(context)
        }
        if (on) turnOn(context) else turnOff(context)
        return isOn(context)
    }

    /** Araç yeniden başlayınca kendi klavyesine döndüyse Pano açılırken geri alınır. */
    fun restore(context: Context) {
        if (prefs(context).getBoolean(WANTED, false) && !isOn(context) && SystemBars.canApplyGlobal(context)) turnOn(context)
    }

    private fun turnOn(context: Context) = runCatching {
        val cr = context.contentResolver
        val me = id(context)
        val now = current(context)
        prefs(context).edit().putBoolean(WANTED, true).apply { if (!now.isNullOrEmpty() && now != me) putString(PREVIOUS, now) }.apply()
        // Kayıt "kimlik;altTür:kimlik" biçimindedir; diğer klavyelere dokunulmaz.
        val list = Settings.Secure.getString(cr, Settings.Secure.ENABLED_INPUT_METHODS).orEmpty().split(':').filter { it.isNotBlank() }
        if (list.none { it.substringBefore(';') == me }) {
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_INPUT_METHODS, (list + me).joinToString(":"))
        }
        Settings.Secure.putString(cr, Settings.Secure.DEFAULT_INPUT_METHOD, me)
    }.onFailure { Log.w(TAG, "klavye seçilemedi: $it") }

    private fun turnOff(context: Context) = runCatching {
        val p = prefs(context)
        p.edit().putBoolean(WANTED, false).apply()
        val installed = context.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.id }.filter { it != id(context) }
        val back = p.getString(PREVIOUS, null)?.takeIf { it in installed } ?: installed.firstOrNull() ?: return@runCatching
        Settings.Secure.putString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD, back)
    }.onFailure { Log.w(TAG, "eski klavyeye dönülemedi: $it") }

    private fun choose(context: Context) {
        val imm = context.getSystemService(InputMethodManager::class.java)
        if (imm.enabledInputMethodList.any { it.id == id(context) }) imm.showInputMethodPicker()
        else runCatching { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.w(TAG, "klavye ayarları açılamadı: $it") }
    }
}
