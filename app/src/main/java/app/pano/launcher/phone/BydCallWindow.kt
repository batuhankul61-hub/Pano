package app.pano.launcher.phone

/**
 * BYD'nin arama pencereleri (`com.byd.bluetoothcall` 1.4.1.5, koddan okundu 30.12.2026). Etkinlik
 * değil, iki "diğer uygulamaların üzerinde" penceresi; görüşme boyunca **biri hep açık**:
 *  - Büyük (`PhoneCallDialog`, 533×452 dp, ortada, arkası karartılmış). `float_screen_create_btn`
 *    onu küçük karta çevirir.
 *  - Küçük (`PhoneCallFloatScreen`, 360×287 dp, sağ üstte). `float_screen_dismiss_btn` adına rağmen
 *    pencereyi gizlemez, **büyük pencereyi açar**: ona asla basılmaz.
 * İkisini de tümden kapatan bir düğme ya da yayın yok; bu yüzden küçük kart Pano'nun kartıyla örtülür.
 */
object BydCallWindow {
    enum class Kind {
        /** BYD'nin bilinen penceresi değil. */
        Other,
        /** Büyük pencere: küçültülecek. */
        Big,
        /** Küçük kart: örtülecek. */
        Small,
        /**
         * Küçük kart ama büyütme düğmesi gizli: BYD bunu geri görüş/çevre kamerası, acil çağrı ve
         * sistem uyarısı ekrandayken yapar (kart o zaman kenara kayar). Pano kartını çeker.
         */
        Reserved,
    }

    const val SHRINK = "float_screen_create_btn"
    private const val ENLARGE = "float_screen_dismiss_btn"

    /** BYD küçük kartının ölçüsü (dp) ve yeri: sağ üst köşe. Henüz görülmediyse kart buna göre açılır. */
    const val SMALL_WIDTH_DP = 360
    const val SMALL_HEIGHT_DP = 287

    fun shortId(viewId: String?): String? = viewId?.substringAfter(":id/")?.lowercase()

    /** @param ids penceredeki **görünen** görünümlerin kimlikleri. */
    fun kind(ids: Collection<String?>): Kind {
        val s = ids.mapNotNull { shortId(it) }.toSet()
        return when {
            SHRINK in s || s.any { it.startsWith("dialog_") } -> Kind.Big
            "float_phone_num" !in s -> Kind.Other
            ENLARGE in s -> Kind.Small
            else -> Kind.Reserved
        }
    }

    private val answer = listOf("float_incoming_accept_btn", "dialog_incoming_accept_btn")
    private val reject = listOf("float_incoming_reject_btn", "dialog_incoming_reject_btn")
    private val hangUp = listOf("float_hangup", "dialog_hangup")
    private val mute = listOf("float_mute_btn", "dialog_mute_text")
    private val transfer = listOf(
        "float_change_device_btn", "dialog_change_device_text", "float_end_local_call_btn", "dialog_end_local_call_btn",
    )

    /** Eylemin BYD penceresindeki düğmesi, tam adıyla ve öncelik sırasıyla. */
    fun buttons(action: CallHub.Action): List<String> = when (action) {
        CallHub.Action.Answer -> answer
        CallHub.Action.Reject -> reject
        CallHub.Action.HangUp -> hangUp
        CallHub.Action.Mute -> mute
        CallHub.Action.Transfer -> transfer
    }

    /** İkinci aramanın ve pencere boyunun düğmeleri: sözcük benzerliğiyle asla seçilmez. */
    fun isUnrelated(viewId: String?): Boolean {
        val id = shortId(viewId) ?: return false
        return listOf("other_call", "local_call", "screen_create", "screen_dismiss").any { it in id }
    }
}
