package app.pano.launcher.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMatcherTest {
    private val book = listOf(
        "Doğaç Duman Örnek Otel CEO", "Efekan Koru", "Ayşe Yılmaz", "Ayşe Demir", "Ali", "Aliye Kaya", "Can Öz", "Canan Şen", "Mehmet Işık",
    )

    private fun find(q: String) = ContactMatcher.find(q, book) { it }
    private fun names(q: String) = find(q).items

    @Test fun kayittaki_her_kelimeyle_bulunur() {
        val dogac = listOf("Doğaç Duman Örnek Otel CEO")
        for (q in listOf("Doğaç", "Doğaç Duman", "Örnek Otel", "duman", "DOĞAÇ", "dogac")) {
            assertEquals(q, dogac, names(q))
            assertFalse(q, find(q).approximate)
        }
    }

    @Test fun bolunmus_ad_bulunur() {
        for (q in listOf("Efekan", "Efe kan", "Efe kan koru", "Efekan Koru", "efe Kan Koru'yu")) assertEquals(q, listOf("Efekan Koru"), names(q))
    }

    @Test fun ekler_yok_sayilir() {
        for (q in listOf("Doğaç'ı", "Doğaç’ı", "Doğacı")) assertEquals(q, listOf("Doğaç Duman Örnek Otel CEO"), names(q))
        assertEquals(listOf("Ali"), names("Ali'yi"))
        assertEquals(listOf("Efekan Koru"), names("Efekanı"))
    }

    @Test fun benzer_ses_yaklasik_sayilir() {
        for (q in listOf("Doğaş", "Dogaj", "Toğaç", "Doğaç Damla")) {
            assertEquals(q, listOf("Doğaç Duman Örnek Otel CEO"), names(q))
            assertTrue(q, find(q).approximate)
        }
        assertEquals(listOf("Efekan Koru"), names("Efecan Koru"))
    }

    @Test fun birden_cok_kisi_hepsi_doner() = assertEquals(listOf("Ayşe Yılmaz", "Ayşe Demir"), names("Ayşe"))

    @Test fun tam_ad_one_gecer() {
        assertEquals(listOf("Ali"), names("Ali"))
        assertEquals(listOf("Can Öz"), names("Can"))
        assertEquals(listOf("Ayşe Demir"), names("Ayşe Demir"))
    }

    @Test fun ilgisiz_ad_bulunmaz() {
        for (q in listOf("Berkay", "Zeynep", "Su", "", "...")) assertTrue(q, names(q).isEmpty())
    }
}
