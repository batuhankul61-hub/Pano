package app.pano.launcher.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceRankTest {
    private fun hit(name: String, detail: String = "", city: Boolean = false) = PlaceHit(Place(name, detail, 0.0, 0.0), city, "")
    private val alazeytin = hit("Alazeytin", "Bodrum")

    @Test fun yakindakiEslesmeOnce() {
        val r = PlaceRank.merge("ala", listOf(alazeytin), listOf(hit("Alanya", city = true)), listOf(hit("Alabama", city = true)))
        assertEquals(listOf("Alazeytin", "Alanya", "Alabama"), r.map { it.name })
    }

    @Test fun yazimHatasiYakindakiBenzeriniGecer() {
        val r = PlaceRank.merge("alazaeytin", listOf(hit("Alaattin Elmas Sokağı", "Şişli")), listOf(alazeytin))
        assertEquals("Alazeytin", r.first().name)
    }

    @Test fun adiYazilanSehirYakindakiSokagiGecer() {
        val r = PlaceRank.merge("ankara", listOf(hit("Ankara Caddesi", "Fatih")), listOf(hit("Ankara", city = true)))
        assertEquals(listOf("Ankara", "Ankara Caddesi"), r.map { it.name })
    }

    @Test fun harfiHarfineEslesmeYazimHatasindanOnce() {
        val r = PlaceRank.merge("alaza", listOf(hit("Alaçam", "Milas"), alazeytin), emptyList())
        assertEquals("Alazeytin", r.first().name)
    }

    @Test fun ayniYerBirKezGorunur() = assertEquals(1, PlaceRank.merge("ala", listOf(alazeytin), listOf(alazeytin)).size)

    @Test fun yedekAramaYaniti() {
        val hits = RouteEngine.parseNominatim(
            """[{"lat":"40.99","lon":"29.08","addresstype":"residential","name":"ankara","address":{"road":"ankara","suburb":"Yenisahra Mahallesi","town":"Ataşehir","province":"İstanbul"}},
            {"lat":"39.92","lon":"32.85","addresstype":"city","name":"Ankara","address":{"city":"Ankara","town":"Çankaya","province":"Ankara"}}]""",
        )
        assertEquals("Yenisahra Mahallesi, Ataşehir, İstanbul", hits[0].place.detail)
        assertEquals(39.92, PlaceRank.merge("ankara", hits.take(1), hits.drop(1)).first().lat, 0.0)
    }

    @Test fun turkceHarfVeAdres() {
        assertTrue(PlaceRank.matches("sisli HASTANE", hit("Hastanesi", "Şişli")))
        assertTrue(PlaceRank.matches("IĞDIR", hit("Iğdır")))
        assertTrue(PlaceRank.matches("istanbul", hit("İstanbul")))
        assertFalse(PlaceRank.matches("ala", hit("Kale")))
    }
}
