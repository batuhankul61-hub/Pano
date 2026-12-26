package app.pano.launcher.assistant

import java.text.Normalizer
import java.util.Locale

/**
 * Söylenen adı rehberdeki adlarla eşler. Ses tanıma adı bölebiliyor ("Efe kan"), ek bırakabiliyor
 * ("Doğaç'ı") ya da benzer sesle yazabiliyor ("Doğaş"); kayıtta da adın yanında iş yeri, unvan
 * olabiliyor. Bu yüzden kademe kademe gevşeyen bir arama yapılır ve yalnızca en iyi kademe döner.
 */
object ContactMatcher {
    /** [approximate]: ad birebir değil, sesçe ya da yazımca yakın; aramadan önce mutlaka sorulmalı. */
    data class Result<T>(val items: List<T>, val approximate: Boolean)

    private const val APPROXIMATE_BELOW = 70
    private val turkish = Locale.forLanguageTag("tr-TR")
    private val marks = Regex("\\p{M}+")
    private val apostropheSuffix = Regex("['’‘`´]\\p{L}{1,5}(?=\\s|$)")
    private val separators = Regex("[^\\p{L}\\p{Nd}]+")

    /** Kesme işareti olmadan yazılmış ad ekleri ("Efekanı", "Ayşeyi", "Ahmetin"). */
    private val suffixes = setOf("i", "u", "a", "e", "yi", "yu", "ya", "ye", "in", "un", "nin", "nun")

    fun <T> find(query: String, items: List<T>, name: (T) -> String?): Result<T> {
        val q = words(query.replace(apostropheSuffix, ""))
        if (q.isEmpty()) return Result(emptyList(), false)
        val scored = items.mapNotNull { item ->
            val s = name(item)?.let { score(q, words(it)) } ?: 0
            if (s > 0) item to s else null
        }
        val best = scored.maxOfOrNull { it.second } ?: return Result(emptyList(), false)
        return Result(scored.filter { it.second == best }.map { it.first }, best < APPROXIMATE_BELOW)
    }

    /** Küçük harf, Türkçe işaretleri atılmış kelimeler. */
    private fun words(s: String): List<String> =
        Normalizer.normalize(s.lowercase(turkish), Normalizer.Form.NFD).replace(marks, "").replace('ı', 'i')
            .split(separators).filter { it.isNotEmpty() }

    private fun score(q: List<String>, n: List<String>): Int {
        if (n.isEmpty()) return 0
        val joined = q.joinToString("")
        val full = n.joinToString("")
        if (joined == full) return 100
        if (q.all { w -> n.any { sameWord(w, it) } }) return 90
        if (startsAtWord(joined, n)) return 80
        if (joined.length >= 3 && full.contains(joined)) return 70
        val sound = sound(joined)
        if (joined.length >= 4 && sound.length >= 3 && startsAtWord(sound, n.map(::sound))) return 60
        val distance = nearest(joined, n)
        if (distance != null) return 50 - distance
        // Söylenenlerden biri tutuyor, öteki yanlış duyulmuş ("Doğaç Damla").
        if (q.size > 1 && q.any { w -> w.length >= 4 && n.any { sameWord(w, it) } }) return 30
        return 0
    }

    private fun sameWord(said: String, saved: String): Boolean =
        said == saved || (saved.length >= 3 && said.startsWith(saved) && said.substring(saved.length) in suffixes)

    /** Kayıttaki bir kelimenin başından itibaren, boşluklar yok sayılarak [q] ile başlıyor mu. */
    private fun startsAtWord(q: String, n: List<String>): Boolean =
        n.indices.any { i -> n.drop(i).joinToString("").startsWith(q) }

    /** Yan yana kelimelerin birleşimine en küçük yazım farkı; izin verilenden büyükse null. */
    private fun nearest(q: String, n: List<String>): Int? {
        val allowed = when { q.length < 4 -> return null; q.length < 7 -> 1; else -> 2 }
        return n.indices.flatMap { i -> (i + 1..n.size).map { n.subList(i, it).joinToString("") } }
            .filter { it.length >= 4 && kotlin.math.abs(it.length - q.length) <= allowed }
            .minOfOrNull { editDistance(q, it) }?.takeIf { it <= allowed }
    }

    /** Kulağa yakın harfleri tek harfe indirir, yinelenen harfi teke düşürür. */
    private fun sound(s: String): String {
        val out = StringBuilder()
        for (ch in s) {
            val k = when (ch) {
                'j', 's', 'z', 'c' -> 's' // ş, ç işaretleri [words] içinde atıldı
                'g', 'q' -> 'k'
                'd' -> 't'
                'b' -> 'p'
                'v', 'w' -> 'f'
                'y' -> 'i'
                'e' -> 'a'
                'h' -> continue
                else -> ch
            }
            if (out.isEmpty() || out.last() != k) out.append(k)
        }
        return out.toString()
    }

    private fun editDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
