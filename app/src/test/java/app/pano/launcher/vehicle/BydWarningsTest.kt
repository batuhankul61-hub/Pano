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

    private val lamp = "INSTRUMENT_2IN1_FAULT_"

    @Test fun `batarya düşük kararını ışık değil şarj yüzdesi verir`() {
        val lit = { f: String -> if (f == BydWarnings.LOW_BATTERY_LAMP) 1 else null }
        val full = BydWarnings.judge(100, lit)
        assertTrue(full.critical.isEmpty())
        assertTrue(full.notices.isEmpty())
        assertTrue(BydWarnings.judge(11) { null }.notices.isEmpty())
        for (soc in listOf(null, 0)) {
            val r = BydWarnings.judge(soc, lit)
            assertTrue("yüzde yoksa yalnızca ekranda", r.critical.isEmpty())
            assertEquals(listOf(BydWarnings.LOW_BATTERY_LAMP), r.notices.map { it.field })
        }
    }

    @Test fun `düşük şarj haritayı kapatmaz, yalnızca yazılır`() {
        for (soc in 1..10) {
            val r = BydWarnings.judge(soc) { null }
            assertTrue("%$soc", r.critical.isEmpty())
            assertEquals(listOf("Batarya düşük"), r.notices.map { it.label })
        }
        val fault = BydWarnings.judge(5) { if (it == "INSTRUMENT_B_M_BRAKE_SYSTEM") 1 else null }
        assertEquals("arıza düşük şarjda da kapatır", listOf("Fren sistemi"), fault.critical.map { it.label })
    }

    @Test fun `fren ve arıza göstergeyi geri verir, kodu yazar`() {
        val r = BydWarnings.judge(100) {
            when (it) { "${lamp}BRAKE_SYS_FAILURE_WARN_LIGHT" -> 1; "INSTRUMENT_BATTERY_BREAKDOWN" -> 1; else -> null }
        }
        assertEquals(listOf("Fren sistemi", "Batarya arızası"), r.critical.map { it.label })
        assertEquals("Fren sistemi [${lamp}BRAKE_SYS_FAILURE_WARN_LIGHT=1]", r.critical.first().detail)
        assertTrue(r.readable)
    }

    @Test fun `tanınmayan kod yalnızca ekranda`() {
        val r = BydWarnings.judge(100) { if (it == "INSTRUMENT_SRS_BREAKDOWN") 2 else 255 }
        assertTrue(r.critical.isEmpty())
        assertEquals(listOf("INSTRUMENT_SRS_BREAKDOWN"), r.notices.map { it.field })
        for (raw in listOf(null, -1, 0, 3, 255, 65535, Int.MAX_VALUE)) assertEquals("$raw", false, BydWarnings.unknownCode(raw))
    }

    @Test fun `ikaz iki okumada da görülmeli`() {
        val a = BydWarnings.Signal("a", "A", 1); val b = BydWarnings.Signal("b", "B", 1)
        assertTrue(BydWarnings.confirmed(emptyList(), listOf(a)).isEmpty())
        assertTrue("başka başka sinyaller", BydWarnings.confirmed(listOf(a), listOf(b)).isEmpty())
        assertEquals(listOf(a), BydWarnings.confirmed(listOf(a.copy(raw = 5), b), listOf(a)))
    }

    @Test fun `açık kapı yalnızca P dışında uyarı, cam hiç değil`() {
        val o = Openings(doorFrontLeft = true, windowFrontLeft = true, trunk = false)
        assertEquals(listOf("Sol ön kapı açık"), BydWarnings.openWarnings(o, Gear.D))
        assertTrue(BydWarnings.openWarnings(o, Gear.P).isEmpty())
        assertTrue("vites bilinmiyor", BydWarnings.openWarnings(o, null).isEmpty())
        assertTrue(BydWarnings.openWarnings(null, Gear.D).isEmpty())
    }
}
