package app.pano.launcher.keyboard

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.pano.launcher.settings.Settings
import app.pano.launcher.system.BarOverlay
import app.pano.launcher.system.OverlayOwner
import app.pano.launcher.system.SidePanel
import app.pano.launcher.system.SystemBars
import app.pano.launcher.ui.theme.PanoTheme

/**
 * Pano'nun Türkçe klavyesi; bütün uygulamalarda çalışır, görünümü seçili temadan gelir ([KeyboardView]).
 * Yazılanlar hiçbir yere kaydedilmez, loglanmaz ve gönderilmez: yalnızca yazılan alana iletilir.
 */
class PanoKeyboardService : InputMethodService() {
    internal var page by mutableStateOf(KeyPage.Letters)
    internal var shift by mutableStateOf(Shift.Off)
    internal var enter by mutableStateOf(EnterKind.NewLine)
    internal var leftKey by mutableStateOf(',')
    private var barInset by mutableStateOf(0)
    private var barHidden by mutableStateOf(false)
    /** Görünen sistem çubuğunun boyu (px); tuşlar onun üstünde biter. */
    internal val bottomInset get() = if (barHidden) 0 else barInset
    private var shiftAt = 0L
    private val owner = OverlayOwner()

    override fun onCreate() {
        super.onCreate()
        Settings.load(this)
        owner.start()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        BarOverlay.keyboardOpen.value = true
    }

    override fun onWindowHidden() {
        BarOverlay.keyboardOpen.value = false
        super.onWindowHidden()
    }

    override fun onDestroy() {
        BarOverlay.keyboardOpen.value = false
        owner.destroy()
        super.onDestroy()
    }

    // Yatayda Android yazı alanını tam ekran açmasın.
    override fun onEvaluateFullscreenMode() = false

    @Suppress("DEPRECATION")
    override fun onCreateInputView(): View {
        window.window?.decorView?.apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            // Gizli alt çubuğun yeri de klavyenin olsun; BYD'nin klavyesi orayı boş bırakıyor.
            systemUiVisibility = systemUiVisibility or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        return ComposeView(this).apply {
            setOnApplyWindowInsetsListener { _, insets -> barInset = insets.systemWindowInsetBottom; insets }
            setContent { PanoTheme(Settings.state.value) { KeyboardView(this@PanoKeyboardService) } }
        }
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting) page = KeyboardModel.firstPage(info.inputType)
        enter = KeyboardModel.enter(info.imeOptions)
        leftKey = KeyboardModel.leftOfSpace(info.inputType)
        barHidden = isBarHidden(info.packageName)
        // Pencere, gizli çubuğun yerine de uzanabilsin.
        val limits = WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        window.window?.setFlags(if (barHidden) limits else 0, limits)
        shift = Shift.Off
        autoShift()
    }

    /**
     * Android 10, sistem çubuğu gizliyken de klavyeye onun payını bildirir; gizli olup olmadığı buradan anlaşılır.
     * Sağ panelde pencere açıkken Android çubukları zorla gösterir.
     */
    private fun isBarHidden(pkg: String?): Boolean =
        SidePanel.current == null && (SystemBars.hiddenEverywhere(this) || pkg == packageName && Settings.state.value.hideSystemBar)

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        autoShift()
    }

    /** Alan istiyorsa (cümle başı, kişi adı) büyük harfle başlar. */
    private fun autoShift() {
        if (shift == Shift.Lock) return
        val type = currentInputEditorInfo?.inputType ?: 0
        val caps = if (type == 0) 0 else currentInputConnection?.getCursorCapsMode(type) ?: 0
        shift = if (caps != 0) Shift.Once else Shift.Off
    }

    internal fun type(text: String) {
        currentInputConnection?.commitText(text, 1)
        if (shift == Shift.Once) shift = Shift.Off
    }

    internal fun delete() = sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)

    internal fun pressShift() {
        val now = SystemClock.uptimeMillis()
        shift = KeyboardModel.nextShift(shift, now - shiftAt < 400)
        shiftAt = now
    }

    internal fun pressEnter() {
        if (enter == EnterKind.NewLine || !sendDefaultEditorAction(true)) sendKeyChar('\n')
    }

    internal fun close() = requestHideSelf(0)
}
