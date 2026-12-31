package app.pano.launcher.keyboard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordBookTest {
    private val book = File("src/main/assets/klavye/kelimeler.txt").bufferedReader().use { WordBook(it) }

    @Test fun `liste arama sirasinda`() {
        val folded = book.plain.map { w -> w.map(::fold).joinToString("") }
        assertEquals(folded.sorted(), folded)
    }

    @Test fun `her harfin tusu var`() = book.plain.forEach { w -> w.forEach { assertTrue(w, keyOf(it) in KeyLayout.letters) } }

    @Test fun `tamamlama`() {
        assertTrue("merhaba" in book.suggest("mer"))
        assertTrue("İstanbul" in book.suggest("ista"))
        assertTrue("hastane" in book.suggest("hasta"))
        assertEquals(emptyList<String>(), book.suggest(""))
        assertEquals(emptyList<String>(), book.suggest("a1"))
    }

    @Test fun `turkce harfsiz yazim duzelir`() {
        assertEquals("için", book.suggest("icin").first())
        assertEquals("şarkı", book.suggest("sarki").first())
        assertEquals("müslüm", book.suggest("muslum").first().lowercase())
    }

    @Test fun `yanlis tus duzelir`() {
        assertTrue(book.suggest("merhsba").toString(), "merhaba" in book.suggest("merhsba"))
        assertTrue(book.suggest("esczane").toString(), book.suggest("ezcane").contains("eczane"))
    }

    @Test fun `argo onerilmez`() = listOf("orospu", "piç", "göt", "amına", "sikeyim").forEach { assertTrue(it, it !in book.plain) }

    @Test fun `tus yerleri`() {
        val a = 0.65f
        assertEquals('q', KeyLayout.at(0.2f, 0.1f, a))
        assertEquals('a', KeyLayout.at(0.7f, 1.5f * a, a))
        assertNull(KeyLayout.at(1f, 2.5f * a, a)) // Büyük harf
        assertNull(KeyLayout.at(11.5f, 2.5f * a, a)) // Sil
        KeyLayout.letters.forEach { assertEquals(it, KeyLayout.at(KeyLayout.x(it), KeyLayout.y(it, a), a)) }
    }
}
