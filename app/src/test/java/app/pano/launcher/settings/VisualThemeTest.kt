package app.pano.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VisualThemeTest {
    @Test
    fun `kayitli tema aynen gelir`() = VisualTheme.entries.forEach { assertEquals(it, VisualTheme.fromSaved(it.name)) }

    @Test
    fun `kaldirilan tema safak olur`() {
        for (t in listOf("Panorama", "Titan", "CarPlay", "Classic", "Alloy")) assertEquals(VisualTheme.Cift, VisualTheme.fromSaved(t))
    }

    @Test
    fun `cok eski ayarlar tasinir`() {
        assertEquals(VisualTheme.Horizon, VisualTheme.fromSaved(null, "Ufuk", "Horizon"))
        assertEquals(VisualTheme.HyperX, VisualTheme.fromSaved(null, "Ufuk", "HyperX"))
        assertEquals(VisualTheme.Cift, VisualTheme.fromSaved(null, "Ufuk", "Panorama"))
        assertEquals(VisualTheme.Ufuk, VisualTheme.fromSaved(null, "Ufuk", "Izolin"))
        assertEquals(VisualTheme.Ufuk, VisualTheme.fromSaved(null, "Ufuk", null))
        for (look in listOf("Classic", "HyperX", null)) {
            assertEquals(VisualTheme.Cift, VisualTheme.fromSaved(null, "CarPlay", look))
            assertEquals(VisualTheme.Cift, VisualTheme.fromSaved(null, "Pano", look))
        }
    }

    @Test
    fun `secim yoksa varsayilan kullanilir`() {
        assertNull(VisualTheme.fromSaved(null))
        assertNull(VisualTheme.fromSaved(null, null, "HyperX"))
        assertNull(VisualTheme.fromSaved("Bilinmeyen"))
        assertEquals(VisualTheme.Ufuk, StyleSettings().look)
    }
}
