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
 * Başka dolu değerler tanınmayan koddur: göstergeyi kapatmaz, yalnızca ekrana yazılır ([Reading.notices]).
 *
 * `LOW_POWER_BATTERY_WARN_LIGHT` bilerek [LAMPS] dışında: v155'te araç %100 doluyken "yanık" okunup haritayı kapatıyordu.
 * Batarya düşük uyarısı gerçek şarj yüzdesine ([LOW_SOC]) bağlıdır ve haritayı KAPATMAZ, yalnızca yazılır: düşük şarjla
 * istasyona giderken harita en çok o zaman gerekir (kullanıcı kararı, 30.12.2026).
 * Sesli uyarı (`INSTRUMENT_ALARM_BUZZLE_STATE`) bilerek yok:
 * geri vites / park sensörü sesinde de açılıyor olabilir.
 */
internal object BydWarnings {
    private const val TAG = "BydWarnings"

    /** Şarj yüzdesi bunun altında ya da buna eşitse "Batarya düşük". */
    internal const val LOW_SOC = 10
    internal const val SOC_FIELD = "STATISTIC_SOC_BATTERY_PERCENTAGE"
    internal const val LOW_BATTERY_LAMP = "INSTRUMENT_2IN1_FAULT_LOW_POWER_BATTERY_WARN_LIGHT"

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

    /** Tek ikaz: [label] ekrana, [field] ve [raw] (tetikleyen sinyal ve ham kodu) teşhise. */
    data class Signal(val label: String, val field: String, val raw: Int? = null) {
        /** Ayar satırı ve log için: hangi sinyal, hangi kod. */
        val detail: String get() = if (raw == null) label else "$label [${this.field}=$raw]"
    }

    /**
     * [critical] göstergeyi araca geri verdirir; [notices] yalnızca ekranda yazar (düşük şarj, tanınmayan kod, doğrulanamayan
     * batarya ışığı). [readable] false ise araç hiçbir ikaz sinyalini vermiyor (uyarı yok demek DEĞİL).
     */
    data class Reading(val critical: List<Signal>, val notices: List<Signal>, val readable: Boolean)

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

    /** Anlamı bilinmeyen ama dolu bir kod mu: 0, eksi ve tüm bitleri 1 olan değerler (3, 255…) "veri yok" işaretidir. */
    internal fun unknownCode(raw: Int?): Boolean = raw != null && raw > 0 && (raw and (raw + 1)) != 0

    /** Kapı, bagaj ve kaput yalnızca P dışında uyarıdır (P'de binip inmek göstergeyi kapatmasın). */
    internal fun openWarnings(openings: Openings?, gear: Gear?): List<String> =
        if (gear == null || gear == Gear.P) emptyList()
        else openings?.open.orEmpty().filter { it.isMajor }.map { "${it.label} açık" }

    /** Işık ve arıza sinyallerini ayırır. [soc] gerçek şarj yüzdesi (0 ve null = bilinmiyor), [read] sinyalin ham değeri. */
    internal fun judge(soc: Int?, read: (String) -> Int?): Reading {
        var readable = false
        val critical = ArrayList<Signal>()
        val notices = ArrayList<Signal>()
        fun scan(prefix: String, signals: Map<String, String>, decode: (Int?) -> Boolean?) {
            for ((name, label) in signals) {
                val field = prefix + name
                val raw = read(field)
                val on = decode(raw)
                if (on != null) readable = true
                when {
                    on == true -> critical += Signal(label, field, raw)
                    on == null && unknownCode(raw) -> notices += Signal("Tanınmayan ikaz kodu: $label", field, raw)
                }
            }
        }
        scan("INSTRUMENT_2IN1_FAULT_", LAMPS, ::lampOn)
        scan("INSTRUMENT_", FAULTS, ::faultOn)
        // Batarya düşük kararını yalnızca gerçek yüzde verir; ışık, yüzde okunamıyorsa ekrana yazılır.
        val percent = soc?.takeIf { it in 1..100 }
        if (percent != null) {
            if (percent <= LOW_SOC) notices.add(0, Signal("Batarya düşük", SOC_FIELD, percent))
        } else {
            val raw = read(LOW_BATTERY_LAMP)
            if (lampOn(raw) == true) notices += Signal("Batarya düşük ışığı (yüzde okunamıyor)", LOW_BATTERY_LAMP, raw)
        }
        return Reading(critical, notices, readable)
    }

    /** Art arda iki okumada da bulunan ikazlar: tek seferlik bozuk okuma ya da değişen kod gürültüsü sayılmaz. */
    internal fun confirmed(previous: List<Signal>, current: List<Signal>): List<Signal> {
        val seen = previous.mapTo(HashSet()) { it.field }
        return current.filter { it.field in seen }
    }

    @Volatile private var lastLog: String? = null

    /** Engelleyici; ana iş parçacığında çağırma. */
    fun read(): Reading {
        val soc = runCatching { BydSignals.batteryPercent() }.getOrNull()
        val signals = judge(soc) { BydBus.readInt("Instrument", it) }
        val critical = signals.critical.toMutableList()
        runCatching { BydSignals.tyreAlerts() }.getOrNull()?.let { t ->
            t.all.forEach { critical += Signal(it.label, "TYRE:${it.label}") }
            if (t.systemFault) critical += Signal("Lastik basıncı sistemi", "TYRE_SYSTEM_STATE", 3)
        }
        openWarnings(runCatching { BydSignals.openings() }.getOrNull(), runCatching { BydSignals.gear() }.getOrNull())
            .forEach { critical += Signal(it, "OPEN:$it") }
        // Tetikleyen sinyal ve kod araçta teşhis için; yalnızca değişince yazılır. Batarya ışığı ve 12V akü seviyesi
        // (1 = düşük, 2 = normal) hep yazılır: ışığın gerçek anlamı buradan çıkarılacak.
        val line = "okunuyor=${signals.readable} kapatan=${critical.map { it.detail }} yalnızcaEkran=${signals.notices.map { it.detail }} " +
            "şarj=$soc bataryaIşığı=${BydBus.readInt("Instrument", LOW_BATTERY_LAMP)} " +
            "akü12V=${BydBus.readInt("Bodywork", "BODYWORK_BATTERY_VOLTAGE_LEVEL")}"
        if (line != lastLog) { lastLog = line; Log.i(TAG, line) }
        return Reading(critical, signals.notices, signals.readable)
    }
}
