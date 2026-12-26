package app.pano.launcher.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Google'ın kapatma nedenleri kullanıcıya anlaşılır ve anahtarsız gösterilir. */
class LiveCloseMessageTest {
    private fun starts(code: Int, reason: String, expected: String) =
        LiveProtocol.closeMessage(code, reason).let { assertTrue("$reason → $it", it.startsWith(expected)) }

    @Test fun `1008 nedenine gore ayrilir`() {
        starts(1008, "API key not valid. Please pass a valid API key.", "Google API anahtarını kabul etmedi")
        starts(1008, "Request had invalid authentication credentials. Expected OAuth 2 access token", "Google API anahtarını kabul etmedi")
        starts(1008, "Your API key was reported as leaked. Please use another API key.", "Google bu API anahtarını sızmış")
        starts(1008, "Your project has been denied access. Please contact support.", "Google, anahtarın bağlı olduğu projeye")
        starts(1008, "Permission denied on the service.", "Bu API anahtarının Gemini'ye izni yok")
        starts(1008, "Operation is not implemented, or supported, or enabled.", "Google bu anahtarla sesli modeli açmadı")
        starts(1008, "Session closed due to client inactivity.", "Uzun süre ses gitmediği")
        starts(1008, "Requests to this API generativelanguage.googleapis.com are blocked.", "Bu anahtar Gemini API'ye kapalı")
        starts(1011, "You exceeded your current quota, please check your plan and billing details.", "Kota doldu")
    }

    @Test fun `bilinmeyen neden oldugu gibi eklenir`() {
        assertEquals("Google bağlantıyı kapattı.\nGoogle: Something new (1008)", LiveProtocol.closeMessage(1008, "Something new"))
        assertEquals("Google bağlantıyı kapattı. (kod 1008, neden bildirilmedi)", LiveProtocol.closeMessage(1008, ""))
        assertEquals(LiveProtocol.SESSION_OVER, LiveProtocol.closeMessage(1000, ""))
    }

    @Test fun `anahtar metinde gorunmez`() {
        val m = LiveProtocol.closeMessage(1008, "Bad key AQ.Ab8uydurma-deger_1 and AIzaUydurmaDeger")
        assertFalse(m, "ydurma" in m)
    }

    @Test fun `iki anahtar bicimi de taninir`() {
        assertTrue(LiveProtocol.looksLikeKey("AQ.uydurma"))
        assertTrue(LiveProtocol.looksLikeKey("AIzauydurma"))
        assertFalse(LiveProtocol.looksLikeKey("sk-uydurma"))
    }

    @Test fun `yedek model yalnizca model sorununda denenir`() {
        assertTrue(LiveProtocol.worthFallback(1008, "models/gemini-live-1 is not found for API version v1beta"))
        assertTrue(LiveProtocol.worthFallback(1007, "Unknown name \"customVocabulary\""))
        assertFalse(LiveProtocol.worthFallback(1008, "API key not valid."))
        assertFalse(LiveProtocol.worthFallback(1008, "Requests to this API are blocked."))
        assertFalse(LiveProtocol.worthFallback(1011, "You exceeded your current quota"))
    }
}
