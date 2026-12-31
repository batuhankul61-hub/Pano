package app.pano.launcher.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestartTest {
    @Test
    fun `yalniz Pano icinden baslatilan taze guncellemede acilir`() {
        assertTrue(Restart.shouldReopen(from = 174, at = 1_000, current = 181, now = 60_000))
        assertFalse("kayıt yok", Restart.shouldReopen(0, 0, 181, 60_000))
        assertFalse("sürüm değişmedi", Restart.shouldReopen(181, 1_000, 181, 60_000))
        assertFalse("eski kurulum", Restart.shouldReopen(174, 1_000, 181, 1_001 + Restart.WINDOW_MS))
        assertFalse("saat geri gitti", Restart.shouldReopen(174, 60_000, 181, 1_000))
    }
}
