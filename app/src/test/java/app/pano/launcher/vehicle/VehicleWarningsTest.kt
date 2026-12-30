package app.pano.launcher.vehicle

import app.pano.launcher.cluster.ClusterData
import app.pano.launcher.ui.driveStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleWarningsTest {
    @Test fun `okunamayan sinyal uyarı üretmez`() {
        assertTrue(vehicleWarnings(null, null).isEmpty())
        assertNull(tyreWarning(TyreAlerts()))
    }

    @Test fun `lastik önce gelir, kapıyı gizlemez`() {
        val list = vehicleWarnings(TyreAlerts(rearLeft = TyreAlert("Hızlı hava kaçağı", severe = true)), Openings(trunk = true))
        assertEquals(listOf(VehicleWarning("Sol arka lastik: hızlı hava kaçağı", true), VehicleWarning("Bagaj açık", true)), list)
    }

    @Test fun `birden çok lastik tek satır, en ağırının renginde`() {
        val low = TyreAlert("Düşük basınç", severe = false)
        assertEquals(VehicleWarning("2 lastikte uyarı", false), tyreWarning(TyreAlerts(frontLeft = low, frontRight = low)))
        assertEquals(VehicleWarning("2 lastikte uyarı", true), tyreWarning(TyreAlerts(frontLeft = low, rearRight = low.copy(severe = true))))
        assertEquals("Lastik sensörü arızası", tyreWarning(TyreAlerts(systemFault = true))?.label)
    }

    @Test fun `bilinmeyen vites park sayılmaz`() {
        assertEquals("VİTES —", driveStatus(null, driving = false))
        assertEquals("SÜRÜŞ", driveStatus(null, driving = true))
        assertEquals("PARK", driveStatus(Gear.P, driving = false))
        assertEquals("GERİ", driveStatus(Gear.R, driving = true))
    }

    @Test fun `göstergede sınır aşımı yalnızca ikisi de bilinince`() {
        fun data(speed: Int?, limit: Int?) = ClusterData(speed, null, null, null, null, limit)
        assertTrue(data(51, 50).over)
        assertFalse(data(50, 50).over)
        assertFalse(data(90, null).over)
        assertFalse(data(null, 50).over)
    }
}
