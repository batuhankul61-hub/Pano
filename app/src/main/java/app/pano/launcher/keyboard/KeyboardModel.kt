package app.pano.launcher.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.util.Locale

internal enum class KeyPage { Letters, Symbols, More }
internal enum class Shift { Off, Once, Lock }
internal enum class EnterKind { Search, Done, Next, NewLine }

/** Klavyenin düzeni ve kuralları; Android'e dokunmaz, birim testlidir. */
internal object KeyboardModel {
    private val Turkish = Locale("tr", "TR")

    /** Türkçe Q düzeni. Üçüncü satırın iki yanına Büyük harf ve Sil gelir. */
    private val letters = listOf("qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç")
    private val symbols = listOf("1234567890-+", "@#₺%&*()/=:", ";!?'\"_~°€")
    private val more = listOf("[]{}<>|\\^`$£", "•·§©®™÷×±≈≠", "«»“”‘’…–¿")

    fun rows(page: KeyPage): List<String> = when (page) {
        KeyPage.Letters -> letters
        KeyPage.Symbols -> symbols
        KeyPage.More -> more
    }

    /** i → İ, ı → I. */
    fun shown(key: Char, shift: Shift): String =
        if (shift == Shift.Off) key.toString() else key.toString().uppercase(Turkish)

    /** Üst satırdaki harflere basılı tutunca gelen rakam. */
    fun digit(page: KeyPage, row: Int, column: Int): Char? =
        if (page == KeyPage.Letters && row == 0 && column < 10) "1234567890"[column] else null

    /** Dokunma: kapalı → tek harf → kapalı; arka arkaya iki dokunma kilitler. */
    fun nextShift(now: Shift, quick: Boolean): Shift = when {
        now == Shift.Off -> Shift.Once
        now == Shift.Once && quick -> Shift.Lock
        else -> Shift.Off
    }

    fun firstPage(inputType: Int): KeyPage = when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> KeyPage.Symbols
        else -> KeyPage.Letters
    }

    /** Boşluğun solundaki tuş: e-postada @, adres çubuğunda /, diğerlerinde virgül. */
    fun leftOfSpace(inputType: Int): Char {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return ','
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> '@'
            InputType.TYPE_TEXT_VARIATION_URI -> '/'
            else -> ','
        }
    }

    fun enter(imeOptions: Int): EnterKind {
        if (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return EnterKind.NewLine
        return when (imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> EnterKind.Search
            EditorInfo.IME_ACTION_NEXT -> EnterKind.Next
            EditorInfo.IME_ACTION_DONE, EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEND, EditorInfo.IME_ACTION_PREVIOUS -> EnterKind.Done
            else -> EnterKind.NewLine
        }
    }
}
