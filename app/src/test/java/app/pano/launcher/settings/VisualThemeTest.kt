package app.pano.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VisualThemeTest {
    @Test
    fun `ufukta gorsel tema korunur`() {
        assertEquals(VisualTheme.Horizon, VisualTheme.fromLegacy("Ufuk", "Horizon"))
        assertEquals(VisualTheme.Panorama, VisualTheme.fromLegacy("Ufuk", "Panorama"))
        assertEquals(VisualTheme.HyperX, VisualTheme.fromLegacy("Ufuk", "HyperX"))
        assertEquals(VisualTheme.Ufuk, VisualTheme.fromLegacy("Ufuk", "Classic"))
    }

    @Test
    fun `kaldirilan izolin ufuk olur`() {
        assertEquals(VisualTheme.Ufuk, VisualTheme.fromLegacy("Ufuk", "Izolin"))
        assertEquals(VisualTheme.Ufuk, VisualTheme.fromLegacy("Ufuk", null))
    }

    @Test
    fun `carplay ve klasikte yerlesim one gecer`() {
        for (look in listOf("Classic", "Izolin", "Horizon", "Panorama", "HyperX", null)) {
            assertEquals(VisualTheme.CarPlay, VisualTheme.fromLegacy("CarPlay", look))
            assertEquals(VisualTheme.Classic, VisualTheme.fromLegacy("Pano", look))
        }
    }

    @Test
    fun `secim yoksa varsayilan kullanilir`() {
        assertNull(VisualTheme.fromLegacy(null, null))
        assertNull(VisualTheme.fromLegacy(null, "HyperX"))
        assertEquals(VisualTheme.Ufuk, StyleSettings().look)
    }
}
