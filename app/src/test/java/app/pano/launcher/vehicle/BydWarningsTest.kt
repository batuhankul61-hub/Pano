package app.pano.launcher.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BydWarningsTest {
    @Test fun `ikaz ışığı alt iki bitten okunur`() {
        assertEquals(true, BydWarnings.lampOn(1))
        assertEquals("üst bitler başka bilgi", true, BydWarnings.lampOn(0b1101))
        assertEquals(false, BydWarnings.lampOn(2))
        for (raw in listOf(0, 3, 255, -1, null)) assertNull("$raw", BydWarnings.lampOn(raw))
    }

    @Test fun `arıza yalnızca 1 ise var`() {
        assertEquals(true, BydWarnings.faultOn(1))
        assertEquals(false, BydWarnings.faultOn(0))
        for (raw in listOf(2, 255, -1, null)) assertNull("$raw", BydWarnings.faultOn(raw))
    }

    @Test fun `açık kapı yalnızca P dışında uyarı, cam hiç değil`() {
        val o = Openings(doorFrontLeft = true, windowFrontLeft = true, trunk = false)
        assertEquals(listOf("Sol ön kapı açık"), BydWarnings.openWarnings(o, Gear.D))
        assertTrue(BydWarnings.openWarnings(o, Gear.P).isEmpty())
        assertTrue("vites bilinmiyor", BydWarnings.openWarnings(o, null).isEmpty())
        assertTrue(BydWarnings.openWarnings(null, Gear.D).isEmpty())
    }
}
