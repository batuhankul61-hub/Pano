package app.pano.launcher.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterMapTest {
    @Test fun `paket varken araç göstergenin ortasında`() {
        for (t in app.pano.launcher.settings.VisualTheme.entries) packageFrame(t).let { assertEquals(t.name, 640, (it.left + it.right) / 2) }
    }

    @Test fun `yalnızca izinli komutlar`() {
        assertEquals(setOf(16, 35, 18, 0), ClusterMap.CODES)
        for (code in listOf(1, 29, 30, 31, 39, 257, 258)) assertThrows(IllegalArgumentException::class.java) { ClusterMap.call(code) }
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

    @Test fun `gizlenen katmanlar geri açılır`() {
        val o = ClusterMap.Overlay.entries
        assertEquals(listOf(13 to 12, 259 to 260), o.map { it.hide to it.show })
        val codes = Regex("i32 1000 i32 (\\d+)").findAll(ClusterMap.reopen(o)).map { it.groupValues[1].toInt() }.toList()
        assertEquals(listOf(12, 260), codes)
        assertTrue("t.gizli" in ClusterMap.remember("t", o))
        assertTrue("[ -f /data/local/tmp/pano_gosterge_t.gizli ] && sh" in ClusterMap.guard("t", 7))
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

    @Test fun `kendiliğinden açılması için hız okunmalı ve uyarı olmadığı bilinmeli`() {
        assertNull(ClusterMap.blocker(speedLost = false, warningsReadable = true, warning = null))
        assertNotNull(ClusterMap.blocker(speedLost = true, warningsReadable = true, warning = null))
        assertNotNull(ClusterMap.blocker(speedLost = false, warningsReadable = true, warning = "Fren"))
        assertNotNull("okunamayan uyarı, uyarı yok demek değildir", ClusterMap.blocker(speedLost = false, warningsReadable = false, warning = null))
        assertNotNull(ClusterMap.blocker(speedLost = false, warningsReadable = null, warning = null))
    }

    @Test fun `uzun gözlem yalnızca araç yeni açıldıysa`() {
        assertEquals(0L, ClusterMap.settleMs(carRunning = true, slept = false))
        assertEquals("beklerken araç kapanıp açıldı", ClusterMap.SETTLE_MS, ClusterMap.settleMs(carRunning = true, slept = true))
        assertEquals(ClusterMap.SETTLE_MS, ClusterMap.settleMs(carRunning = false, slept = false))
    }

    @Test fun `gösterge yakınlığı ayarı hıza göre yakınlığa eklenir`() {
        assertEquals(17.0, clusterZoom(0, 0), 0.0)
        assertEquals(15.0, clusterZoom(110, 0), 0.0)
        assertEquals("aynı fark her hızda", 1.0, clusterZoom(110, 2) - clusterZoom(110, 0), 0.0)
        assertEquals("sınır dışı kayıt", clusterZoom(50, 4), clusterZoom(50, 99), 0.0)
        for (s in listOf(null, 0, 45, 75, 130)) for (z in -4..4) assertTrue(clusterZoom(s, z) in 13.0..19.0)
    }

    @Test fun `uygun olmayan cihazda başlamaz`() {
        assertNull(ClusterMap.unsupported("sdk=29\nService AutoContainer: found"))
        assertNotNull(ClusterMap.unsupported("sdk=33\nService AutoContainer: found"))
        assertNotNull(ClusterMap.unsupported("sdk=29\nService AutoContainer: not found"))
        assertNotNull(ClusterMap.unsupported(""))
    }

    @Test fun `gösterge ekranı araçtan bulunur`() {
        val main = "    mBaseDisplayInfo=DisplayInfo{\"Yerleşik Ekran, displayId 0\", uniqueId \"local:1\", app 1280 x 720, real 1280 x 720"
        fun virtual(id: Int, size: String, owner: String = "") =
            "    mBaseDisplayInfo=DisplayInfo{\"x, displayId $id\", uniqueId \"virtual:x\", app $size, real $size$owner"
        val byd = ", owner com.xdja.containerservice (uid 1000)"
        assertNull("araç yeni açıldı", ClusterMap.gaugeDisplay(main))
        assertNull(ClusterMap.gaugeDisplay(""))
        assertEquals(1, ClusterMap.gaugeDisplay("$main\n${virtual(1, "1280 x 480")}"))
        assertNull("başka uygulamanın ekranı", ClusterMap.gaugeDisplay("$main\n${virtual(1, "720 x 1280")}"))
        assertEquals(3, ClusterMap.gaugeDisplay("$main\n${virtual(2, "1280 x 480")}\n${virtual(3, "1920 x 720", byd)}"))
        assertTrue("--display 3 " in ClusterMap.open("t", 3))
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

    @Test fun `harita kaynağı yazısı varsayılan açık`() = assertTrue(app.pano.launcher.settings.StyleSettings().clusterCredit)
}
