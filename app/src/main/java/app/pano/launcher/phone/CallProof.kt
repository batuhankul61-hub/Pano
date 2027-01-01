package app.pano.launcher.phone

/**
 * Pano'nun aramayı BYD'nin penceresine basmadan yönetebildiğinin kanıtı: verilen eylemin ardından aramanın gerçekten
 * değiştiğine bakılır (yöntemin "oldu" demesi yetmez). Zaman dışarıdan verilir.
 */
internal class CallProof {
    enum class Result { Worked, Failed }

    private var asked: CallHub.Action? = null
    private var at = 0L

    /** Eylem Pano'nun kendi yolundan gönderildi. */
    fun ask(action: CallHub.Action, now: Long) { asked = action; at = now }

    /** Aramanın şimdiki hâli ([phase] null = arama yok). Karar yoksa null. */
    fun check(phase: CallPhase?, now: Long): Pair<CallHub.Action, Result>? {
        val a = asked ?: return null
        val gone = phase == null || phase == CallPhase.Ended
        val done = when (a) {
            CallHub.Action.Answer -> phase == CallPhase.Active || phase == CallPhase.Ongoing
            CallHub.Action.Reject, CallHub.Action.HangUp -> gone
            else -> { asked = null; return null }
        }
        // Cevaplanırken arama bittiyse (karşı taraf kapattı) hiçbir şey kanıtlanmaz.
        if (!done && gone) { asked = null; return null }
        if (!done && now - at < WAIT_MS) return null
        asked = null
        return a to if (done && now - at <= WAIT_MS + 500) Result.Worked else Result.Failed
    }

    companion object { const val WAIT_MS = 4_000L }
}
