package app.pano.launcher.media

import app.pano.launcher.media.ClipFinder.Candidate
import app.pano.launcher.ui.clipAllowed
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipFinderTest {
    private fun ids(list: List<Candidate>, t: String, a: String) = ClipFinder.rank(list, t, a).map { it.id }

    @Test fun `parca adi sadelesir`() {
        assertEquals("FRANCHISE", ClipFinder.cleanTitle("FRANCHISE (feat. Young Thug & M.I.A.)"))
        assertEquals("Bohemian Rhapsody", ClipFinder.cleanTitle("Bohemian Rhapsody - 2011 Remaster"))
        assertEquals("Travis Scott", ClipFinder.mainArtist("Travis Scott, Young Thug, M.I.A."))
        assertEquals("(Remastered)", ClipFinder.cleanTitle("(Remastered)"))
    }

    @Test fun `resmi klip once, yanlis sarki hic`() {
        val l = listOf(
            Candidate("a", "Travis Scott - FRANCHISE (Lyrics)", "Lyrics Hub"),
            Candidate("b", "Travis Scott - Goosebumps (Official Video)", "TravisScottVEVO"),
            Candidate("c", "FRANCHISE (Official Music Video)", "TravisScottVEVO"),
            Candidate("d", "Franchise explained", "Business TV"),
        )
        assertEquals(listOf("c", "a"), ids(l, "FRANCHISE (feat. Young Thug)", "Travis Scott, Young Thug"))
    }

    @Test fun `canli ve cover geri planda, istenmisse degil`() {
        val l = listOf(Candidate("a", "Duman - Seni Kendime Sakladım (Live)", "Duman"), Candidate("b", "Duman - Seni Kendime Sakladım", "Duman"))
        assertEquals("b", ids(l, "Seni Kendime Sakladım", "Duman").first())
        assertEquals("a", ids(l, "Seni Kendime Sakladım (Live)", "Duman").first())
    }

    @Test fun `turkce harfler esit sayilir`() {
        assertEquals(ClipFinder.cacheKey("Işık", "ŞEBNEM"), ClipFinder.cacheKey("ışık", "Şebnem"))
        assertEquals(listOf("a"), ids(listOf(Candidate("a", "Sebnem Ferah - Sigara (Resmi Video)", "x")), "Sigara", "Şebnem Ferah"))
    }

    @Test fun `yanit okunur, canli yayin ve bozuk kimlik elenir`() {
        fun item(id: String, live: String) = """{"id":{"videoId":"$id"},"snippet":{"title":"Rock &amp; Roll","channelTitle":"K","liveBroadcastContent":"$live"}}"""
        val r = ClipFinder.parse("""{"items":[${item("abcdefghijk", "none")},${item("abcdefghijl", "live")},${item("x');evil(", "none")}]}""")
        assertEquals(listOf(Candidate("abcdefghijk", "Rock & Roll", "K")), r)
        assertTrue(ClipFinder.parse("{}").isEmpty())
    }

    @Test fun `kayit 30 gunden once tazelenir`() {
        val now = 10_000_000_000L
        assertEquals(listOf("a", "b"), ClipFinder.readCache("$now|a,b", now))
        assertEquals(emptyList<String>(), ClipFinder.readCache("$now|", now))
        assertNull(ClipFinder.readCache("${now - ClipFinder.CACHE_MS - 1}|a", now))
        assertNull(ClipFinder.readCache("bozuk", now))
    }

    @Test fun `hata nedeni anlasilir`() {
        val q = """{"error":{"code":403,"errors":[{"reason":"quotaExceeded"}],"status":"PERMISSION_DENIED"}}"""
        assertTrue(ClipFinder.errorMessage(403, ClipFinder.reason(q)).contains("hakkı doldu"))
        assertTrue(ClipFinder.errorMessage(403, "accessNotConfigured").contains("açık değil"))
        assertTrue(ClipFinder.errorMessage(400, "").contains("geçersiz"))
        assertEquals("", ClipFinder.reason("<html>"))
    }

    @Test fun `klip yalnizca parkta`() {
        val s = VehicleState(isPreview = false)
        assertTrue(clipAllowed(s.copy(gear = Gear.P, speedKmh = 0), false))
        assertFalse(clipAllowed(s.copy(gear = Gear.D, speedKmh = 0), true))
        assertFalse(clipAllowed(s.copy(gear = Gear.P, speedKmh = 12), true))
        assertFalse(clipAllowed(s.copy(gear = null), true))
        assertFalse(clipAllowed(s.copy(isPreview = true, gear = null), false))
    }
}
