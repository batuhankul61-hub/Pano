package app.pano.launcher.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RangeTest {
    @Test
    fun `gercek menzil oldugu gibi kalir`() {
        assertEquals(0, BydSignals.validRange(0))
        assertEquals(17, BydSignals.validRange(17))
        assertEquals(999, BydSignals.validRange(999))
    }

    @Test
    fun `isaret degerleri bilinmiyor sayilir`() {
        assertNull(BydSignals.validRange(null))
        assertNull(BydSignals.validRange(-1))
        assertNull(BydSignals.validRange(1000))
        assertNull(BydSignals.validRange(1021))
    }
}
