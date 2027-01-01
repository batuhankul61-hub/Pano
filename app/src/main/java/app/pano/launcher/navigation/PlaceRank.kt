package app.pano.launcher.navigation

import java.text.Normalizer

/** Arama sonucu adayı. [isCity] il, şehir ya da ilçe merkezi; [region] il / ilçe adları (yazılan yer adıyla eşleşsin diye). */
internal data class PlaceHit(val place: Place, val isCity: Boolean, val region: String)

/**
 * Yer aramasında sonuçların sırası. Photon dünyanın her yerinden sonuç veriyor ve yazım benzerliğini
 * gevşek tutuyor; "alaza" yazınca Bodrum'daki Alazeytin yerine Brezilya'daki Alazão çıkıyordu.
 * Sıra: adı birebir yazılan şehir, harfi harfine eşleşenler, yazım hatasıyla eşleşenler, yalnızca
 * benzeyenler; her birinde önce yakın çevre, sonra ülke, sonra dünya. Her öbekte Photon'un kendi sırası korunur;
 * yalnızca aynı adı taşıyanlar (marketin şubeleri) kendi aralarında yakından uzağa dizilir.
 */
internal object PlaceRank {
    private const val MAX_RESULTS = 10

    /** Yakındakiler bu kadar satırı geçemez: çok sonuçlu aramada ("ala") uzaktaki şehirler de listede kalsın. */
    private const val MAX_NEAR = 8

    /** Aynı adlı iki şehir kaydı (il ve merkezi) bu kadar yakınsa tek yerdir. */
    private const val SAME_CITY_M = 30_000.0

    /** [lat], [lon]: aramanın merkezi; bilinmiyorsa aynı adlı yerler Photon'un sırasında kalır. */
    fun merge(
        query: String,
        near: List<PlaceHit>,
        country: List<PlaceHit>,
        world: List<PlaceHit> = emptyList(),
        lat: Double? = null,
        lon: Double? = null,
    ): List<Place> {
        val q = normalize(query)
        // Ülke araması yakındakileri de döndürür; aynı yer iki öbekte sayılmaz.
        val nearKeys = near.map { key(it.place) }.toSet()
        val tiers = near.map { it to tier(q, it, 0) } +
            country.filter { key(it.place) !in nearKeys }.map { it to tier(q, it, 1) } +
            world.map { it to tier(q, it, 2) }
        val sorted = tiers.sortedWith(compareBy({ it.second }, { if (it.second / 10 == 2) -commonStart(q, it.first) else 0 }))
        val unique = nearestFirst(sorted, lat, lon).distinctBy { key(it.first.place) }.fold(emptyList<Pair<PlaceHit, Int>>()) { kept, hit ->
            if (kept.any { sameCity(it.first, hit.first) }) kept else kept + hit
        }
        val extraNear = unique.filter { key(it.first.place) in nearKeys }.drop(MAX_NEAR).toSet()
        return (unique.filter { it !in extraNear } + extraNear).map { it.first.place }.take(MAX_RESULTS)
    }

    private fun key(p: Place) = "${p.name}|${p.detail}"

    private fun sameCity(a: PlaceHit, b: PlaceHit) = a.isCity && b.isCity && normalize(a.place.name) == normalize(b.place.name) &&
        distanceM(a.place.lat, a.place.lon, b.place.lat, b.place.lon) < SAME_CITY_M

    /** Aynı öbekte aynı adı taşıyanlar, tuttukları sıralarda yakından uzağa yer değiştirir; ötekiler kıpırdamaz. */
    private fun nearestFirst(hits: List<Pair<PlaceHit, Int>>, lat: Double?, lon: Double?): List<Pair<PlaceHit, Int>> {
        if (lat == null || lon == null) return hits
        val out = hits.toMutableList()
        hits.indices.filter { !hits[it].first.isCity }.groupBy { hits[it].second to normalize(hits[it].first.place.name) }.values.forEach { slots ->
            val byDistance = slots.map { hits[it] }.sortedBy { distanceM(lat, lon, it.first.place.lat, it.first.place.lon) }
            slots.forEachIndexed { i, slot -> out[slot] = byDistance[i] }
        }
        return out
    }

    /** [area]: 0 yakın çevre, 1 ülke, 2 dünya. Harfi harfine eşleşen, yazım hatası payıyla eşleşenden önce gelir. */
    private fun tier(q: String, hit: PlaceHit, area: Int) = area + when {
        hit.isCity && normalize(hit.place.name) == q -> 0
        matches(q, hit, typos = false) -> 10
        matches(q, hit) -> 20
        else -> 30
    }

    /** Yazılanla ortak başlangıç (harf): "alaza" için Alazeytin (4) Alaçam'dan (3) yakındır. */
    private fun commonStart(q: String, hit: PlaceHit): Int {
        val words = words("${hit.place.name} ${hit.place.detail} ${hit.region}")
        return words(q).sumOf { t -> words.maxOfOrNull { it.commonPrefixWith(t).length } ?: 0 }
    }

    /** Yazılan her kelime, yerin adındaki ya da adresindeki bir kelimenin başıyla eşleşiyor mu? */
    fun matches(query: String, hit: PlaceHit, typos: Boolean = true): Boolean {
        val words = words("${hit.place.name} ${hit.place.detail} ${hit.region}")
        val typed = words(query)
        return typed.isNotEmpty() && typed.all { t -> words.any { startsLike(it, t, typos) } }
    }

    /** [word], [typed] ile başlıyor mu? Uzun kelimede bir iki harflik yazım hatası sayılmaz ("alazaeytin"). */
    private fun startsLike(word: String, typed: String, typos: Boolean): Boolean {
        if (word.startsWith(typed)) return true
        if (!typos) return false
        val allowed = when {
            typed.length < 5 -> 0
            typed.length < 8 -> 1
            else -> 2
        }
        return allowed > 0 && prefixDistance(word, typed) <= allowed
    }

    /** [typed]'ı [word]'ün herhangi bir başlangıcına çevirmek için gereken en az harf değişikliği. */
    private fun prefixDistance(word: String, typed: String): Int {
        var row = IntArray(word.length + 1) { it }
        for (i in 1..typed.length) {
            val next = IntArray(word.length + 1)
            next[0] = i
            for (j in 1..word.length) {
                val change = if (typed[i - 1] == word[j - 1]) 0 else 1
                next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + change)
            }
            row = next
        }
        return row.min()
    }

    private fun words(s: String) = normalize(s).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /** Türkçe harfler sadeleşir: "Şişli", "sisli" ve "SİSLİ" aynı sayılır. */
    fun normalize(s: String): String =
        Normalizer.normalize(s.trim().replace('İ', 'i').replace('I', 'i').replace('ı', 'i').lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
}
