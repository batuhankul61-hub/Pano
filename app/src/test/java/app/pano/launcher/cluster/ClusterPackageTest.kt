package app.pano.launcher.cluster

import app.pano.launcher.navigation.ClusterGuide
import app.pano.launcher.settings.ThemeTextSize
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
        val o = JSONObject(ClusterPackage.json(7, "HyperX", true, false, ClusterGuide(3, "350 m", 350, "\"A\"\n" + "ş".repeat(200)), "x".repeat(300), null))
        assertEquals(3, o.getJSONObject("yon").getInt("ok"))
        assertEquals(60, o.getJSONObject("yon").getString("yol").length)
        assertEquals(80, o.getJSONObject("muzik").getString("ad").length)
    }

    /** Paketin tanıdığı adlar: Pano-gosterge/paket/tema/Durum.qml `temalar`. Yeni tema eklenince pakete de eklenmeli ya da `packageTheme` ile karşılığı verilmeli. */
    @Test fun `tema adları paketle aynı`() {
        val paket = setOf("Ufuk", "Horizon", "HyperX", "Clear", "Cift")
        assertTrue(VisualTheme.entries.all { ClusterPackage.packageTheme(it) in paket })
    }

    @Test
    fun `pakete her temanin kendi adi gider`() {
        assertEquals("Clear", ClusterPackage.packageTheme(VisualTheme.Clear))
        assertEquals("Cift", ClusterPackage.packageTheme(VisualTheme.Cift))
    }

    @Test fun `yazi boyutu yuzde olarak gider`() {
        assertEquals(100, JSONObject(ClusterPackage.json(1, "Ufuk", false, true, null, null, null)).getInt("yazi"))
        assertEquals(130, JSONObject(ClusterPackage.json(1, "Clear", false, true, null, null, null, 130)).getInt("yazi"))
        // Paket (Durum.qml) yalnız bu değerleri tanır.
        assertEquals(listOf(100, 115, 130), ThemeTextSize.entries.map { Math.round(it.scale * 100) })
    }

    @Test fun `direksiyon menusunun secimi okunur`() {
        assertEquals(ClusterPackage.Choice("17", "HyperX"), ClusterPackage.parseChoice("""{"n":"17","tema":"HyperX"}"""))
        assertEquals("BYD", ClusterPackage.parseChoice("""{"n":"18","tema":"BYD"}""")?.theme)
        for (bad in listOf("", "{", """{"n":"17","te""", """{"tema":"HyperX"}""", """{"n":"17","tema":"Yok"}""", "x".repeat(300)))
            assertEquals(bad, null, ClusterPackage.parseChoice(bad))
    }

    @Test fun `kalan yol ve süre yalnız bilinince gider`() {
        fun yon(g: ClusterGuide) = JSONObject(ClusterPackage.json(1, "Cift", true, false, g, null, null)).getJSONObject("yon")
        assertEquals("12 km · 18 dk", yon(ClusterGuide(3, "350 m", 350, "A", 12_300.0, 1_080.0)).getString("kalan"))
        assertEquals("142 km · 1 sa 45 dk", yon(ClusterGuide(3, "350 m", 350, "A", 142_000.0, 6_300.0)).getString("kalan"))
        assertFalse(yon(ClusterGuide(3, "350 m", 350, "A")).has("kalan"))
        assertFalse(yon(ClusterGuide(3, "350 m", 350, "A", 12_300.0, null)).has("kalan"))
    }
}
