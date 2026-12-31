package app.pano.launcher.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.BuildConfig
import app.pano.launcher.Launch
import app.pano.launcher.R
import app.pano.launcher.media.ClipFinder
import app.pano.launcher.media.MediaHub
import app.pano.launcher.media.NowPlaying
import app.pano.launcher.vehicle.VehicleHub

/*
 * Şafak'ın müzik ekranı: zeminde çalan parçanın kapağından yumuşak bir renk (kapak yoksa temanın manzarası),
 * üstte kaynaklar, altında kapak ve büyük parça adı, en altta kart boyunca ilerleme ve düğmeler.
 */

private val Soft = Color.White.copy(alpha = 0.78f)
private val Glass = Color.White.copy(alpha = 0.12f)
private val Shade = Color(0xFF050918)

/** Android 10'da canlı bulanıklık yok: kapak 12×12'ye küçültülüp yumuşatılarak büyütülür. */
private fun softened(b: Bitmap): Bitmap? = runCatching {
    val small = Bitmap.createScaledBitmap(b, 12, 12, true)
    Bitmap.createScaledBitmap(small, 96, 96, true)
}.getOrNull()

@Composable
internal fun DawnMusic(onClose: () -> Unit) {
    val p by MediaHub.state.collectAsState()
    val clip = rememberClip(p)
    val showing = clip.videoId != null
    Box(Modifier.fillMaxSize()) {
        Backdrop(p?.art)
        Column(Modifier.fillMaxSize().padding(start = 36.dp, end = 36.dp, bottom = 30.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SourceButtons(Modifier, Alignment.CenterStart, dense = true) }
                Spacer(Modifier.width(16.dp))
                RoundIconButton(PanoIcons.Close, "Kapat", onClose, Glass, Color.White, size = 72.dp, iconSize = 24.dp)
            }
            Track(p, clip, Modifier.weight(1f).fillMaxWidth())
            // Klip oynarken ilerleme YouTube'un kendi çubuğundadır; duraklamış şarkının çubuğu yanıltırdı.
            p?.takeIf { it.radio == null && !showing }?.let { TrackProgress(it, Soft, Color.White.copy(alpha = 0.22f), Modifier.fillMaxWidth(), 20.sp) }
            Controls(p, clip, Modifier.fillMaxWidth().padding(top = 16.dp))
        }
    }
}

@Composable
private fun Backdrop(art: Bitmap?) {
    val wallpaper = rememberWallpaper()
    Crossfade(art, animationSpec = tween(600), label = "müzik-zemini", modifier = Modifier.fillMaxSize()) { a ->
        val soft = remember(a) { a?.let(::softened)?.asImageBitmap() }
        when {
            soft != null -> Image(soft, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
            wallpaper != null -> Image(wallpaper.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else -> Image(
                painterResource(R.drawable.safak_zemin), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0.4f, 0f),
            )
        }
    }
    // Kapak açık renkli olsa da beyaz yazı okunur.
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Shade.copy(alpha = 0.50f))
        drawRect(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Shade.copy(alpha = 0.72f)))
    }
}

@Composable
private fun Track(p: NowPlaying?, clip: ClipState, modifier: Modifier) {
    val context = LocalContext.current
    val src = rememberLaunchSource()
    val skin = controlSkin()
    val open = Modifier.launchSource(src).clickable(role = Role.Button, onClickLabel = "Müzik uygulamasını aç") { Launch.music(context, p?.packageName, src.anchor()) }
    BoxWithConstraints(modifier) {
        val size = minOf(maxHeight - 48.dp, maxWidth * 0.40f)
        // YouTube oynatıcının üstüne bir şey konmasına izin vermiyor: köşe yuvarlanmaz, düğmeler dışında kalır.
        val clipWidth = minOf(maxWidth * 0.68f, (maxHeight - 40.dp) * (16f / 9f))
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            val art = p?.art
            // Kapak yoksa boş kutu çizilmez; radyoda yalnızca küçük bir simge durur.
            if (clip.videoId != null) {
                ClipPlayer(clip, Modifier.width(clipWidth).aspectRatio(16f / 9f))
                Spacer(Modifier.width(36.dp))
            } else if (art != null) {
                val shape = RoundedCornerShape(24.dp)
                Image(
                    art.asImageBitmap(), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.trackSwipe().size(size).shadow(28.dp, shape).clip(shape).then(open),
                )
                Spacer(Modifier.width(40.dp))
            } else {
                Box(Modifier.size(112.dp).clip(CircleShape).background(Glass).then(open), contentAlignment = Alignment.Center) {
                    Icon(if (p?.radio != null) PanoIcons.Radio else PanoIcons.Music, null, tint = Color.White, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.width(32.dp))
            }
            // Klip yanında sütun dar: "(feat. …)" ve "Remastered" yazılmaz, ad kesilmez.
            val title = p?.displayTitle?.let { if (clip.videoId != null) ClipFinder.cleanTitle(it) else it } ?: "Müzik çalmıyor"
            val subtitle = if (p == null) "Üstten bir kaynak seç ya da oynat'a dokun" else if (p.radio != null) p.displaySubtitle + " · Canlı yayın" else p.displaySubtitle
            // Klip uyarısı çıkınca ad iki, sanatçı bir satıra iner: uyarı ilerleme çubuğuna dayanmaz.
            val tight = clip.message != null
            Column(Modifier.weight(1f)) {
            AnimatedContent(
                title to subtitle, transitionSpec = { skin.textIn.togetherWith(skin.textOut) }, label = "parça",
            ) { (t, s) ->
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        t, color = Color.White, fontSize = if (tight) 38.sp else 46.sp, lineHeight = if (tight) 46.sp else 54.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp,
                        maxLines = if (tight) 2 else 3, overflow = TextOverflow.Ellipsis,
                    )
                    if (s.isNotBlank()) Text(
                        s, color = Soft, fontSize = 26.sp, lineHeight = 34.sp, maxLines = if (tight) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            if (p != null && p.radio == null) ClipButton(clip)
            }
        }
    }
}

/** Kapak ile klip arasında geçiş. Yalnızca araç P'deyken görünür. */
@Composable
private fun ClipButton(clip: ClipState) {
    val vehicle by VehicleHub.state.collectAsState()
    if (clipAllowed(vehicle, BuildConfig.DEBUG)) Row(
        Modifier.padding(top = 26.dp).height(72.dp).clip(CircleShape).background(Glass).clickable(role = Role.Button) { clip.toggle() }.padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (clip.on) PanoIcons.Music else PanoIcons.Play, null, tint = Color.White, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            if (clip.searching) "Klip aranıyor…" else if (clip.on) "Kapak" else "Klibi oynat",
            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
    clip.message?.let { Text(it, color = Soft, fontSize = 22.sp, lineHeight = 28.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp)) }
}

@Composable
private fun Controls(p: NowPlaying?, clip: ClipState, modifier: Modifier) {
    val showing = clip.videoId != null
    val playing = if (showing) clip.playing else p?.isPlaying == true
    val context = LocalContext.current
    val unit = if (p?.radio != null) " istasyon" else ""
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(44.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (p != null) RoundIconButton(PanoIcons.Previous, "Önceki$unit", { MediaHub.previous() }, Glass, Color.White, size = 96.dp, iconSize = 42.dp)
        Box(
            Modifier.size(120.dp).clip(CircleShape).background(Color.White)
                .clickable(role = Role.Button) { if (showing) clip.playPause() else if (p != null) MediaHub.playPause() else Launch.music(context, null) }
                .semantics { contentDescription = if (playing) "Duraklat" else "Oynat" },
            contentAlignment = Alignment.Center,
        ) { Icon(if (playing) PanoIcons.Pause else PanoIcons.Play, null, tint = Color(0xFF0A1230), modifier = Modifier.size(50.dp)) }
        if (p != null) RoundIconButton(PanoIcons.Next, "Sonraki$unit", { MediaHub.next() }, Glass, Color.White, size = 96.dp, iconSize = 42.dp)
    }
}
