package app.pano.launcher.keyboard

import java.io.File
import kotlin.math.hypot
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlideDecoderTest {
    private val book = File("src/main/assets/klavye/kelimeler.txt").bufferedReader().use { WordBook(it) }
    private val decoder = GlideDecoder(book)

    /**
     * Parmağa benzeyen yol: her harf hedefi [miss] kadar şaşar, köşeler yuvarlanır, noktalar titrer.
     * Yatay araç ekranında bir birim yaklaşık 105 px'tir.
     */
    private fun glide(word: String, aspect: Float, miss: Float, random: Random?): Pair<FloatArray, FloatArray> {
        fun noise(size: Float) = if (random == null) 0f else ((random.nextFloat() + random.nextFloat() + random.nextFloat()) - 1.5f) * 2f * size
        val shiftX = noise(miss / 2)
        val shiftY = noise(miss / 2)
        val tx = word.map { KeyLayout.x(it) + shiftX + noise(miss) }
        val ty = word.map { KeyLayout.y(it, aspect) + shiftY + noise(miss * 0.8f) }
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        for (i in 1 until tx.size) {
            val steps = (hypot(tx[i] - tx[i - 1], ty[i] - ty[i - 1]) / 0.2f).toInt().coerceAtLeast(1)
            for (s in 0 until steps) {
                xs += tx[i - 1] + (tx[i] - tx[i - 1]) * s / steps
                ys += ty[i - 1] + (ty[i] - ty[i - 1]) * s / steps
            }
        }
        xs += tx.last(); ys += ty.last()
        if (random == null) return xs.toFloatArray() to ys.toFloatArray()
        fun smooth(v: List<Float>) = FloatArray(v.size) { i ->
            val r = minOf(2, i, v.size - 1 - i)
            var sum = 0f
            for (k in i - r..i + r) sum += v[k]
            sum / (2 * r + 1) + noise(0.02f)
        }
        return smooth(xs) to smooth(ys)
    }

    private fun decode(word: String, aspect: Float, miss: Float = 0f, random: Random? = null): List<String> =
        glide(word, aspect, miss, random).let { (x, y) -> decoder.decode(x, y, aspect) }

    private val everyday = ("merhaba nasılsın bugün hastane eczane otopark şarj istasyonu istanbul ankara izmir trabzon müslüm gürses tarkan " +
        "şarkı akşam sabah geliyorum gidiyorum yoldayım tamam teşekkürler evet hayır nerede restoran market havalimanı kadıköy " +
        "üsküdar güzel arabesk türkü ibrahim tatlıses sezen aksu benzinlik çalışıyor görüşürüz birazdan evde işte ne için değil çok " +
        "anne baba kardeşim arkadaş hazır bekle açık kapalı müzik radyo haber hava durumu yemek kahve").split(" ")

    @Test fun `duzgun kaydirmada kelime listede`() {
        for (aspect in listOf(LANDSCAPE, PORTRAIT)) for (w in everyday) {
            val got = decode(w, aspect).map { it.lowercase(java.util.Locale("tr")) }
            assertTrue("$w → $got", w in got)
        }
    }

    @Test fun `ozel ad buyuk harfle gelir`() = assertEquals("İstanbul", decode("istanbul", LANDSCAPE).first())

    @Test fun `titrek kaydirmada isabet`() {
        for ((name, words) in listOf("günlük" to everyday, "sık 3000" to frequent(3000))) for (miss in listOf(0.2f, 0.3f)) {
            val random = Random(7)
            var first = 0
            var listed = 0
            var total = 0
            val wrong = ArrayList<String>()
            repeat(if (words.size > 1000) 1 else 10) {
                for (w in words) {
                    val got = decode(w, LANDSCAPE, miss, random).map { it.lowercase(java.util.Locale("tr")) }
                    total++
                    if (got.firstOrNull() == w) first++ else wrong += "$w→$got"
                    if (w in got) listed++
                }
            }
            println("$name sapma $miss: ilk ${100 * first / total}%, listede ${100 * listed / total}% ; ${wrong.shuffled(Random(1)).take(14)}")
            // Eşikler bugünkü ölçümün biraz altında: puanlama bozulursa haber versin.
            assertTrue("$name $miss listede", listed * 100 / total >= if (miss < 0.25f) 94 else 86)
            assertTrue("$name $miss ilk", first * 100 / total >= if (miss < 0.25f) 75 else 62)
        }
    }

    @Test fun `hizli`() {
        val random = Random(3)
        val words = frequent(500)
        repeat(3) { words.forEach { decode(it, LANDSCAPE, 0.2f, random) } }
        val began = System.nanoTime()
        words.forEach { decode(it, LANDSCAPE, 0.2f, random) }
        println("kelime başına ${(System.nanoTime() - began) / 1_000 / words.size} µs")
    }

    @Test fun `tek noktadan kelime cikmaz`() {
        assertEquals(emptyList<String>(), decoder.decode(floatArrayOf(3f), floatArrayOf(1f), LANDSCAPE))
        assertEquals(emptyList<String>(), decoder.decode(floatArrayOf(3f, 3.1f), floatArrayOf(1f, 1f), LANDSCAPE))
    }

    private fun frequent(n: Int) = book.plain.indices.sortedByDescending { book.scores[it] }.filter { book.plain[it].length > 2 }.take(n).map { book.plain[it] }

    private companion object {
        const val LANDSCAPE = 68f / (1256f / 12)
        const val PORTRAIT = 88f / (936f / 12)
    }
}
