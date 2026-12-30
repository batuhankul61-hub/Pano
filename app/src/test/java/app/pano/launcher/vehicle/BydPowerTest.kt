package app.pano.launcher.vehicle

import app.pano.launcher.ui.powerText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BydPowerTest {
    @Test fun `makul tam sayi oldugu gibi kW, eksi geri kazanim`() {
        assertEquals(18, BydPower.decode(listOf(18, null), null))
        assertEquals(-22, BydPower.decode(listOf(-22, null), 5.0))
        assertEquals(0, BydPower.decode(listOf(0, null), null))
    }

    @Test fun `genel tur hata verirse Engine turu kullanilir`() =
        assertEquals(12, BydPower.decode(listOf(-10013, 12), null))

    @Test fun `tam sayi yoksa ondalik`() {
        assertEquals(19, BydPower.decode(listOf(null, null), 18.6))
        assertNull(BydPower.decode(listOf(null, null), -10013.0))
    }

    @Test fun `deger yok isareti guc sayilmaz`() {
        assertNull(BydPower.decode(listOf(-1082130432, null), -1.0))
        assertNull(BydPower.decode(listOf(null, null), null))
    }

    @Test fun `yazi`() {
        assertEquals("18\u00A0kW", powerText(18))
        assertEquals("−22\u00A0kW", powerText(-22))
        assertNull(powerText(null))
    }
}
