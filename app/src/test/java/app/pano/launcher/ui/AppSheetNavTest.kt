package app.pano.launcher.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** "Nereye?" kartı hangi yolla kapanırsa kapansın bir kez haber verilir (başlatılmamış rota o zaman silinir). */
class AppSheetNavTest {
    private val asil = AppSheet.onNavClosed
    private var kapandi = 0

    @Before fun kur() { AppSheet.onNavClosed = { kapandi++ } }
    @After fun temizle() { AppSheet.close(); AppSheet.onNavClosed = asil }

    @Test fun `her kapanış yolu haber verir`() {
        val yollar = listOf<() -> Unit>(
            AppSheet::close, AppSheet::openMusic, AppSheet::openPhone, AppSheet::openQuick, { AppSheet.open("x", "y") },
        )
        yollar.forEach { kapat -> AppSheet.openNav(); kapat() }
        assertEquals(yollar.size, kapandi)
    }

    @Test fun `kart açık kalınca ya da zaten kapalıyken haber yok`() {
        AppSheet.close(); AppSheet.openMusic()
        AppSheet.openNav(); AppSheet.openNav()
        assertEquals(0, kapandi)
    }
}
