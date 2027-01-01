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

    private fun at(name: String, detail: String, lat: Double, lon: Double, city: Boolean = false) = PlaceHit(Place(name, detail, lat, lon), city, "")

    @Test fun ayniAdliSubelerYakindanUzaga() {
        val near = listOf(at("Migros", "Ataşehir", 40.99, 29.13), at("Migros", "Şişli", 41.05, 28.98), at("Migros", "Fatih", 41.01, 28.95))
        val r = PlaceRank.merge("migros", near, near + at("Migros", "Bursa", 40.2, 29.0), lat = 41.01, lon = 28.98)
        assertEquals(listOf("Fatih", "Şişli", "Ataşehir", "Bursa"), r.map { it.detail })
    }

    /** Uzaktaki havalimanı, yakındaki benzer adlı yerin arkasına düşmez. */
    @Test fun farkliAdlardaSunucununSirasiKalir() {
        val near = listOf(at("İstanbul Havalimanı", "", 41.27, 28.73), at("İstanbul Atatürk Havalimanı", "", 40.98, 28.82))
        assertEquals("İstanbul Havalimanı", PlaceRank.merge("istanbul havalimanı", near, near, lat = 41.01, lon = 28.98).first().name)
    }

    @Test fun cokYakinSonucUzakSehriSilmez() {
        val near = (1..20).map { at("Ala $it Sokağı", "Fatih", 41.0, 28.9) }
        val r = PlaceRank.merge("ala", near, listOf(at("Alanya", "Antalya", 36.5, 32.0, city = true)), lat = 41.01, lon = 28.98)
        assertEquals(10, r.size)
        assertEquals("Alanya", r[8].name)
    }

    @Test fun ilVeMerkeziTekSatir() {
        val r = PlaceRank.merge("ankara", emptyList(), listOf(at("Ankara", "Çankaya", 39.92, 32.85, true), at("Ankara", "", 39.93, 32.8, true)))
        assertEquals(listOf("Çankaya"), r.map { it.detail })
    }

    @Test fun photonYaniti() {
        val hits = RouteEngine.parsePhoton(
            """{"features":[
            {"geometry":{"coordinates":[27.43,37.03]},"properties":{"osm_key":"place","osm_value":"town","name":"Bodrum","state":"Muğla"}},
            {"geometry":{"coordinates":[32.4,39.4]},"properties":{"osm_key":"place","osm_value":"village","name":"Kadıköy","county":"Haymana","state":"Ankara"}},
            {"geometry":{"coordinates":[28.9,41.0]},"properties":{"osm_key":"railway","osm_value":"subway","name":"M1A Metro Hattı","state":"İstanbul"}}]}""",
        )
        assertEquals(listOf("Muğla", "Haymana, Ankara"), hits.map { it.place.detail })
    }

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
