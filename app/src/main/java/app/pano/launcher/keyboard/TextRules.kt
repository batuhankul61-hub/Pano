package app.pano.launcher.keyboard

import android.text.InputType
import java.util.Locale

/** Öneri ve kaydırmanın yazıya nasıl yerleşeceği; Android'e dokunmaz, birim testlidir. */
internal object TextRules {
    private val Turkish = Locale("tr", "TR")

    /**
     * Kaydırma ve öneri açık mı: parola ve e-posta alanında kapalı. "Öneri istemiyorum" işareti (NO_SUGGESTIONS) sayılmaz:
     * arama kutuları da koyuyor, öneri en çok orada işe yarıyor.
     */
    fun usesWords(inputType: Int): Boolean {
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> false
            else -> true
        }
    }

    /** İmlecin hemen solunda yazılmakta olan kelime; kelimenin ortasında ya da ek/adres parçasında boş. */
    fun currentWord(before: CharSequence, after: CharSequence): String {
        if (after.firstOrNull()?.isLetterOrDigit() == true) return ""
        val word = before.takeLastWhile { it.isLetter() }.toString()
        val prev = before.getOrNull(before.length - word.length - 1)
        return if (prev == null || prev.isWhitespace() || prev in "(\"-“«") word else ""
    }

    /** Kaydırılan kelimeden önce boşluk gerekir mi. */
    fun needsSpace(before: CharSequence): Boolean = before.lastOrNull()?.let { it.isLetterOrDigit() || it in ".,!?;:)%" } == true

    /** İmleç [start]'tan [steps] harf gidince duracağı yer; metnin dışına çıkmaz, emojinin ortasında durmaz. */
    fun cursorTarget(text: CharSequence, start: Int, steps: Int): Int {
        val at = (start + steps).coerceIn(0, text.length)
        val split = at in 1 until text.length && Character.isLowSurrogate(text[at]) && Character.isHighSurrogate(text[at - 1])
        return if (split) at + (if (steps < 0) -1 else 1) else at
    }

    /** Kelimeden sonra gelen noktalama, önerinin eklediği boşluğun yerine geçer. */
    fun hugsWord(text: String): Boolean = text.length == 1 && text[0] in ".,!?;:)"

    fun styled(word: String, shift: Shift): String = when (shift) {
        Shift.Off -> word
        Shift.Once -> word.replaceFirstChar { it.toString().uppercase(Turkish) }
        Shift.Lock -> word.uppercase(Turkish)
    }

    /** Öneri, yazılanın büyük/küçük harfine uyar. */
    fun styledLike(word: String, typed: String): String = styled(
        word,
        when {
            typed.length > 1 && typed.all { it.isUpperCase() } -> Shift.Lock
            typed.firstOrNull()?.isUpperCase() == true -> Shift.Once
            else -> Shift.Off
        },
    )
}
