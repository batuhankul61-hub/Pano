package app.pano.launcher.cluster

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Göstergede hangi tasarım paketinin seçili olduğunu okuyan ve Pano paketini seçen ileti akışı. Android'e bağlı değil
 * (birim testli). Yalnızca üç ileti üretebilir: "hangisi seçili" (1/4), "bunu seç" (5, 0) ve "varsayılana dön" (5, 1).
 * 30.12.2026'da araçta çalışan elle yükleme aracının aynısı; farkı, paketin adını ve özetini dışarıdan alması.
 */
internal class PackageProtocol(private val channel: Channel, private val target: String, private val sha: String) {
    interface Channel {
        fun send(message: ByteArray)
        /** Süre dolunca null. */
        fun await(ms: Long): ByteArray?
        fun clear()
        fun sleep(ms: Long)
        /** Araçtaki [target] dosyasının özeti; yoksa null. */
        fun fileSha(): String?
        fun log(text: String)
    }

    class Reply(val numbers: IntArray, val texts: Array<String>)

    init { require(isOurs(target)) { "Pano paketi adı değil: $target" } }

    private fun isTarget(path: String) = path.substringAfterLast('/') == target

    /** Seçili paketin yolu; anlaşılır yanıt yoksa null (asla "varsayılan" sayılmaz). */
    private fun read(): String? {
        channel.clear()
        channel.send(ask())
        repeat(20) {
            val r = decode(channel.await(6_000) ?: return null)
            if (r != null && r.numbers[0] == 1001 && r.numbers[1] == 4) {
                return r.texts[2].takeIf { r.texts[0] == FAMILY && it.isNotEmpty() }
            }
        }
        return null
    }

    private fun deliver(message: ByteArray) {
        channel.clear()
        channel.send(message)
        repeat(20) {
            val v = channel.await(4_000) ?: return channel.log("onay yanıtı gelmedi (yeniden okunacak)")
            val r = decode(v)
            if (r != null && r.numbers[0] == 1005) return channel.log("gösterge: durum=${r.numbers[2]} kod=${r.numbers[4]}")
        }
    }

    private fun watch(times: Int, expected: (String) -> Boolean): String? {
        var p: String? = null
        repeat(times) { i ->
            channel.sleep(if (i == 0) 2_000 else 5_000)
            p = read()
            channel.log("okunan: $p")
            if (p?.let(expected) == true) return p
        }
        return p
    }

    fun status(): Int {
        val p = read()
        channel.log("seçili paket: ${p ?: "YANIT YOK"}")
        return when {
            p == null -> NO_REPLY
            isDefault(p) -> DEFAULT
            isTarget(p) -> TARGET
            isOurs(p.substringAfterLast('/')) -> OTHER_PANO
            else -> FOREIGN
        }
    }

    /** Seçer ve geri okur. [DEFAULT] (0) = seçildi. */
    fun select(): Int {
        val before = status()
        if (before == TARGET) return OK
        if (before != DEFAULT && before != OTHER_PANO) return before
        if (channel.fileSha() != sha) { channel.log("Pano paketi yok ya da farklı"); return FILE }
        deliver(choose(target))
        val after = watch(3, ::isTarget)
        if (after != null && isTarget(after)) return OK
        // Eski Pano paketi seçiliyken gösterge "varsayılana dön"ü kabul etmiyor (araçta görüldü): eskisi seçili kalır.
        if (before == OTHER_PANO) return if (after != null && isOurs(after.substringAfterLast('/'))) OTHER_PANO else UNCERTAIN
        channel.log("seçim doğrulanmadı, varsayılana dönülüyor")
        repeat(2) {
            deliver(reset())
            val p = watch(14, ::isDefault)
            if (p != null && isDefault(p)) return REVERTED
        }
        return UNCERTAIN
    }

    companion object {
        const val FAMILY = "Di3F_DynastyOceanTranslate_V0001"
        const val OK = 0
        const val DEFAULT = 0
        const val TARGET = 1
        const val OTHER_PANO = 2
        const val NO_REPLY = 10
        const val FOREIGN = 11
        const val FILE = 12
        const val REVERTED = 13
        const val UNCERTAIN = 14

        private val OURS = Regex("${FAMILY}_Translate_PanoTema_[0-9a-f]{8}\\.rcc")

        fun isOurs(name: String) = OURS.matches(name)
        fun fileName(sha: String) = "${FAMILY}_Translate_PanoTema_${sha.take(8)}.rcc"
        private fun isDefault(p: String) = p == "default" || p.endsWith("/") || p.endsWith("/commonTranslate.rcc")

        fun ask() = encode(1, 4, 0)
        fun choose(name: String) = encode(5, 0, 0, name)
        fun reset() = encode(5, 0, 1, "")

        fun encode(command: Int, sub: Int, value: Int, vararg texts: String): ByteArray {
            val m = Array(5) { (texts.getOrNull(it) ?: "").toByteArray() }
            fun room(b: ByteArray) = (b.size + 8) and 3.inv()
            val b = ByteBuffer.allocate(92 + m.sumOf(::room)).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(0, 36).putShort(4, 30).putShort(6, 56)
            for (i in 0 until 12) b.putShort(8 + 2 * i, (4 + 4 * i).toShort())
            b.putInt(36, 32).putInt(40, command).putInt(44, sub).putInt(48, value)
            var at = 92
            for (i in 0 until 5) {
                val f = 68 + 4 * i
                b.putInt(f, at - f).putInt(at, m[i].size)
                m[i].forEachIndexed { j, x -> b.put(at + 4 + j, x) }
                at += room(m[i])
            }
            return b.array()
        }

        fun decode(v: ByteArray): Reply? = runCatching {
            val b = ByteBuffer.wrap(v).order(ByteOrder.LITTLE_ENDIAN)
            val numbers = IntArray(7)
            val texts = Array(5) { "" }
            val t = b.getInt(0)
            val vt = t - b.getInt(t)
            val n = b.getShort(vt).toInt() and 0xffff
            for (i in 0 until 12) {
                val o = if (4 + 2 * i < n) b.getShort(vt + 4 + 2 * i).toInt() and 0xffff else 0
                if (o == 0) continue
                if (i < 7) numbers[i] = b.getInt(t + o)
                else {
                    val q = t + o
                    val a = q + b.getInt(q)
                    val l = b.getInt(a)
                    require(l >= 0 && a + 4 + l <= v.size)
                    texts[i - 7] = String(v, a + 4, l, Charsets.UTF_8)
                }
            }
            Reply(numbers, texts)
        }.getOrNull()
    }
}
