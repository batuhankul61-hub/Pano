package app.pano.launcher.assistant

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Google'a yalnızca ad gider; numara gitmez. */
class ContactHintsTest {
    @Test fun `numara ve e-posta elenir`() {
        val names = ContactHints.pick(
            listOf("0532 111 22 33", "Efekan"),
            listOf("+905321112233", "Usta 5321112233", "a@b.com", "Ayşe 2", "Doğaç Duman Örnek Otel CEO", "  "),
        )
        assertEquals(listOf("Efekan", "Ayşe 2", "Doğaç Duman Örnek Otel CEO"), names)
    }

    @Test fun `sik arananlar onde ve tekrar yok`() {
        assertEquals(listOf("Efekan", "Ayşe", "Zeki"), ContactHints.pick(listOf("Ayşe", "Efekan", "Efekan"), listOf("EFEKAN", "Zeki")))
        assertEquals(ContactHints.MAX_NAMES, ContactHints.pick(emptyList(), List(900) { "Kişi " + ('a' + it / 26 % 26) + ('a' + it % 26) + ('a' + it / 676) }).size)
    }

    @Test fun `ad listesi talimata ve ses tanima ipucuna girer`() {
        assertEquals("", ContactHints.prompt(emptyList()))
        assertTrue("Efekan; Ayşe" in ContactHints.prompt(listOf("Efekan", "Ayşe")))
        fun hearing(model: String) = JSONObject(LiveProtocol.setup("t", JSONArray(), null, model, listOf("Efekan")))
            .getJSONObject("setup").also { assertEquals(model, it.getString("model")) }.getJSONObject("inputAudioTranscription")
        val h = hearing(LiveProtocol.MODEL)
        assertEquals("Efekan", h.getJSONArray("customVocabulary").getString(0))
        assertEquals("tr-TR", h.getJSONArray("languageCodes").getString(0))
        assertFalse(hearing(LiveProtocol.FALLBACK_MODEL).has("customVocabulary"))
    }
}
