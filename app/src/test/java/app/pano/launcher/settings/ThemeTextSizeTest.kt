package app.pano.launcher.settings

import app.pano.launcher.ui.taperedTextScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTextSizeTest {
    @Test
    fun `her tema kendi yazi boyutunu hatirlar`() {
        val s = StyleSettings(look = VisualTheme.Clear).withTextSize(ThemeTextSize.Huge)
        assertEquals(ThemeTextSize.Huge, s.textSize)
        assertEquals(ThemeTextSize.Normal, s.copy(look = VisualTheme.HyperX).textSize)
        assertEquals(ThemeTextSize.Huge, s.copy(look = VisualTheme.HyperX).copy(look = VisualTheme.Clear).textSize)
    }

    @Test
    fun `normal secilince kayit kalkar`() {
        val s = StyleSettings().withTextSize(ThemeTextSize.Large).withTextSize(ThemeTextSize.Normal)
        assertTrue(s.textSizes.isEmpty())
    }

    @Test
    fun `dar kartli temada en buyuk boy sinirlanir`() {
        assertEquals(ThemeTextSize.Large, StyleSettings(look = VisualTheme.CarPlay).withTextSize(ThemeTextSize.Huge).textSize)
    }

    @Test
    fun `kucuk yazi buyur buyuk rakam buyumez`() {
        assertEquals(1.3f, taperedTextScale(1.3f, 18f), 0.001f)
        assertEquals(1.15f, taperedTextScale(1.3f, 48f), 0.001f)
        assertEquals(1f, taperedTextScale(1.3f, 140f), 0.001f)
        assertEquals(1f, taperedTextScale(1f, 18f), 0.001f)
    }
}
