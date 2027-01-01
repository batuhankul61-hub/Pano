package app.pano.launcher.navigation

/**
 * Yer türleri: "eczane" yazan, adı Eczane olan yeri değil en yakın eczaneyi arıyor. Adla aramada "Eczane"
 * adlı otobüs durağı ve sokak öne geçiyor, adında tür geçmeyen yer (Opet, Shell) hiç çıkmıyordu.
 * Yalnızca yazının tamamı türse devreye girer; "eczane yağmur" ya da "market sokağı" adla aranır.
 * Cami yok: Photon ibadethanenin dinini süzemiyor, listeye kilise de girerdi.
 * [label] OSM'de adı yazılmamış yerlerde ad yerine gösterilir. [tags] Photon `osm_tag` süzgeçleri; birden çoksa herhangi biri yeter.
 */
internal enum class PlaceKind(val label: String, val tags: List<String>, vararg val words: String) {
    Pharmacy("Eczane", listOf("amenity:pharmacy"), "eczane", "eczaneler"),
    Fuel("Benzinlik", listOf("amenity:fuel"), "benzinlik", "benzinlikler", "benzinci", "benzin", "petrol", "akaryakıt", "benzin istasyonu", "akaryakıt istasyonu", "petrol istasyonu"),
    Market("Market", listOf("shop:supermarket", "shop:convenience"), "market", "marketler", "süpermarket", "bakkal"),
    Cafe("Kafe", listOf("amenity:cafe"), "kafe", "kafeler", "cafe", "kahveci"),
    Hospital("Hastane", listOf("amenity:hospital"), "hastane", "hastaneler"),
    Restaurant("Restoran", listOf("amenity:restaurant"), "restoran", "restoranlar", "restaurant", "lokanta"),
    Parking("Otopark", listOf("amenity:parking"), "otopark", "otoparklar", "park yeri"),
    Atm("ATM", listOf("amenity:atm"), "atm", "bankamatik"),
    Bank("Banka", listOf("amenity:bank"), "banka", "bankalar"),
    Hotel("Otel", listOf("tourism:hotel"), "otel", "oteller", "hotel"),
    Bakery("Fırın", listOf("shop:bakery"), "fırın", "fırınlar"),
    Police("Polis", listOf("amenity:police"), "polis", "karakol", "polis karakolu"),
    Mall("AVM", listOf("shop:mall"), "avm", "alışveriş merkezi"),
    CarWash("Oto yıkama", listOf("amenity:car_wash"), "oto yıkama", "araba yıkama"),
    Charger("Şarj istasyonu", listOf("amenity:charging_station"), "şarj", "şarj istasyonu", "şarj istasyonları"),
    ;

    companion object {
        private val NEAREST = Regex("^(bana )?(en yakin|yakindaki|yakinimdaki|yakinlardaki)( bir)? ")
        private val byWord = entries.flatMap { k -> k.words.map { PlaceRank.normalize(it) to k } }.toMap()

        /** Aynı yer OSM'de iki kez yazılmışsa ("Ataman Eczanesi" ile "Eczane Ataman") aralarındaki en çok uzaklık. */
        private const val SAME_PLACE_M = 100.0

        fun of(query: String): PlaceKind? =
            byWord[PlaceRank.normalize(query).replace(Regex("\\s+"), " ").replace(NEAREST, "")]
    }

    /** Yakından uzağa; aynı yerin ikinci kaydı atılır. */
    fun nearest(places: List<Place>, lat: Double, lon: Double, max: Int): List<Place> =
        places.sortedBy { distanceM(lat, lon, it.lat, it.lon) }.fold(emptyList<Place>()) { kept, p ->
            if (kept.any { ownName(it) == ownName(p) && distanceM(it.lat, it.lon, p.lat, p.lon) < SAME_PLACE_M }) kept else kept + p
        }.take(max)

    /** Adın tür sözcükleri dışında kalanı; sözcük sırası önemsiz. */
    private fun ownName(p: Place): Set<String> {
        val kindWords = words.map { PlaceRank.normalize(it) }
        return PlaceRank.words(p.name).filter { w -> kindWords.none { w.startsWith(it) } }.toSet()
    }
}
