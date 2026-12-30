package app.pano.launcher.cluster

import app.pano.launcher.navigation.ClusterGuide
import app.pano.launcher.settings.VisualTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterPackageTest {
    @Test fun `yön ve müzik yoksa yazılmaz`() {
        val o = JSONObject(ClusterPackage.json(1, "Ufuk", false, true, null, " ", null))
        assertEquals("Ufuk", o.getString("tema"))
        assertFalse(o.getBoolean("harita"))
        assertTrue(o.getBoolean("gunduz"))
        assertFalse(o.has("yon")); assertFalse(o.has("muzik"))
    }

    @Test fun `tırnaklı ve uzun metin dosyayı bozmaz`() {
        val o = JSONObject(ClusterPackage.json(7, "Titan", true, false, ClusterGuide(3, "350 m", 350, "\"A\"\n" + "ş".repeat(200)), "x".repeat(300), null))
        assertEquals(3, o.getJSONObject("yon").getInt("ok"))
        assertEquals(60, o.getJSONObject("yon").getString("yol").length)
        assertEquals(80, o.getJSONObject("muzik").getString("ad").length)
    }

    /** Paketin tanıdığı adlar: Pano-gosterge/paket/tema/Durum.qml `temalar`. Yeni tema eklenince pakete de eklenmeli ya da `packageTheme` ile karşılığı verilmeli. */
    @Test fun `tema adları paketle aynı`() {
        val paket = setOf("Ufuk", "Horizon", "Panorama", "HyperX", "Alloy", "Titan", "CarPlay", "Classic")
        assertTrue(VisualTheme.entries.all { ClusterPackage.packageTheme(it) in paket })
    }

    @Test
    fun `okunakli temanin pakette karsiligi panoramik, digerleri kendi adi`() {
        assertEquals("Panorama", ClusterPackage.packageTheme(VisualTheme.Clear))
        assertEquals("Titan", ClusterPackage.packageTheme(VisualTheme.Titan))
    }
}
