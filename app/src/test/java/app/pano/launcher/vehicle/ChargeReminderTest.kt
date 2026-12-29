package app.pano.launcher.vehicle

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ChargeReminderTest {
    private val aksam = LocalDateTime.of(2026, 12, 30, 20, 0)
    private val arac = VehicleState(isPreview = false, gear = Gear.P, batteryPercent = 25)
    private fun due(v: VehicleState = arac, now: LocalDateTime = aksam, last: String? = null) = ChargeReminder.due(v, 30, now, last)

    @Test fun `akşam park hâlinde düşük bataryada uyarır`() {
        assertTrue(due())
        assertTrue(due(arac.copy(batteryPercent = 30)))
        assertTrue(due(now = aksam.withHour(19)))
    }

    @Test fun `gündüz, sürüşte, şarjda, yeterli bataryada ve bilinmeyen veride uyarmaz`() {
        assertFalse(due(now = aksam.withHour(18)))
        assertFalse(due(now = aksam.withHour(4)))
        assertFalse(due(arac.copy(gear = Gear.D)))
        assertFalse(due(arac.copy(gear = null)))
        assertFalse(due(arac.copy(batteryPercent = 31)))
        assertFalse(due(arac.copy(batteryPercent = null)))
        assertFalse(due(arac.copy(charge = ChargeState(plugged = true))))
        assertFalse(due(arac.copy(isPreview = true)))
    }

    @Test fun `akşamda bir kez, gece yarısı yeni akşam sayılmaz`() {
        assertFalse(due(last = "2026-12-30"))
        assertFalse(due(now = LocalDateTime.of(2026, 12, 31, 1, 0), last = "2026-12-30"))
        assertTrue(due(now = LocalDateTime.of(2026, 12, 31, 20, 0), last = "2026-12-30"))
    }
}
