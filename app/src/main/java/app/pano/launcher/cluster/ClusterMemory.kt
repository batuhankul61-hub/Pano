package app.pano.launcher.cluster

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Göstergedeki haritanın kalıcı hafızası: harita, araç kapandığı için mi gitti ve en son neden kapandı.
 *
 * BYD araç kapanırken Pano'yu zorla durduruyor (28.12.2026 ölçümü: uyku isteğinden ~0,7 sn sonra; "ekran kapandı" yayını daha
 * geç geliyor, Pano onu göremiyor). Kayıtlar bu yüzden `commit` ile hemen diske yazılır.
 */
internal class ClusterMemory(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("pano_cluster", Context.MODE_PRIVATE))

    data class Closing(val reason: String, val at: Long) {
        val text: String get() = "Son kapanma ${SimpleDateFormat("dd.MM HH:mm", Locale.ROOT).format(Date(at))} · $reason"
    }

    /** Harita göstergedeydi ve kullanıcı, güvenlik ya da hata kapatmadı. */
    val open: Boolean get() = prefs.getBoolean(OPEN, false)
    /** Harita göstergedeyken aracın kapandığı görüldü. */
    val carOff: Boolean get() = prefs.getBoolean(CAR_OFF, false)
    /** Haritayı kullanıcı değil, başlayan rota açtı ([ClusterRoute]). */
    var forRoute: Boolean
        get() = prefs.getBoolean(FOR_ROUTE, false)
        set(value) { prefs.edit().putBoolean(FOR_ROUTE, value).commit() }
    val lastClosing: Closing?
        get() = prefs.getString(REASON, null)?.let { Closing(it, prefs.getLong(AT, 0L)) }

    fun shown() { prefs.edit().putBoolean(OPEN, true).putBoolean(CAR_OFF, false).commit() }

    fun carTurnedOff(now: Long) {
        prefs.edit().putBoolean(OPEN, true).putBoolean(CAR_OFF, true).putString(REASON, CAR_OFF_REASON).putLong(AT, now).commit()
    }

    /** Harita kapandı ve kendiliğinden açılmayacak. */
    fun closed(reason: String, now: Long) {
        prefs.edit().putBoolean(OPEN, false).putBoolean(CAR_OFF, false).putString(REASON, reason).putLong(AT, now).commit()
    }

    /** Kendiliğinden açılmaktan vazgeçildi; son kapanma nedeni değişmez. */
    fun forget() { prefs.edit().putBoolean(OPEN, false).putBoolean(CAR_OFF, false).commit() }

    enum class Startup { Nothing, Resume, Unexpected }

    companion object {
        const val CAR_OFF_REASON = "Araç kapandı"
        const val UNEXPECTED_REASON = "Pano araç açıkken yeniden başladı"
        private const val OPEN = "open"
        private const val CAR_OFF = "car_off"
        private const val FOR_ROUTE = "for_route"
        private const val REASON = "last_reason"
        private const val AT = "last_at"

        /**
         * Pano'nun süreci yeni başladı. Harita ancak araç kapandığı için gittiyse geri açılır: kapanış görülmüştür ya da
         * süreç ekran uykudayken başlamıştır (BYD Pano'yu durdurup araç uyurken yeniden başlatıyor). Çökme bu sayılmaz.
         */
        fun atStartup(open: Boolean, carOff: Boolean, awake: Boolean): Startup = when {
            !open -> Startup.Nothing
            carOff || !awake -> Startup.Resume
            else -> Startup.Unexpected
        }

        /** Oturum bitti: araç kapandığı için bittiyse harita sonraki açılışta geri gelir; kullanıcı kapattıysa asla. */
        fun returnsAfter(byUser: Boolean, carOff: Boolean): Boolean = carOff && !byUser
    }
}
