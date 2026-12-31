package app.pano.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WallpaperBuiltinTest {
    @Test
    fun `yerlesik anahtarlar tektir ve geri bulunur`() {
        val all = Wallpapers.Builtin.entries
        assertEquals(all.size, all.map { it.key }.toSet().size)
        all.forEach { assertEquals(it, Wallpapers.builtin(it.key)) }
        assertNull(Wallpapers.builtin(""))
        assertNull(Wallpapers.builtin("ek-1.jpg"))
    }
}
