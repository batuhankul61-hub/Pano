package app.pano.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardGapTest {
    @Test fun `aractaki olculer`() {
        assertEquals(60, keyboardGap(29, 720, 381, 60)) // klavye açık
        assertEquals(0, keyboardGap(29, 720, 720, 60))  // kapalı
        assertEquals(0, keyboardGap(29, 720, 660, 60))  // yalnız sistem çubuğu görünür
        assertEquals(0, keyboardGap(29, 720, 381, 0))   // çubuğa yer ayrılmamış
        assertEquals(0, keyboardGap(35, 720, 381, 60))  // yeni Android'de sorun yok
    }
}
