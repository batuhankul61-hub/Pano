package app.pano.launcher.media

import android.content.Context
import android.util.Log
import app.pano.launcher.BuildConfig
import app.pano.launcher.update.SecretValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Çalan parçanın YouTube klibini bulur (YouTube Data API `search.list`). Anahtarı kullanıcı girer
 * (Ayarlar › Bildirim ve asistan); Google'a yalnızca parça ve sanatçı adı gider. Günlük arama hakkı
 * sınırlı (varsayılan 100) olduğundan sonuçlar cihazda en çok 30 gün saklanır (YouTube'un sınırı).
 */
object ClipFinder {
    private const val TAG = "ClipFinder"
    private const val PREFS = "pano_clip"
    private const val CACHE_PREFS = "pano_clip_cache"
    private const val MAX_CACHE = 300
    internal const val CACHE_MS = 29L * 24 * 60 * 60 * 1000

    val key = SecretValue(PREFS, "yt_key_enc", "pano_clip_key")

    data class Candidate(val id: String, val title: String, val channel: String)

    sealed interface Result {
        /** En uygun klip önce; ilki gömülü oynatılamıyorsa sıradaki denenir. */
        data class Found(val ids: List<String>) : Result
        data object None : Result
        data class Failed(val message: String) : Result
    }

    suspend fun find(context: Context, title: String, artist: String): Result = withContext(Dispatchers.IO) {
        if (BuildConfig.DEBUG) {
            // Emülatörde anahtarsız deneme: pano_debug.xml içinde preview_clip = YouTube video kimliği.
            context.getSharedPreferences("pano_debug", Context.MODE_PRIVATE).getString("preview_clip", null)
                ?.let { return@withContext Result.Found(it.split(',')) }
        }
        val name = cacheKey(title, artist)
        val cache = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        cache.getString(name, null)?.let { readCache(it, System.currentTimeMillis()) }?.let { ids ->
            return@withContext if (ids.isEmpty()) Result.None else Result.Found(ids)
        }
        val apiKey = key.get(context) ?: return@withContext Result.Failed("YouTube anahtarı yok. Ayarlar › Bildirim ve asistan › Müzik klipleri")
        try {
            val (code, text) = request(query(title, artist), apiKey)
            if (code !in 200..299) {
                Log.w(TAG, "arama başarısız: HTTP $code ${reason(text)}")
                return@withContext Result.Failed(errorMessage(code, reason(text)))
            }
            val best = rank(parse(text), title, artist).take(3)
            if (BuildConfig.DEBUG) best.forEach { Log.d(TAG, "aday ${it.id}: ${it.title} | ${it.channel}") }
            val ids = best.map { it.id }
            Log.i(TAG, "klip adayı: ${ids.size}")
            cache.edit().apply {
                if (cache.all.size >= MAX_CACHE) clear()
                putString(name, "${System.currentTimeMillis()}|${ids.joinToString(",")}")
            }.apply()
            if (ids.isEmpty()) Result.None else Result.Found(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "arama başarısız: ${e.javaClass.simpleName}")
            Result.Failed("YouTube'a ulaşılamadı. İnterneti kontrol et.")
        }
    }

    private fun request(q: String, apiKey: String): Pair<Int, String> {
        // videoSyndicated=true KOYMA: Pano'da sorunsuz oynayan resmî VEVO kliplerini de eliyor (The Weeknd, 31.12.2026).
        // Gerçekten oynatılamayan klipte oynatıcı hata verir, sıradaki aday denenir.
        val url = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&videoEmbeddable=true" +
            "&maxResults=15&q=" + URLEncoder.encode(q, "UTF-8")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 10_000
            // Anahtar adrese yazılmaz: adresler hata iletilerine ve kayıtlara düşebilir.
            conn.setRequestProperty("X-Goog-Api-Key", apiKey)
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            return code to stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally {
            conn.disconnect()
        }
    }

    // ───────────── Saf bölüm (birim testli) ─────────────

    private val NOISE = Regex(
        """\s*[(\[][^)\]]*\b(feat|ft|with|remaster(ed)?|deluxe|bonus|explicit|album version|radio edit|single version)\b[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val DASH_NOISE = Regex("""\s+-\s+(\d{4}\s+)?(remaster(ed)?|radio edit|single version|album version|bonus track).*$""", RegexOption.IGNORE_CASE)

    /** "Şarkı (feat. X) - 2011 Remaster" → "Şarkı". */
    internal fun cleanTitle(title: String): String =
        title.replace(NOISE, "").replace(DASH_NOISE, "").trim().ifEmpty { title.trim() }

    /** Spotify birden çok sanatçıyı virgülle yazar; aramaya ilki yeter. */
    internal fun mainArtist(artist: String): String = artist.split(",", ";", " feat", " ft.").first().trim()

    internal fun query(title: String, artist: String): String = "${mainArtist(artist)} ${cleanTitle(title)} official video".trim()

    internal fun cacheKey(title: String, artist: String): String = "${fold(mainArtist(artist))}|${fold(cleanTitle(title))}"

    /** null: kayıt eski ya da bozuk; boş liste: klip bulunamadığı biliniyor. */
    internal fun readCache(value: String, now: Long): List<String>? {
        val at = value.substringBefore('|').toLongOrNull() ?: return null
        if (now - at !in 0..CACHE_MS) return null
        return value.substringAfter('|', "").split(',').filter { it.isNotEmpty() }
    }

    internal fun parse(json: String): List<Candidate> {
        val items = JSONObject(json).optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val o = items.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optJSONObject("id")?.optString("videoId").orEmpty()
            val s = o.optJSONObject("snippet")
            if (!isVideoId(id) || s == null || s.optString("liveBroadcastContent", "none") != "none") null
            else Candidate(id, unescape(s.optString("title")), unescape(s.optString("channelTitle")))
        }
    }

    internal fun isVideoId(id: String) = Regex("[A-Za-z0-9_-]{11}").matches(id)

    private fun unescape(s: String) = s.replace("&#39;", "'").replace("&quot;", "\"").replace("&amp;", "&")

    /** Parça adı başlıkta geçmeyen, konser/dans/cover ya da kapak resimli sonuç elenir: yanlış klip göstermektense kapak kalsın. */
    internal fun rank(list: List<Candidate>, title: String, artist: String): List<Candidate> {
        val t = words(cleanTitle(title))
        val a = words(mainArtist(artist))
        val asked = fold(title)
        return list.mapIndexedNotNull { i, c ->
            val ct = words(c.title)
            val all = ct + words(c.channel)
            if (t.isEmpty() || t.count { it in ct } * 3 < t.size * 2) return@mapIndexedNotNull null
            // "RihannaVEVO" gibi bitişik kanal adları da sanatçı sayılır.
            val joined = fold(c.channel).replace(" ", "")
            if (a.isNotEmpty() && a.none { it in all } && !joined.contains(a.joinToString(""))) return@mapIndexedNotNull null
            val f = " " + fold(c.title) + " "
            // "Sanatçı - Topic": YouTube'un kendi ürettiği, yalnızca kapak resmi gösteren ses kaydı; klip değil.
            if (f.isBlank() || fold(c.channel).endsWith(" topic")) return@mapIndexedNotNull null
            var score = -i
            val official = OFFICIAL.any { it in f }
            if (official) score += 10
            // Resmî kanal: "TheWeekndVEVO", "Queen Official", "Tarkan".
            val own = a.joinToString("")
            if (own.isNotEmpty() && joined in setOf(own, own + "vevo", own + "official", own + "resmi", own + "tv")) score += 12
            else if (joined.endsWith("vevo")) score += 4
            if (listOf("audio", "lyric", "lyrics", "sozleri", "visualizer").any { " $it " in f }) score -= 8
            for (w in NOT_CLIP) if (" $w " in f && " $w " !in " $asked ") score -= 25
            // Tarihli başlık ("23/06/2017") seyircinin konser çekimidir.
            if (DATE.containsMatchIn(c.title)) score -= 25
            if (score < MIN_SCORE) return@mapIndexedNotNull null
            c to score
        }.sortedByDescending { it.second }.map { it.first }
    }

    private val OFFICIAL = listOf(" official video ", " official music video ", " official hd video ", " official 4k video ", " resmi video ", " video klip ", " official clip ")
    private val NOT_CLIP = listOf(
        "cover", "karaoke", "reaction", "live", "canli", "remix", "tutorial", "slowed", "sped", "1 hour", "8d", "nightcore", "instrumental", "parody", "parodi",
        "choreography", "dance", "koreografi", "concert", "konser", "konseri", "festival", "tour", "rolling loud", "coachella", "behind the scenes", "teaser", "trailer",
    )
    private val DATE = Regex("""\b\d{1,2}[./-]\d{1,2}[./-]\d{2,4}\b""")
    private const val MIN_SCORE = -14

    private fun words(s: String): List<String> = fold(s).split(' ').filter { it.isNotEmpty() }

    /** Küçük harf, Türkçe ve aksanlı harfler sadeleşir, noktalama boşluk olur. */
    internal fun fold(s: String): String = java.text.Normalizer.normalize(s.lowercase(Locale.ROOT).replace('ı', 'i'), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("['’]"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    internal fun reason(json: String): String = runCatching {
        val e = JSONObject(json).getJSONObject("error")
        e.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty().ifEmpty { e.optString("status") }
    }.getOrDefault("")

    internal fun errorMessage(code: Int, reason: String): String = when {
        reason in setOf("quotaExceeded", "dailyLimitExceeded", "rateLimitExceeded", "RESOURCE_EXHAUSTED") || code == 429 ->
            "Bugünkü YouTube arama hakkı doldu."
        reason in setOf("accessNotConfigured", "SERVICE_DISABLED") -> "Bu anahtarda YouTube Data API v3 açık değil."
        reason == "keyInvalid" || reason == "badRequest" || code == 400 -> "YouTube anahtarı geçersiz."
        // Google, "AQ." ile başlayan Gemini anahtarına YouTube'da 401 "required" der.
        code == 401 -> "Bu bir YouTube anahtarı değil. YouTube anahtarı AIza ile başlar."
        code == 403 -> "YouTube anahtarı bu isteğe izin vermiyor."
        else -> "YouTube araması yanıt vermedi (HTTP $code)."
    }
}
