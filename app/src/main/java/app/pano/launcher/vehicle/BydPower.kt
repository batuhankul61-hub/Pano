package app.pano.launcher.vehicle

import android.util.Log

/**
 * Motorun anlık gücü (kW): artı = çekiş, eksi = geri kazanım.
 *
 * Sinyal `BYDAutoFeatureIds$Engine.ENGINE_POWER` (cihaz türü 1012); BYD'nin `getEnginePower` çağrısı da
 * bunu okuyor, sınıfın kendi sınırları -100..300. Ad, birim ve işaret açık kaynak projelerden; **Atto 2'de
 * henüz doğrulanmadı**. Ham değerler logcat `BydPower` etiketinde.
 */
internal object BydPower {
    private const val TAG = "BydPower"
    private const val DEVICE_ENGINE = 1012
    private const val LOG_EVERY_MS = 10_000L

    private val RANGE = -200..400

    /** Bazı araçlarda "değer yok", -1,0 sayısının ham bitleri olarak geliyor. */
    private val NO_VALUE_BITS = (-1f).toRawBits()

    @Volatile private var lastLogAt = 0L

    fun read(): Int? {
        val generic = BydBus.readFor(0, "Engine", "ENGINE_POWER")
        val typed = BydBus.readFor(DEVICE_ENGINE, "Engine", "ENGINE_POWER")
        val dbl = BydBus.idOf("Engine", "ENGINE_POWER")?.let { BydBus.readDoubleId(it, DEVICE_ENGINE) }
        val kw = decode(listOf(generic, typed), dbl)
        val now = System.currentTimeMillis()
        if (now - lastLogAt >= LOG_EVERY_MS) {
            lastLogAt = now
            Log.i(TAG, "güç ham: genel=$generic tür$DEVICE_ENGINE=$typed ondalık=$dbl → ${kw ?: "bilinmiyor"} kW")
        }
        return kw
    }

    /** İlk makul tam sayı, yoksa makul ondalık değer; aralık dışı her şey bilinmiyor sayılır. */
    fun decode(ints: List<Int?>, asDouble: Double?): Int? {
        ints.firstOrNull { it != null && it in RANGE }?.let { return it }
        if (NO_VALUE_BITS in ints) return null
        return asDouble?.takeIf { it >= RANGE.first && it <= RANGE.last }?.let { Math.round(it).toInt() }
    }
}
