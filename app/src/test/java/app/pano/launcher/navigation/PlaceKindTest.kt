package app.pano.launcher.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceKindTest {
    @Test fun turAdiTaninir() {
        assertEquals(PlaceKind.Pharmacy, PlaceKind.of("Eczane "))
        assertEquals(PlaceKind.Fuel, PlaceKind.of("benzin  istasyonu"))
        assertEquals(PlaceKind.Market, PlaceKind.of("SÜPERMARKET"))
        assertEquals(PlaceKind.Hospital, PlaceKind.of("en yakın hastane"))
        assertEquals(PlaceKind.Bakery, PlaceKind.of("FIRIN"))
    }

    /** Özel adlar ve yer adları adla aranmaya devam eder. */
    @Test fun ozelAdTurSayilmaz() {
        listOf("istanbul havalimanı", "migros", "ankara", "bodrum", "ala", "eczane yağmur", "market sokağı", "petrol ofisi", "nöbetçi eczane", "cami", "")
            .forEach { assertNull(it, PlaceKind.of(it)) }
    }

    @Test fun yakindanUzagaVeTekKayit() {
        val r = RouteEngine.parseKind(
            """{"features":[
            {"geometry":{"coordinates":[28.99,41.02]},"properties":{"osm_key":"amenity","osm_value":"pharmacy","name":"Eczane Reyhan","city":"İstanbul"}},
            {"geometry":{"coordinates":[28.981,41.011]},"properties":{"osm_key":"amenity","osm_value":"pharmacy","name":"Ataman Eczanesi","city":"İstanbul"}},
            {"geometry":{"coordinates":[28.9811,41.0111]},"properties":{"osm_key":"amenity","osm_value":"pharmacy","name":"Eczane Ataman","city":"İstanbul"}},
            {"geometry":{"coordinates":[28.983,41.011]},"properties":{"osm_key":"amenity","osm_value":"pharmacy","street":"İmran Öktem Caddesi","city":"Fatih","state":"İstanbul"}}]}""",
            PlaceKind.Pharmacy, 41.01, 28.98,
        )
        assertEquals(listOf("Ataman Eczanesi", "Eczane", "Eczane Reyhan"), r.map { it.name })
        assertEquals("İmran Öktem Caddesi, Fatih", r[1].detail)
    }
}
