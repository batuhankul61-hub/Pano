package app.pano.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.pano.launcher.BuildConfig
import app.pano.launcher.assistant.AssistantPhase
import app.pano.launcher.assistant.PanoAssistant
import app.pano.launcher.media.ClipFinder
import app.pano.launcher.media.MediaHub
import app.pano.launcher.media.NowPlaying
import app.pano.launcher.phone.CallHub
import app.pano.launcher.vehicle.Gear
import app.pano.launcher.vehicle.VehicleHub
import app.pano.launcher.vehicle.VehicleState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/*
 * Şafak'ın müzik ekranında albüm kapağının yerinde YouTube klibi. YouTube'un kendi gömülü oynatıcısı
 * (IFrame API) WebView'da çalışır: üstüne hiçbir şey çizilmez, ses kliple birlikte gelir (müzik
 * uygulaması o sırada duraklar) ve klip yalnızca ekrandayken oynar. Araç hareket ederse kapanır.
 */

/** Klip yalnızca P'de oynar. Vites okunamıyorsa oynamaz; önizleme (emülatör) yalnızca debug sürümde sayılır. */
internal fun clipAllowed(s: VehicleState, debug: Boolean): Boolean =
    (s.speedKmh ?: 0) <= 3 && (s.gear == Gear.P || debug && s.isPreview && s.gear == null)

internal class ClipState {
    /** Klip kipi açık: parça değişince yeni parçanın klibi aranır. */
    var on by mutableStateOf(false)
    var searching by mutableStateOf(false)
    var ids by mutableStateOf<List<String>>(emptyList())
    var message by mutableStateOf<String?>(null)
    var playing by mutableStateOf(false)
    var web: ClipWebView? = null

    val videoId: String? get() = ids.firstOrNull()

    fun toggle() {
        message = null
        on = !on
    }

    fun close(why: String? = null) {
        on = false
        message = why
    }

    fun playPause() = web?.command(if (playing) "pause" else "play")
}

private fun trackKey(p: NowPlaying?): Pair<String, String>? = p?.takeIf { it.radio == null }?.let { it.title to it.artist }

@Composable
internal fun rememberClip(p: NowPlaying?): ClipState {
    val clip = remember { ClipState() }
    val context = LocalContext.current
    val track = trackKey(p)

    LaunchedEffect(clip.on, track) {
        clip.ids = emptyList()
        if (!clip.on) {
            clip.searching = false
            MediaHub.resumeAfterClip()
            return@LaunchedEffect
        }
        if (track == null) return@LaunchedEffect clip.close()
        clip.searching = true
        val r = ClipFinder.find(context, track.first, track.second)
        clip.searching = false
        when (r) {
            // Klip yoksa parça normal çalar; sıradaki parçada yeniden aranır.
            ClipFinder.Result.None -> { clip.message = "Bu parçanın klibi bulunamadı"; MediaHub.resumeAfterClip() }
            is ClipFinder.Result.Failed -> clip.close(r.message)
            is ClipFinder.Result.Found -> {
                clip.message = null
                MediaHub.pauseForClip()
                clip.ids = r.ids
                // Müzik önce susar; sonra başka yerden (direksiyon, telefon) yeniden başlatılırsa klip kapanır, iki ses üst üste binmez.
                withTimeoutOrNull(5_000) { MediaHub.state.first { it?.isPlaying != true } } ?: return@LaunchedEffect
                // Sıradaki parçaya geçerken çalma durumu parça adından önce gelebilir: kısa süre beklenir (ad değişirse bu iş zaten iptal olur).
                do {
                    MediaHub.state.first { it?.isPlaying == true }
                    delay(1_500)
                } while (MediaHub.state.value?.isPlaying != true)
                clip.close()
            }
        }
    }
    LaunchedEffect(clip.on) {
        if (!clip.on) return@LaunchedEffect
        VehicleHub.state.first { !clipAllowed(it, BuildConfig.DEBUG) }
        clip.close("Klip yalnızca araç P'deyken oynar")
    }
    // Asistan konuşurken ya da telefon çalarken klip susar, bitince sürer.
    LaunchedEffect(clip.on, clip.videoId) {
        if (clip.videoId == null) return@LaunchedEffect
        var held = false
        combine(PanoAssistant.ui.map { it.phase != AssistantPhase.Idle && it.phase != AssistantPhase.Error }, CallHub.state) { a, c -> a || c != null }.collect { busy ->
            if (busy && clip.playing) { held = true; clip.web?.command("pause") }
            else if (!busy && held) { held = false; clip.web?.command("play") }
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        // Arka planda klip oynatılmaz: başka uygulama öne gelince müzik kaldığı yerden sürer.
        // Ekran durunca Compose işleri beklemeye geçer; susturma ve sürdürme burada doğrudan yapılır.
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP && clip.on) {
                clip.web?.command("pause")
                clip.web?.onPause()
                clip.close()
                MediaHub.resumeAfterClip()
            }
        }
        owner.lifecycle.addObserver(o)
        onDispose {
            owner.lifecycle.removeObserver(o)
            MediaHub.resumeAfterClip()
        }
    }
    return clip
}

/** Oynatıcı. [ClipState.videoId] değişince aynı WebView'da yeni klip açılır. */
@Composable
internal fun ClipPlayer(clip: ClipState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    val ended by rememberUpdatedState(newValue = {
        clip.playing = false
        MediaHub.next()
        // Sıradaki parça gelmezse (liste bitti) ekran bitmiş klipte takılmaz.
        val id = clip.videoId
        scope.launch {
            delay(6_000)
            if (clip.on && clip.videoId == id && !clip.playing) clip.close()
        }
        Unit
    })
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = modifier,
        factory = { c ->
            // WebView'ı olmayan ya da güncellenmekte olan cihazda kurucu hata atar.
            val web = runCatching { ClipWebView(c) }.getOrNull() ?: return@AndroidView android.view.View(c).also { clip.close("Bu cihazda video oynatıcısı açılamadı") }
            clip.web = web
            web.onEvent = { kind, value ->
                when (kind) {
                    "ready" -> ready = true
                    "state" -> {
                        clip.playing = value == 1 || value == 3
                        if (value == 0) ended()
                    }
                    "error" -> {
                        Log.w("ClipPlayer", "oynatıcı hatası $value")
                        if (clip.ids.size > 1) clip.ids = clip.ids.drop(1)
                        else clip.close(if (value == 100 || value == 101 || value == 150) "Bu klip YouTube dışında oynatılamıyor" else "Klip oynatılamadı (YouTube hatası $value)")
                    }
                }
            }
            web
        },
        update = { (it as? ClipWebView)?.open(clip.videoId) },
        onRelease = {
            (it as? ClipWebView)?.release()
            clip.web = null
            clip.playing = false
        },
    )
    LaunchedEffect(Unit) {
        delay(20_000)
        if (!ready) clip.close("YouTube oynatıcısı açılmadı (${webViewVersion()})")
    }
}

internal fun webViewVersion(): String = runCatching { WebView.getCurrentWebViewPackage()?.versionName }.getOrNull()?.let { "WebView $it" } ?: "WebView yok"

@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
internal class ClipWebView(context: Context) : WebView(context) {
    var onEvent: ((String, Int) -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private var current: String? = null

    init {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(android.graphics.Color.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        addJavascriptInterface(Bridge(), "Pano")
        webViewClient = object : WebViewClient() {
            // YouTube bağlantıları (logo, başlık) oynatıcının yerine açılmaz; dokunulduysa dışarıda açılır.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val host = request.url.host.orEmpty()
                if (request.hasGesture() && request.url.scheme == "https" && (host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be"))
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                return true
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                // Bellek azalınca sayfa süreci ölebilir; Pano onunla birlikte kapanmasın.
                onEvent?.invoke("error", -1)
                return true
            }
        }
    }

    /** Yalnızca sayı taşır: sayfadaki YouTube çerçevesi de bu köprüyü görebilir. */
    private inner class Bridge {
        @JavascriptInterface fun ready() = send("ready", 0)
        @JavascriptInterface fun state(v: Int) = send("state", v)
        @JavascriptInterface fun error(v: Int) = send("error", v)
        private fun send(kind: String, v: Int) { main.post { onEvent?.invoke(kind, v) } }
    }

    fun open(id: String?) {
        if (id == null || id == current || !ClipFinder.isVideoId(id)) return
        val first = current == null
        current = id
        // YouTube, uygulamanın kimliğini Referer'dan ister: sayfanın adresi uygulama kimliğidir.
        if (first) loadDataWithBaseURL(ORIGIN, page(id), "text/html", "utf-8", null)
        else evaluateJavascript("load('$id')", null)
    }

    fun command(name: String) = evaluateJavascript("$name()", null)

    fun release() {
        onEvent = null
        main.removeCallbacksAndMessages(null)
        stopLoading()
        loadUrl("about:blank")
        destroy()
    }

    private companion object {
        const val ORIGIN = "https://app.pano.launcher"

        fun page(id: String) = """
            <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{width:100%;height:100%;border:0}</style></head>
            <body><div id="p"></div><script>
            var player, wanted='$id', ok=false;
            function onYouTubeIframeAPIReady(){ player=new YT.Player('p',{width:'100%',height:'100%',videoId:wanted,
              playerVars:{autoplay:1,controls:1,playsinline:1,rel:0,fs:0,hl:'tr',origin:'$ORIGIN'},
              events:{onReady:function(e){ok=true;Pano.ready();if(e.target.getVideoData&&wanted!=='$id')e.target.loadVideoById(wanted);e.target.playVideo()},
                onStateChange:function(e){Pano.state(e.data)},onError:function(e){Pano.error(e.data)}}}) }
            function load(v){wanted=v;if(ok)player.loadVideoById(v)}
            function play(){if(ok)player.playVideo()} function pause(){if(ok)player.pauseVideo()}
            </script><script src="https://www.youtube.com/iframe_api"></script></body></html>
        """.trimIndent()
    }
}
