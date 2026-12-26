package app.pano.launcher.vehicle

import android.util.Log

/**
 * Aracın gösterge ikaz ışıkları (yalnızca okuma). `cluster/ClusterMap.kt` uyarı gelince göstergeyi araca geri verir.
 *
 * İki sinyal ailesi, ikisi de Instrument (1007) grubunda:
 *  - `INSTRUMENT_2IN1_FAULT_*`: göstergedeki ışıklar. En düşük iki bit 1 = yanık, 2 = sönük; bu ölçek araçta yalnızca
 *    ECO ışığında doğrulandı ([BydDrive.mode]), ikaz ışıklarında HENÜZ GÖRÜLMEDİ.
 *  - `getMalfunctionInfo` / `getMalfunctionInfo2`'nin okuduğu arıza sinyalleri: 1 = arıza var, 0 = yok
 *    (BYDAutoInstrumentDevice; araçta doğrulanmadı).
 * Başka her değer "bilinmiyor" sayılır; uyarı uydurulmaz. Sesli uyarı (`INSTRUMENT_ALARM_BUZZLE_STATE`) bilerek yok:
 * geri vites / park sensörü sesinde de açılıyor olabilir.
 */
internal object BydWarnings {
    private const val TAG = "BydWarnings"

    /** `INSTRUMENT_2IN1_FAULT_` sonrası → ad. */
    internal val LAMPS = linkedMapOf(
        "MAIN_ALARM_INDICATOR" to "Ana uyarı ışığı",
        "BRAKE_SYS_FAILURE_WARN_LIGHT" to "Fren sistemi",
        "ABS_FAILURE_WARN_LIGHT" to "ABS",
        "ESP_FAILURE_WARN_LIGHT" to "ESP",
        "STEERING_SYS_FAILURE_WARN_LIGHT" to "Direksiyon sistemi",
        "SRS_FAILURE_WARN_LIGHT" to "Hava yastığı",
        "POWER_SYS_FAILURE_WARN_LIGHT" to "Güç sistemi",
        "POWER_BAT_FAILURE_WARN_LIGHT" to "Batarya arızası",
        "POWER_BATTERY_HEAT_WARN_LIGHT" to "Batarya sıcaklığı",
        "LOW_POWER_BATTERY_WARN_LIGHT" to "Batarya düşük",
        "PRESSURE_SUPPLY_SYS_FAILURE_WARN_LIGHT" to "Alçak gerilim beslemesi",
        "COOLANT_TEMP_HIGH_WARN_LIGHT" to "Soğutma suyu sıcaklığı",
        "TYRE_PRESSURE_SYS_FAILURE_WARN_LIGHT" to "Lastik basıncı",
        "ENGINE_FAILURE_WARN_LIGHT" to "Motor arızası",
        "LOW_OIL_PRESSURE_WARN_LIGHT" to "Yağ basıncı",
        "DRIVE_POWER_LIMIT_INDICATOR" to "Güç sınırlandı",
    )

    /** `INSTRUMENT_` sonrası → ad. */
    internal val FAULTS = linkedMapOf(
        "ABS_SYSTEM_BREAKDOWN" to "ABS",
        "ESC_INDICATOR" to "ESP",
        "EPS_INDICATOR" to "Direksiyon sistemi",
        "SRS_BREAKDOWN" to "Hava yastığı",
        "QUICK_AIR_LEAK" to "Hızlı hava kaçağı",
        "TIRE_PRESSURE_BREAKDOWN" to "Lastik basıncı",
        "DISPLAY_BREAKDOWN" to "Gösterge arızası",
        "CHARGING_SYSTEM_BREAKDOWN" to "Şarj sistemi",
        "ENGINE_BREAKDOWN" to "Motor arızası",
        "MOTOR_TOO_HIGH" to "Motor sıcaklığı",
        "BATTERY_BREAKDOWN" to "Batarya arızası",
        "BATTERY_TOO_HIGH" to "Batarya sıcaklığı",
        "ENERGY_SYSTEM_INDICATOR" to "Güç sistemi",
        "HIGH_WATER_TEMPERATURE" to "Soğutma suyu sıcaklığı",
        "HIGH_VOLTAGE_SYSTEM_LEAKAGE" to "Yüksek gerilim kaçağı",
        "LOW_VOLTAGE_BATTERY_SYSTEM" to "12V akü",
        "NETWORK_SYSTEM" to "Araç ağı",
        "B_M_BRAKE_FLUID_LEVEL_LOW" to "Fren hidroliği düşük",
        "B_M_BRAKE_SYSTEM" to "Fren sistemi",
        "B_M_BRAKE_SYSTEM_1" to "Fren sistemi",
        "B_M_BRAKE_PAD" to "Fren balatası",
        "B_M_STEERING_SYSTEM" to "Direksiyon sistemi",
        "B_M_ELECTRONIC_PARKING_SYSTEM" to "Elektronik park freni",
        "B_M_POWER_SYSTEM" to "Güç sistemi",
        "B_M_GEAR_SYSTEM" to "Vites sistemi",
        "B_M_LOW_VOLTAGE_POWER_SUPPLY_SYSTEM" to "Alçak gerilim beslemesi",
        "B_M_ABS" to "ABS",
        "B_M_ESP" to "ESP",
        "B_M_SRS" to "Hava yastığı",
        "B_M_COOLANT_LEVEL_LOW" to "Soğutma suyu düşük",
    )

    /** [names] yanan uyarılar; [readable] false ise araç hiçbir ikaz sinyalini vermiyor (uyarı yok demek DEĞİL). */
    data class Reading(val names: List<String>, val readable: Boolean)

    internal fun lampOn(raw: Int?): Boolean? = when (raw?.takeIf { it >= 0 }?.and(0x3)) {
        1 -> true
        2 -> false
        else -> null
    }

    internal fun faultOn(raw: Int?): Boolean? = when (raw) {
        1 -> true
        0 -> false
        else -> null
    }

    /** Kapı, bagaj ve kaput yalnızca P dışında uyarıdır (P'de binip inmek göstergeyi kapatmasın). */
    internal fun openWarnings(openings: Openings?, gear: Gear?): List<String> =
        if (gear == null || gear == Gear.P) emptyList()
        else openings?.open.orEmpty().filter { it.isMajor }.map { "${it.label} açık" }

    @Volatile private var lastLog: String? = null

    /** Engelleyici; ana iş parçacığında çağırma. */
    fun read(): Reading {
        val raw = StringBuilder()
        var readable = false
        val names = LinkedHashSet<String>()
        fun scan(prefix: String, signals: Map<String, String>, decode: (Int?) -> Boolean?) {
            for ((field, label) in signals) {
                val value = BydBus.readInt("Instrument", prefix + field)
                val on = decode(value) ?: continue
                readable = true
                if (on) { names += label; raw.append(prefix).append(field).append('=').append(value).append(' ') }
            }
        }
        scan("INSTRUMENT_2IN1_FAULT_", LAMPS, ::lampOn)
        scan("INSTRUMENT_", FAULTS, ::faultOn)
        runCatching { BydSignals.tyreAlerts() }.getOrNull()?.let { t ->
            t.all.forEach { names += it.label }
            if (t.systemFault) names += "Lastik basıncı sistemi"
        }
        names += openWarnings(runCatching { BydSignals.openings() }.getOrNull(), runCatching { BydSignals.gear() }.getOrNull())
        // Yanan sinyalin adı araçta teşhis için; yalnızca değişince yazılır.
        val line = "okunuyor=$readable uyarı=$names $raw"
        if (line != lastLog) { lastLog = line; Log.i(TAG, line) }
        return Reading(names.toList(), readable)
    }
}
