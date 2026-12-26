package app.pano.launcher.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterMapTest {
    @Test fun `yalnızca izinli komutlar`() {
        assertEquals(setOf(16, 35, 18, 0), ClusterMap.CODES)
        for (code in listOf(1, 29, 30, 31, 39)) assertThrows(IllegalArgumentException::class.java) { ClusterMap.call(code) }
        val sent = Regex("i32 1000 i32 (\\d+)").findAll(ClusterMap.guard("t", 7)).map { it.groupValues[1].toInt() }.toList()
        assertEquals(listOf(18, 0, 18, 0), sent)
    }

    @Test fun `bekçi süreci izler ve gövdesi tırnak kırmaz`() {
        val g = ClusterMap.guard("t", 4321)
        assertTrue("[ -d /proc/4321 ] || break" in g)
        assertEquals("gövde tek tırnak içinde", 2, g.count { it == '\'' })
        assertTrue(ClusterMap.alive("bekci=var"))
        assertFalse(ClusterMap.alive(""))
    }

    @Test fun `harita göstergedeyken bekçi daha kısa bekler`() {
        val g = ClusterMap.guard("t", 7)
        assertTrue("sinir=8; while" in g)
        assertTrue("s*) sinir=3;;" in g)
        assertTrue("echo 5 >" in ClusterMap.beat("t", 5))
        assertTrue("echo s5 >" in ClusterMap.beat("t", 5, shown = true))
    }

    @Test fun `hız üç saniyeden uzun okunamazsa kayıp sayılır`() {
        assertFalse(ClusterMap.readingLost(now = 10_000, at = 10_000))
        assertFalse(ClusterMap.readingLost(now = 13_000, at = 10_000))
        assertTrue(ClusterMap.readingLost(now = 13_001, at = 10_000))
        assertTrue("hiç okunmadı", ClusterMap.readingLost(now = 10_000, at = 0))
    }

    @Test fun `uygun olmayan cihazda başlamaz`() {
        assertNull(ClusterMap.unsupported("sdk=29\nService AutoContainer: found"))
        assertNotNull(ClusterMap.unsupported("sdk=33\nService AutoContainer: found"))
        assertNotNull(ClusterMap.unsupported("sdk=29\nService AutoContainer: not found"))
        assertNotNull(ClusterMap.unsupported(""))
    }

    @Test fun `hizmet yanıtı`() {
        val ok = "Result: Parcel(00000000 00000001   '........')"
        assertTrue(ClusterMap.accepted("bekci=var\n$ok", 1))
        assertTrue(ClusterMap.accepted("Result: Parcel(\n  0x00000000: 00000000 00000001 '........')", 1))
        assertTrue(ClusterMap.accepted("$ok\n$ok", 2))
        assertFalse("geri dönüşün yarısı yetmez", ClusterMap.accepted(ok, 2))
        assertFalse(ClusterMap.accepted("Result: Parcel(ffffffff 00000010 '........')", 1))
        assertFalse(ClusterMap.accepted("service: Service AutoContainer does not exist", 1))
    }
}
