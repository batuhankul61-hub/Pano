package app.pano.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperDimTest {
    @Test
    fun `koyu gorsel karartilmaz, parlak gorsel sinirli karartilir`() {
        assertEquals(0f, Wallpapers.dimFor(0.1f), 0f)
        assertTrue(Wallpapers.dimFor(0.5f) in 0.2f..0.3f)
        assertEquals(0.5f, Wallpapers.dimFor(1f), 0f)
    }

    @Test
    fun `saatin kosesi yalniz parlaksa koyulasir`() {
        assertEquals(0f, Wallpapers.clockFor(List(32 * 18) { 0.2f }), 0f)
        assertEquals(0.6f, Wallpapers.clockFor(List(32 * 18) { i -> if (i % 32 == 28 && i / 32 == 1) 1f else 0f }), 0f)
    }

    @Test
    fun `numarali adlar sayi sirasiyla dizilir`() {
        assertEquals(listOf("1-a", "2-b", "10-c", "ek-1"), listOf("10-c", "ek-1", "2-b", "1-a").sortedWith(Wallpapers.byNumber))
    }

    @Test
    fun `yalniz sol yarisi kalabalik gorselde sol taraf koyulasir`() {
        fun image(f: (Int, Int) -> Float) = List(32 * 18) { f(it % 32, it / 32) }
        assertEquals(0f, Wallpapers.sideFor(image { _, _ -> 0.6f }), 0f)
        assertEquals(0f, Wallpapers.sideFor(image { x, y -> if (x >= 16 && (x + y) % 2 == 0) 1f else 0f }), 0f)
        assertEquals(0.45f, Wallpapers.sideFor(image { x, y -> if (x < 16 && (x + y) % 2 == 0) 1f else 0f }), 0f)
    }
}
