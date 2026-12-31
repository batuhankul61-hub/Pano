package app.pano.launcher.keyboard

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Harf tuşlarının yeri; birim bir tuş genişliğidir. Tuş ağırlıkları [KeyboardView] ile aynıdır:
 * ikinci satır yarım, üçüncü satır (Büyük harf tuşu) bir buçuk tuş içeriden başlar.
 */
internal object KeyLayout {
    const val COLUMNS = 12f
    const val ROWS = 3
    private val offsets = floatArrayOf(0f, 0.5f, 1.5f)
    private val columns = HashMap<Char, Float>()
    private val rows = HashMap<Char, Int>()

    init {
        KeyboardModel.rows(KeyPage.Letters).forEachIndexed { r, line ->
            line.forEachIndexed { i, c -> columns[c] = offsets[r] + i + 0.5f; rows[c] = r }
        }
    }

    val letters: Set<Char> get() = columns.keys
    fun x(c: Char): Float = columns.getValue(keyOf(c))
    /** [aspect]: tuş boyu / tuş eni. */
    fun y(c: Char, aspect: Float): Float = (rows.getValue(keyOf(c)) + 0.5f) * aspect

    /** Verilen noktadaki harf tuşu; Büyük harf, Sil ve satır boşlukları null. */
    fun at(x: Float, y: Float, aspect: Float): Char? {
        val r = (y / aspect).toInt()
        if (y < 0 || x < 0 || r !in 0 until ROWS) return null
        val i = x - offsets[r]
        return if (i < 0) null else KeyboardModel.rows(KeyPage.Letters)[r].getOrNull(i.toInt())
    }

    private val near: Map<Char, List<Char>> = columns.keys.associateWith { c ->
        columns.keys.filter { it != c && abs(rows.getValue(it) - rows.getValue(c)) <= 1 && abs(columns.getValue(it) - columns.getValue(c)) <= 1.01f }
    }

    fun neighbours(c: Char): List<Char> = near[c].orEmpty()
}

/**
 * Kaydırılan yolu kelimeye çevirir. Her adayın harflerinden geçen ideal yol çıkarılır; parmağın yoluna
 * yakınlığı ile kelimenin sıklığı birlikte puanlanır. Android'e dokunmaz, birim testlidir.
 */
internal class GlideDecoder(private val book: WordBook) {
    private val keys = KeyLayout.letters.toList()
    private val index = IntArray(0x200) { -1 }.also { a -> keys.forEachIndexed { i, c -> a[c.code] = i } }
    /** İlk ve son harfe göre kovalar: kova başı [starts], kelimeler [order]. */
    private val starts = IntArray(keys.size * keys.size + 1)
    private val order: IntArray

    init {
        val bucket = IntArray(book.plain.size) { i ->
            val w = book.plain[i]
            if (w.length < 2) -1 else index[keyOf(w.first()).code] * keys.size + index[keyOf(w.last()).code]
        }
        for (b in bucket) if (b >= 0) starts[b + 1]++
        for (i in 1 until starts.size) starts[i] += starts[i - 1]
        order = IntArray(starts.last())
        val next = starts.copyOf()
        bucket.forEachIndexed { i, b -> if (b >= 0) order[next[b]++] = i }
    }

    private val px = FloatArray(POINTS)
    private val py = FloatArray(POINTS)
    private val wx = FloatArray(POINTS)
    private val wy = FloatArray(POINTS)

    /** [xs], [ys]: parmağın yolu, tuş genişliği biriminde ([KeyLayout]). En olası kelimeler, sırayla. */
    fun decode(xs: FloatArray, ys: FloatArray, aspect: Float, count: Int = WordBook.SUGGESTIONS): List<String> {
        if (xs.size < 2) return emptyList()
        val length = resample(xs, ys, xs.size, px, py)
        if (length < 0.4f) return emptyList()
        val kx = FloatArray(keys.size) { KeyLayout.x(keys[it]) }
        val ky = FloatArray(keys.size) { KeyLayout.y(keys[it], aspect) }
        val from = near(kx, ky, px[0], py[0])
        val to = near(kx, ky, px[POINTS - 1], py[POINTS - 1])
        val best = Best(count)
        val cx = FloatArray(MAX_LETTERS)
        val cy = FloatArray(MAX_LETTERS)
        for (a in from) for (b in to) {
            val bucket = a * keys.size + b
            for (o in starts[bucket] until starts[bucket + 1]) {
                val id = order[o]
                val word = book.plain[id]
                var n = 0
                for (c in word) {
                    val k = index[keyOf(c).code]
                    if (n > 0 && cx[n - 1] == kx[k] && cy[n - 1] == ky[k]) continue
                    if (n == MAX_LETTERS) break
                    cx[n] = kx[k]; cy[n] = ky[k]; n++
                }
                if (n < 2) continue
                var ideal = 0f
                for (i in 1 until n) ideal += hypot(cx[i] - cx[i - 1], cy[i] - cy[i - 1])
                if (abs(ideal - length) > 1.5f + 0.35f * max(ideal, length)) continue
                val prior = book.scores[id] / 10f * FREQUENCY
                if (prior <= best.worst) continue
                val cost = visits(cx, cy, n) * VISITS
                if (prior - cost <= best.worst) continue
                resample(cx, cy, n, wx, wy)
                best.add(id, prior - cost - path() * PATH * (1f + length * PER_LENGTH))
            }
        }
        return best.sorted().map { book.words[it] }
    }

    private fun near(kx: FloatArray, ky: FloatArray, x: Float, y: Float): List<Int> =
        kx.indices.sortedBy { hypot(kx[it] - x, ky[it] - y) }.filterIndexed { i, k -> i == 0 || hypot(kx[k] - x, ky[k] - y) < REACH }

    /** İki yolun karşılıklı noktalarının uzaklığı (kare ortalaması); küçük kaymalara izin verir. */
    private fun path(): Float {
        var sum = 0f
        for (i in 0 until POINTS) {
            var d = Float.MAX_VALUE
            for (k in max(0, i - SLACK)..min(POINTS - 1, i + SLACK)) d = min(d, square(px[i] - wx[k], py[i] - wy[k]))
            var e = Float.MAX_VALUE
            for (k in max(0, i - SLACK)..min(POINTS - 1, i + SLACK)) e = min(e, square(px[k] - wx[i], py[k] - wy[i]))
            sum += d + e
        }
        return sum / (2 * POINTS)
    }

    /** Kelimenin her harfine sırayla ne kadar yaklaşıldığı (kare toplamı): uğranmayan harf pahalıdır. */
    private fun visits(cx: FloatArray, cy: FloatArray, n: Int): Float {
        // cost[j]: ilk i harf, sonuncusu j. noktaya ya da öncesine eşlenmiş en ucuz toplam.
        val cost = row
        java.util.Arrays.fill(cost, 0f)
        for (i in 0 until n) {
            var best = Float.MAX_VALUE
            for (j in 0 until POINTS) {
                best = min(best, cost[j] + square(px[j] - cx[i], py[j] - cy[i]))
                cost[j] = best
            }
        }
        return cost[POINTS - 1]
    }

    private val row = FloatArray(POINTS)

    private fun square(dx: Float, dy: Float) = dx * dx + dy * dy

    /** Yolu eşit aralıklı [POINTS] noktaya böler; boyunu döndürür. */
    private fun resample(xs: FloatArray, ys: FloatArray, n: Int, ox: FloatArray, oy: FloatArray): Float {
        var total = 0f
        for (i in 1 until n) total += hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        val step = total / (POINTS - 1)
        var seg = 1
        var before = 0f
        var len = if (n > 1) hypot(xs[1] - xs[0], ys[1] - ys[0]) else 0f
        for (p in 0 until POINTS) {
            val at = p * step
            while (seg < n - 1 && before + len < at) {
                before += len
                seg++
                len = hypot(xs[seg] - xs[seg - 1], ys[seg] - ys[seg - 1])
            }
            val t = if (len == 0f) 0f else ((at - before) / len).coerceIn(0f, 1f)
            ox[p] = xs[seg - 1] + (xs[seg] - xs[seg - 1]) * t
            oy[p] = ys[seg - 1] + (ys[seg] - ys[seg - 1]) * t
        }
        return total
    }

    private companion object {
        const val POINTS = 48
        const val SLACK = 3
        const val MAX_LETTERS = 24
        /** Başlangıç ve bitişte bu uzaklıktaki tuşlar da aday (tuş genişliği). */
        const val REACH = 1.25f
        // Ağırlıklar benzetilmiş titrek kaydırmalarla ayarlandı (GlideDecoderTest); gerçek parmakla ölçülmedi.
        const val FREQUENCY = 1.1f
        const val VISITS = 1f
        const val PATH = 16f
        /** Uzun yolda sapma daha güçlü kanıttır; yoksa kısa kelimeler uzunları yener. */
        const val PER_LENGTH = 0.15f
    }
}
