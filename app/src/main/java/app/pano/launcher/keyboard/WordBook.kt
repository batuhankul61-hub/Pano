package app.pano.launcher.keyboard

import java.io.BufferedReader
import java.util.Locale

private val Turkish = Locale("tr", "TR")

/** Türkçe harfleri sadeleştirir (ş → s, ı → i): "sarki" yazan da "şarkı"yı bulsun. */
internal fun fold(c: Char): Char = when (c) {
    'ç' -> 'c'; 'ğ' -> 'g'; 'ı', 'î' -> 'i'; 'ö' -> 'o'; 'ş' -> 's'; 'ü', 'û' -> 'u'; 'â' -> 'a'
    else -> c
}

/** Harfin klavyedeki tuşu; şapkalı harflerin kendi tuşu yok. */
internal fun keyOf(c: Char): Char = when (c) { 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; else -> c }

/**
 * Sık kullanılan Türkçe kelimeler (`assets/klavye/kelimeler.txt`, üreten: `scripts/klavye-kelimeleri.py`).
 * Satırlar sadeleştirilmiş yazıma göre sıralıdır; arama bu sıraya dayanır. Kullanıcının yazdıkları eklenmez.
 */
internal class WordBook(reader: BufferedReader) {
    /** Yazılacak biçim: özel adlar büyük harfle başlar. */
    val words: Array<String>
    /** Küçük harfli biçim; eşleştirme bununla yapılır. */
    val plain: Array<String>
    /** 10 × ln(sıklık). */
    val scores: IntArray

    init {
        val w = ArrayList<String>(90_000)
        val s = ArrayList<Int>(90_000)
        reader.forEachLine { line ->
            val cut = line.lastIndexOf(' ')
            if (cut > 0) { w += line.substring(0, cut); s += line.substring(cut + 1).toInt() }
        }
        words = w.toTypedArray()
        plain = Array(words.size) { i -> words[i].let { if (it.any(Char::isUpperCase)) it.lowercase(Turkish) else it } }
        scores = s.toIntArray()
    }

    /** Kelimenin sadeleştirilmiş hâlini [prefix] ile karşılaştırır; önek uyuyorsa 0. */
    private fun compare(word: String, prefix: CharSequence): Int {
        for (i in prefix.indices) {
            if (i >= word.length) return -1
            val d = fold(word[i]).compareTo(prefix[i])
            if (d != 0) return d
        }
        return 0
    }

    private fun lowerBound(prefix: CharSequence, after: Boolean): Int {
        var lo = 0
        var hi = plain.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            val d = compare(plain[mid], prefix)
            if (d < 0 || after && d == 0) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /**
     * Yazılmakta olan kelime için öneriler, en olasısı önce. Önce yazılanla başlayanlar; dört öneri çıkmazsa
     * bir harfi komşu tuşa kaymış ya da iki harfi yer değiştirmiş hâlleri.
     */
    fun suggest(typed: String, count: Int = SUGGESTIONS): List<String> {
        val exact = typed.lowercase(Turkish)
        if (exact.isEmpty() || exact.any { !it.isLetter() }) return emptyList()
        val best = Best(count)
        collect(exact, exact, 0, best)
        if (best.size < count && exact.length >= 3) {
            for (i in exact.indices) {
                for (near in KeyLayout.neighbours(exact[i])) {
                    collect(exact.substring(0, i) + near + exact.substring(i + 1), exact, 40, best)
                }
                if (i > 0 && exact[i] != exact[i - 1]) {
                    collect(exact.substring(0, i - 1) + exact[i] + exact[i - 1] + exact.substring(i + 1), exact, 40, best)
                }
            }
        }
        return best.sorted().map { words[it] }
    }

    private fun collect(prefix: String, typed: String, penalty: Int, best: Best) {
        val folded = CharArray(prefix.length) { fold(prefix[it]) }.concatToString()
        for (i in lowerBound(folded, false) until lowerBound(folded, true)) {
            val word = plain[i]
            if (words[i] == typed) continue
            var score = scores[i] - penalty
            // Yazılan Türkçe harfler tutuyorsa ve kelime tamamsa öne geçer.
            for (k in prefix.indices) if (word[k] != prefix[k]) score -= if (prefix[k] == fold(prefix[k])) 6 else 30
            if (word.length == prefix.length) score += 25
            best.add(i, score.toFloat())
        }
    }

    companion object { const val SUGGESTIONS = 4 }
}

/** En yüksek puanlı birkaç kelime; aynı kelime bir kez. */
internal class Best(private val count: Int) {
    private val ids = IntArray(count)
    private val values = FloatArray(count)
    var size = 0
        private set

    val worst: Float get() = if (size < count) Float.NEGATIVE_INFINITY else values[size - 1]

    fun add(id: Int, value: Float) {
        for (i in 0 until size) if (ids[i] == id) {
            if (values[i] >= value) return
            for (k in i until size - 1) { ids[k] = ids[k + 1]; values[k] = values[k + 1] }
            size--
            break
        }
        if (value <= worst) return
        var at = if (size < count) size++ else size - 1
        while (at > 0 && values[at - 1] < value) { ids[at] = ids[at - 1]; values[at] = values[at - 1]; at-- }
        ids[at] = id
        values[at] = value
    }

    fun sorted(): List<Int> = List(size) { ids[it] }
}
