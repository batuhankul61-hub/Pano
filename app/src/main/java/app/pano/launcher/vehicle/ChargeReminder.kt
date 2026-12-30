package app.pano.launcher.vehicle

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import app.pano.launcher.BuildConfig
import app.pano.launcher.MainActivity
import app.pano.launcher.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Akşam şarj uyarısı: araç P'de, şarj olmuyor ve batarya ayardaki yüzdenin altındaysa akşamda bir kez hatırlatır.
 * Pano öndeyken ekranda kart (`ui/ChargeReminderCard.kt`), başka uygulama öndeyken bildirim çıkar.
 * Sınır: araç uyuyunca Pano kapanır; uyarı yalnızca araç açıkken ve Pano çalışırken gelir.
 */
object ChargeReminder {
    private const val TAG = "ChargeReminder"
    private const val PREFS = "pano_charge_reminder"
    private const val LAST = "lastEvening"
    private const val CHANNEL = "pano_charge"
    private const val NOTIFICATION_ID = 42
    private const val CHECK_MS = 5_000L
    private const val FROM_HOUR = 19
    private const val TO_HOUR = 4
    /** Ayarlarda seçilebilen eşikler (%). */
    val LIMITS = listOf(20, 30, 40, 50)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private val _percent = MutableStateFlow<Int?>(null)
    /** Kart görünürken batarya yüzdesi; kart yoksa null. */
    val percent: StateFlow<Int?> = _percent.asStateFlow()

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        Settings.load(app)
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Yalnızca debug: emülatörde kartı örnek veriyle görmek için.
        val sample = BuildConfig.DEBUG && app.getSharedPreferences("pano_debug", Context.MODE_PRIVATE).getBoolean("preview_charge_reminder", false)
        if (sample) _percent.value = VehicleHub.state.value.batteryPercent ?: LIMITS.first()
        scope.launch {
            while (true) {
                delay(CHECK_MS)
                val s = Settings.state.value
                val v = VehicleHub.state.value
                if (_percent.value != null && !sample && (VehicleHub.isDriving.value || v.charge?.isActive == true || !s.chargeReminder)) dismiss(app)
                val now = LocalDateTime.now()
                if (!s.chargeReminder || !due(v, s.chargeReminderPercent, now, prefs.getString(LAST, null))) continue
                prefs.edit().putString(LAST, evening(now).toString()).apply()
                Log.i(TAG, "uyarı: %${v.batteryPercent}")
                _percent.value = v.batteryPercent
                if (!MainActivity.isStarted) runCatching { notify(app, v.batteryPercent!!) }.onFailure { Log.w(TAG, "bildirim: $it") }
            }
        }
    }

    fun dismiss(context: Context) {
        _percent.value = null
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    /** Gece yarısından sonrası önceki akşama aittir. */
    internal fun evening(now: LocalDateTime): LocalDate = if (now.hour < TO_HOUR) now.toLocalDate().minusDays(1) else now.toLocalDate()

    internal fun due(v: VehicleState, limit: Int, now: LocalDateTime, last: String?): Boolean {
        val battery = v.batteryPercent ?: return false
        return !v.isPreview && v.gear == Gear.P && battery <= limit && v.charge?.isActive != true &&
            (now.hour >= FROM_HOUR || now.hour < TO_HOUR) && last != evening(now).toString()
    }

    private fun notify(context: Context, percent: Int) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Şarj uyarısı", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle("Batarya %$percent")
                .setContentText("Aracı şarja takmayı unutma.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
