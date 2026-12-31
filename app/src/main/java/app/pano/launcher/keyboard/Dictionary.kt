package app.pano.launcher.keyboard

import android.content.Context
import android.util.Log
import kotlin.concurrent.thread

/** Kelime listesini ilk klavye açılışında arka planda yükler; yüklenene kadar klavye harf harf çalışır. */
internal object Dictionary {
    class Loaded(val book: WordBook, val glide: GlideDecoder)

    @Volatile var loaded: Loaded? = null
        private set
    private var loading = false

    @Synchronized fun load(context: Context) {
        if (loaded != null || loading) return
        loading = true
        val assets = context.applicationContext.assets
        thread(name = "klavye-kelimeleri", priority = Thread.MIN_PRIORITY + 2) {
            runCatching {
                val book = assets.open("klavye/kelimeler.txt").bufferedReader().use { WordBook(it) }
                loaded = Loaded(book, GlideDecoder(book))
            }.onFailure { Log.w("PanoKeyboard", "kelime listesi yüklenemedi: $it") }
            synchronized(this) { loading = false }
        }
    }
}
