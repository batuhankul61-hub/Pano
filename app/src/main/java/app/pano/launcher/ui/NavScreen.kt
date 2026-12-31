package app.pano.launcher.ui

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.ScrollState
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.Launch
import app.pano.launcher.navigation.Lane
import app.pano.launcher.navigation.LaneTurn
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.NavSession
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.navigation.RouteEngine
import app.pano.launcher.navigation.ChargerSearch
import app.pano.launcher.navigation.SavedPlaces
import app.pano.launcher.navigation.Shortcut
import app.pano.launcher.navigation.formatDistance
import app.pano.launcher.navigation.formatDuration
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.combinedClickable
import app.pano.launcher.media.MediaHub
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.linkColor
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Bütün temaların ortak parçaları: "Nereye?" ekranı, dönüş kartı, şeritler, hız sınırı levhası ve müzik kartı.

private val tr: Locale = Locale.forLanguageTag("tr-TR")

/** Cam arayüzün renkleri. Duvar kağıdı renkli olduğu için Pano'nun düz renklerinden ayrı tutuluyor. */
private data class GlassColors(
    val dark: Boolean,
    val text: Color,
    val secondary: Color,
    val tertiary: Color,
    val fill: Color,        // cam panel zemini
    val sheen: Color,       // panelin üst kısmındaki hafif parlama
    val edgeTop: Color,     // ışık alan üst kenar
    val edgeBottom: Color,
    val chip: Color,        // panel içindeki buton zemini
    val overMap: Color,     // harita üstündeki paneller (daha opak, okunurluk için)
)

private val DarkGlass = GlassColors(
    dark = true,
    text = Color.White,
    secondary = Color.White.copy(alpha = 0.62f),
    tertiary = Color.White.copy(alpha = 0.36f),
    fill = Color.White.copy(alpha = 0.075f),
    sheen = Color.White.copy(alpha = 0.07f),
    edgeTop = Color.White.copy(alpha = 0.30f),
    edgeBottom = Color.White.copy(alpha = 0.05f),
    chip = Color.White.copy(alpha = 0.12f),
    overMap = Color(0xC2141418),
)

private val LightGlass = GlassColors(
    dark = false,
    text = Color(0xFF0B0B0C),
    secondary = Color.Black.copy(alpha = 0.55f),
    tertiary = Color.Black.copy(alpha = 0.30f),
    fill = Color.White.copy(alpha = 0.58f),
    sheen = Color.White.copy(alpha = 0.45f),
    edgeTop = Color.White.copy(alpha = 0.95f),
    edgeBottom = Color.White.copy(alpha = 0.30f),
    chip = Color.Black.copy(alpha = 0.06f),
    overMap = Color(0xE6FFFFFF),
)

@Composable
private fun glass(): GlassColors = if (LocalPano.current.isDark) DarkGlass else LightGlass

/** Liquid Glass benzeri panel: yarı saydam zemin, üstte parlama, ışık alan ince kenar. */
private fun Modifier.glass(c: GlassColors, shape: Shape = RoundedCornerShape(32.dp)): Modifier =
    this.clip(shape)
        .background(c.fill)
        .background(Brush.verticalGradient(listOf(c.sheen, Color.Transparent)))
        .border(1.dp, Brush.verticalGradient(listOf(c.edgeTop, c.edgeBottom)), shape)

// ───────────────────────── Animasyon ─────────────────────────

/** Animasyonlar sürüşte dikkat dağıtmasın diye kısa tutulur. */
private const val MotionMs = 260

/**
 * Basınca hafifçe küçülen dokunma hissi (iOS / CarPlay gibi). Dokunmayı yalnızca izler, tüketmez;
 * bu yüzden içindeki herhangi bir tıklanabilir öğeyle (RoundIconButton dahil) birlikte çalışır.
 * Zincirin başına (boyut ve kırpmadan önce) koy ki bütün karo birlikte küçülsün.
 */
private fun Modifier.pressScale(pressed: Float = 0.95f): Modifier = composed {
    var down by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (down) pressed else 1f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "basma",
    )
    this.graphicsLayer { scaleX = scale; scaleY = scale }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                down = true
                waitForUpOrCancellation()
                down = false
            }
        }
}

@Composable
private fun rememberClock(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(1_000)
    }
}

// ───────────────────────── Sol uygulama çubuğu ─────────────────────────

// ───────────────────────── Ana pano ─────────────────────────

@Composable
internal fun ManeuverCard(
    distance: String?,
    title: String,
    eta: String?,
    modifier: Modifier,
    bitmap: android.graphics.Bitmap? = null,
    vector: ImageVector? = null,
    /** Yaklaşılan kavşağın şeritleri; null ya da boşsa hiçbir şey çizilmez. */
    lanes: List<Lane>? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.pressScale(0.97f).shadow(16.dp, shape).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF2DBE60), Color(0xFF1E9E4C))))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (bitmap != null) {
                Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(52.dp))
            } else {
                Icon(vector ?: PanoIcons.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(52.dp))
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                if (distance != null) {
                    Text(distance, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, lineHeight = 32.sp)
                }
                Text(
                    title, color = Color.White.copy(alpha = 0.92f),
                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (eta != null) {
            Text(
                eta, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (!lanes.isNullOrEmpty()) LaneStrip(lanes, Modifier.padding(top = 12.dp))
    }
}

/** Şerit okları: kullanılacak şeritler beyaz, diğerleri soluk; aralarında ince ayraç. */
@Composable
internal fun LaneStrip(lanes: List<Lane>, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lanes.forEachIndexed { i, lane ->
            if (i > 0) Box(Modifier.width(1.dp).height(28.dp).background(Color.White.copy(alpha = 0.25f)))
            Icon(
                laneIcon(lane.turn), contentDescription = null,
                tint = if (lane.active) Color.White else Color.White.copy(alpha = 0.3f),
                modifier = Modifier.padding(horizontal = 6.dp).size(34.dp),
            )
        }
    }
}

private fun laneIcon(turn: LaneTurn): ImageVector = when (turn) {
    LaneTurn.Straight -> PanoIcons.Straight
    LaneTurn.SlightRight -> PanoIcons.SlightRight
    LaneTurn.Right, LaneTurn.SharpRight -> PanoIcons.TurnRight
    LaneTurn.SlightLeft -> PanoIcons.SlightLeft
    LaneTurn.Left, LaneTurn.SharpLeft -> PanoIcons.TurnLeft
    LaneTurn.UTurn -> PanoIcons.UTurn
}

/** Yönlendirme sürerken aracın bulunduğu kesimin hız sınırı (km/sa); bilinmiyorsa null. */
@Composable
internal fun navSpeedLimit(): Int? {
    val s by PanoNav.state.collectAsState()
    return s?.takeIf { it.phase == NavPhase.Active }?.progress?.speedLimitKmh
}

/** Hız sınırı levhası: beyaz zemin, kırmızı kenar, siyah sayı. */
@Composable
internal fun SpeedLimitSign(kmh: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color.White)
            .border(size * 0.11f, Color(0xFFE0262B), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            kmh.toString(), color = Color.Black, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp,
            fontSize = with(LocalDensity.current) { (size * if (kmh >= 100) 0.34f else 0.42f).toSp() },
            lineHeight = with(LocalDensity.current) { (size * 0.5f).toSp() },
        )
    }
}

/** Valhalla manevra türüne göre ok. */
internal fun maneuverIcon(type: Int): ImageVector = when (type) {
    4, 5, 6 -> PanoIcons.Flag
    9, 18, 20, 23, 37 -> PanoIcons.SlightRight
    10, 11 -> PanoIcons.TurnRight
    12, 13 -> PanoIcons.UTurn
    14, 15 -> PanoIcons.TurnLeft
    16, 19, 21, 24, 38 -> PanoIcons.SlightLeft
    26, 27 -> PanoIcons.Roundabout
    else -> PanoIcons.Straight
}

/** "15:42" biçiminde varış saati. */
private fun arrivalClock(remainingS: Double): String =
    SimpleDateFormat("HH:mm", tr).format(Date(System.currentTimeMillis() + (remainingS * 1000).toLong()))

/** Yönlendirme sırasında haritanın altında: varış saati, kalan süre/mesafe ve "Bitir". */
@Composable
internal fun NavBottomBar(session: NavSession, modifier: Modifier) {
    val c = glass()
    val route = session.route ?: return
    val remainingS = session.progress?.remainingS ?: route.timeS
    val remainingM = session.progress?.remainingM ?: route.lengthM
    Row(
        modifier.height(72.dp).clip(RoundedCornerShape(24.dp)).background(c.overMap).padding(start = 22.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(arrivalClock(remainingS), color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
            Text(
                "${formatDuration(remainingS)} · ${formatDistance(remainingM)}", color = c.secondary,
                fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            )
        }
        Box(
            Modifier.pressScale().height(56.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFFFF453A))
                .clickable(role = Role.Button) { PanoNav.stop() }.padding(horizontal = 26.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Bitir", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Sağ ekrandaki "Nereye?": üstte arama kutusu, altında Ev / İş / Şarj kısayolları; yazarken sonuçlar,
 * boşken son gidilenler. Bir yer seçilince rota önizlemesi (süre, mesafe, varış) ve "Başlat".
 * Yönlendirme sürerken hedef özeti, sıradaki manevralar ve "Navigasyonu bitir".
 */
@Composable
internal fun NavScreen(modifier: Modifier, onClose: () -> Unit) {
    val c = glass()
    val context = LocalContext.current
    LaunchedEffect(Unit) { PanoNav.init(context); SavedPlaces.init(context) }
    val session by PanoNav.state.collectAsState()
    val recents by PanoNav.recents.collectAsState()
    val saved by SavedPlaces.places.collectAsState()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<app.pano.launcher.navigation.Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    // Arama sunucusu yanıt vermiyor; klavyedeki Ara yedek sunucuya sorar.
    var searchDown by remember { mutableStateOf(false) }
    var askedServer by remember { mutableStateOf(false) }
    var submits by remember { mutableIntStateOf(0) }
    var handledSubmits by remember { mutableIntStateOf(0) }
    // Önizleme ya da yönlendirme varken arama kutusuna yazılırsa yeniden arama moduna geçilir.
    var forceSearch by remember { mutableStateOf(false) }
    val here = remember { PanoNav.bestLastKnown(context) ?: PanoNav.lastLocation }
    // Seçilen yer bu kısayola kaydedilecek ("Ev ekle" / "Değiştir").
    var pickFor by remember { mutableStateOf<Shortcut?>(null) }
    // Uzun basılan kısayol: "Değiştir / Kaldır" gösterilir.
    var menuFor by remember { mutableStateOf<Shortcut?>(null) }
    // Şarj istasyonu listesi: chargers null = yükleniyor.
    var charging by remember { mutableStateOf(AppSheet.takeNavCharging()) }
    var chargers by remember { mutableStateOf<List<app.pano.launcher.navigation.Place>?>(null) }
    var chargeError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query, submits) {
        val submitted = submits != handledSubmits
        handledSubmits = submits
        if (query.trim().length < 2) { results = emptyList(); searching = false; searchDown = false; return@LaunchedEffect }
        searching = true
        if (!submitted) kotlinx.coroutines.delay(500) // yazarken her harfte istek atılmasın
        val origin = PanoNav.searchOrigin(context)
        val found = RouteEngine.search(query, origin?.first, origin?.second, submitted)
        results = found.places
        searchDown = found.down
        askedServer = submitted
        searching = false
    }

    LaunchedEffect(charging) {
        if (!charging) return@LaunchedEffect
        chargers = null
        chargeError = null
        val loc = PanoNav.bestLastKnown(context) ?: PanoNav.lastLocation ?: here
        if (loc == null) {
            chargeError = "Konum bilinmiyor; yakındaki istasyonlar aranamadı"
            chargers = emptyList()
            return@LaunchedEffect
        }
        val found = ChargerSearch.near(loc.latitude, loc.longitude)
        if (found == null) chargeError = "Şarj istasyonları alınamadı; bağlantıyı kontrol et"
        chargers = found ?: emptyList()
    }

    fun choose(place: app.pano.launcher.navigation.Place) {
        val target = pickFor
        query = ""
        if (target != null) {
            SavedPlaces.set(target, place)
            pickFor = null
            return
        }
        charging = false
        forceSearch = false
        PanoNav.preview(context, place)
    }

    val s = session
    Column(modifier) {
        if (s == null || forceSearch || query.isNotEmpty() || pickFor != null) {
            SearchField(
                query,
                onChange = { query = it; forceSearch = true; menuFor = null; if (pickFor == null) charging = false },
                autoFocus = (s == null && !charging) || pickFor != null,
                onSearch = { submits++ },
            )
            val typing = query.trim().length >= 2
            val pick = pickFor
            val showChargers = charging && pick == null && !typing
            when {
                pick != null -> ModeBar("${pick.label} olarak kaydedilecek yeri seç") { pickFor = null; query = "" }
                showChargers -> ModeBar("Yakındaki şarj istasyonları") { charging = false }
                !typing -> {
                    val menu = menuFor
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (menu != null) {
                            NavButton("${menu.label}: Değiştir", c.chip, c.text, Modifier.weight(1f)) { menuFor = null; pickFor = menu }
                            NavButton("Kaldır", Color(0xFFFF453A), Color.White) { SavedPlaces.remove(menu); menuFor = null }
                            NavButton("Vazgeç", c.chip, c.text) { menuFor = null }
                        } else {
                            Shortcut.entries.forEach { sc ->
                                val place = saved[sc]
                                ShortcutButton(
                                    icon = if (sc == Shortcut.Home) PanoIcons.Home else PanoIcons.Work,
                                    title = if (place != null) sc.label else "${sc.label} ekle",
                                    subtitle = place?.name,
                                    modifier = Modifier.weight(1f),
                                    onLongClick = if (place != null) ({ menuFor = sc }) else null,
                                ) {
                                    if (place != null) choose(place) else { pickFor = sc; query = "" }
                                }
                            }
                            ShortcutButton(PanoIcons.Bolt, "Şarj", "Yakındakiler", Modifier.weight(1f), onLongClick = null) { charging = true }
                        }
                    }
                }
            }
            val list = when {
                typing -> results
                showChargers -> chargers ?: emptyList()
                else -> recents
            }
            Text(
                when {
                    typing && searching -> "Aranıyor…"
                    typing && searchDown && askedServer -> "Arama sunucuları yanıt vermiyor; biraz sonra tekrar dene"
                    typing && searchDown -> "Yerin tam adını yazıp klavyede Ara'ya bas"
                    typing && results.isEmpty() -> "Sonuç bulunamadı"
                    typing -> "Sonuçlar"
                    showChargers && chargers == null -> "Aranıyor…"
                    showChargers && chargeError != null -> chargeError ?: ""
                    showChargers && list.isEmpty() -> "Yakında şarj istasyonu bulunamadı"
                    showChargers -> "En yakından uzağa · OpenStreetMap verisi"
                    recents.isEmpty() -> "Adres, yer ya da işletme adı yaz"
                    else -> "Son gidilenler"
                },
                color = c.secondary, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
                modifier = Modifier.padding(start = 8.dp, top = 18.dp, bottom = 6.dp),
            )
            val icon = when {
                typing -> PanoIcons.Pin
                showChargers -> PanoIcons.Bolt
                else -> PanoIcons.Clock
            }
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(list.size) { i ->
                    val place = list[i]
                    PlaceRow(place, here, icon) { choose(place) }
                }
            }
        } else {
            RouteSummary(s, onSearch = { forceSearch = true }, onStarted = onClose)
        }
    }
}

/** Kısayol / kategori düğmesi: büyük, ikonlu; kayıtlıysa altında yerin adı. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ShortcutButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String?,
    modifier: Modifier,
    onLongClick: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val c = glass()
    Row(
        modifier.pressScale().height(80.dp).clip(RoundedCornerShape(24.dp)).background(c.chip)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = linkColor(), modifier = Modifier.size(28.dp))
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = c.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, color = c.secondary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Arama kutusunun altında süren modu (kısayol kaydetme, şarj listesi) ve çıkış düğmesini gösterir. */
@Composable
private fun ModeBar(text: String, onCancel: () -> Unit) {
    val c = glass()
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, color = c.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
        NavButton("Vazgeç", c.chip, c.text, onClick = onCancel)
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, autoFocus: Boolean, onSearch: () -> Unit) {
    val c = glass()
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { focus.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(32.dp)).background(c.chip).padding(start = 22.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PanoIcons.Search, contentDescription = null, tint = c.secondary, modifier = Modifier.size(24.dp))
        Box(Modifier.weight(1f).padding(start = 14.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text("Nereye gidiyoruz?", color = c.secondary, fontSize = 21.sp, fontWeight = FontWeight.Medium)
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 21.sp * LocalTextScale.current, fontWeight = FontWeight.Medium),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(linkColor()),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) {
            RoundIconButton(PanoIcons.Close, "Temizle", { onChange("") }, Color.Transparent, c.secondary, size = 56.dp, iconSize = 20.dp)
        }
    }
}

@Composable
private fun PlaceRow(place: app.pano.launcher.navigation.Place, here: android.location.Location?, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val c = glass()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(c.chip), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = c.text, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(place.name, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (place.detail.isNotBlank()) {
                Text(place.detail, color = c.secondary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (here != null) {
            val d = app.pano.launcher.navigation.distanceM(here.latitude, here.longitude, place.lat, place.lon)
            Text(formatDistance(d), color = c.secondary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/** Rota önizlemesi ya da süren yönlendirmenin özeti. */
@Composable
private fun RouteSummary(s: NavSession, onSearch: () -> Unit, onStarted: () -> Unit) {
    val c = glass()
    val context = LocalContext.current
    val route = s.route
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Text(s.destination.name, color = c.text, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 36.sp)
        if (s.destination.detail.isNotBlank()) {
            Text(s.destination.detail, color = c.secondary, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(22.dp))
        when {
            s.loading -> Text("Rota hesaplanıyor…", color = c.secondary, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            s.error != null -> Text(s.error, color = Color(0xFFFF6961), fontSize = 18.sp, fontWeight = FontWeight.Medium)
            route != null -> {
                val remainingS = s.progress?.remainingS ?: route.timeS
                val remainingM = s.progress?.remainingM ?: route.lengthM
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatDuration(remainingS), color = Accent.Green, fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 42.sp)
                    Text(
                        "${formatDistance(remainingM)} · varış ${arrivalClock(remainingS)}", color = c.secondary, fontSize = 19.sp,
                        fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 14.dp, bottom = 5.dp),
                    )
                }
                if (s.phase != NavPhase.Preview) {
                    // Sıradaki birkaç manevra.
                    val from = s.progress?.nextIndex ?: 0
                    Column(Modifier.padding(top = 16.dp)) {
                        route.maneuvers.drop(from).take(4).forEach { m ->
                            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(maneuverIcon(m.type), contentDescription = null, tint = c.text, modifier = Modifier.size(28.dp))
                                Text(m.instruction, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp))
                            }
                        }
                    }
                    // Araçta ses motoru yoksa sessizliğin sebebi açıkça yazılır.
                    val voice by PanoNav.voice.collectAsState()
                    if (voice == false) {
                        Text(
                            "Sesli yönlendirme yok: araçta Türkçe ses motoru kurulu değil",
                            color = c.secondary, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        val main: @Composable RowScope.() -> Unit = {
            if (s.phase == NavPhase.Preview) {
                NavButton("Başlat", Accent.Green, Color.White, Modifier.weight(1f), enabled = route != null) {
                    PanoNav.start(context)
                    onStarted()
                }
                if (s.error != null) {
                    NavButton("Tekrar dene", c.chip, c.text) { PanoNav.preview(context, s.destination) }
                }
            } else {
                NavButton("Navigasyonu bitir", Color(0xFFFF453A), Color.White, Modifier.weight(1f)) { PanoNav.stop() }
            }
        }
        val openInMaps = {
            val d = s.destination
            Launch.intent(
                context,
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("geo:${d.lat},${d.lon}?q=${d.lat},${d.lon}(${android.net.Uri.encode(d.name)})")),
            )
        }
        if (LocalPano.current.clear) {
            // Büyük yazıda üç düğme yan yana sığmıyor, "Başlat" eziliyordu: asıl düğme kendi satırında.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), content = main)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NavButton("Başka yer", c.chip, c.text, Modifier.weight(1f), onClick = onSearch)
                NavButton("Haritalar'da aç", c.chip, c.text, Modifier.weight(1.25f)) { openInMaps() }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                main()
                NavButton("Başka yer", c.chip, c.text, onClick = onSearch)
                NavButton("Haritalar'da aç", c.chip, c.text) { openInMaps() }
            }
        }
        if (s.phase == NavPhase.Preview) {
            Text(
                "Vazgeç", color = c.secondary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).clickable { PanoNav.stop() }.padding(horizontal = 12.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun NavButton(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.pressScale().height(72.dp).clip(RoundedCornerShape(36.dp)).background(if (enabled) bg else bg.copy(alpha = 0.35f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** "3:07" biçiminde süre. */
private fun duration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** İlerleme çubuğu (uygulama destekliyorsa sürüklenir) ve süreler; radyoda "Canlı yayın". */
@Composable
internal fun TrackProgress(p: app.pano.launcher.media.NowPlaying, softColor: Color, trackColor: Color, modifier: Modifier, timeSize: androidx.compose.ui.unit.TextUnit = 15.sp) {
    val skin = controlSkin()
    val now by rememberClock()
    Column(modifier) {
        if (p.radio != null) {
            // Radyo canlı yayın: ilerleme ve süre yok.
            Text(
                "● Canlı yayın", color = Color(0xFFFF453A), fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                
            )
        } else {
            val position = now.let {
                if (p.isPlaying && p.positionUpdatedAt > 0) {
                    p.positionMs + ((SystemClock.elapsedRealtime() - p.positionUpdatedAt) * p.speed).toLong()
                } else p.positionMs
            }.coerceIn(0L, if (p.durationMs > 0) p.durationMs else Long.MAX_VALUE)
            // Sürüklerken çubuk parmağı izler; bırakınca tek seek komutu gider.
            var dragFraction by remember { mutableStateOf<Float?>(null) }
            val seekable = p.durationMs > 0 && MediaHub.canSeek()
            val progress = dragFraction ?: if (p.durationMs > 0) position.toFloat() / p.durationMs else 0f
            Box(
                Modifier.fillMaxWidth().height(40.dp)
                    .then(
                        if (seekable) Modifier.pointerInput(p.durationMs) {
                            fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                dragFraction = at(down.position.x)
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull() ?: break
                                    if (!ch.pressed) break
                                    ch.consume()
                                    dragFraction = at(ch.position.x)
                                }
                                dragFraction?.let { MediaHub.seekTo((it * p.durationMs).toLong()) }
                                dragFraction = null
                            }
                        } else Modifier,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                val h by animateDpAsState(if (dragFraction != null) 12.dp else 7.dp, tween(MotionMs / 2), label = "ilerleme-kalınlık")
                Box(Modifier.fillMaxWidth().height(h).clip(skin.track).background(trackColor)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(skin.track).background(skin.trackFill))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                val shownPos = dragFraction?.let { (it * p.durationMs).toLong() } ?: position
                Text(duration(shownPos), color = softColor, fontSize = timeSize, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (p.durationMs > 0) {
                    Text("-" + duration(p.durationMs - shownPos), color = softColor, fontSize = timeSize, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/**
 * Sağ ekrandaki büyük müzik ekranı: solda kapak, sağda başlık / sanatçı / kaynak uygulama,
 * ilerleme çubuğu (uygulama destekliyorsa sürüklenebilir) ve büyük kontroller.
 * Kapağa dokununca kaynak uygulama tam ekran açılır. Düzen her temada aynı; köşe, renk ve geçişler
 * temadan ([controlSkin]).
 */
@Composable
internal fun NowPlayingScreen(modifier: Modifier) {
    val c = glass()
    val skin = controlSkin()
    val pano = LocalPano.current
    // Kendi rengi olan temada yazı da onun tonunda; camlı düzenlerde camın yazı rengi.
    val textColor = if (pano.accent != null) pano.text else c.text
    val softColor = if (pano.accent != null) pano.secondary else c.secondary
    val context = LocalContext.current
    val playing by MediaHub.state.collectAsState()
    val p = playing
    val appName = remember(p?.packageName) {
        p?.packageName?.let { pkg ->
            runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrNull()
        }
    }

    BoxWithConstraints(modifier) {
        val art = minOf(maxHeight, maxWidth * 0.46f)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            val artSrc = rememberLaunchSource()
            // Kapak sağa/sola kaydırılınca önceki/sonraki parça (ilerleme çubuğu kendi sürüklemesini korur).
            Box(
                Modifier.trackSwipe(p != null).pressScale(0.97f).size(art).launchSource(artSrc).shadow(24.dp, skin.art).clip(skin.art)
                    .background(skin.artEmpty).then(skin.artEdge?.let { Modifier.border(it, skin.art) } ?: Modifier)
                    .clickable(role = Role.Button, onClickLabel = "Müzik uygulamasını aç") { Launch.music(context, p?.packageName, artSrc.anchor()) },
                contentAlignment = Alignment.Center,
            ) {
                val bmp = p?.art
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(if (p?.radio != null) PanoIcons.Radio else PanoIcons.Music, contentDescription = null, tint = Color.White, modifier = Modifier.size(art * 0.3f))
                }
            }

            Column(Modifier.weight(1f).padding(start = 40.dp)) {
                Text(
                    (if (p?.radio != null) "RADYO" else appName ?: if (p?.isPlaying == true) "ŞİMDİ ÇALIYOR" else "MÜZİK").uppercase(tr),
                    color = pano.accent ?: c.secondary, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, maxLines = 1,
                )
                val title = p?.displayTitle ?: "Müzik çalmıyor"
                val subtitle = p?.displaySubtitle?.ifBlank { null } ?: if (p == null) "Kapağa dokunup müzik uygulamasını aç" else ""
                AnimatedContent(
                    title to subtitle, transitionSpec = { skin.textIn.togetherWith(skin.textOut) }, label = "parça",
                ) { (shownTitle, shownSubtitle) -> Column(Modifier.fillMaxWidth()) {
                Text(
                    shownTitle, color = textColor, fontSize = 38.sp, fontWeight = FontWeight.Bold, lineHeight = 44.sp,
                    letterSpacing = (-0.6).sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    shownSubtitle,
                    color = softColor, fontSize = 22.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
                } }

                if (p != null) TrackProgress(p, softColor, c.chip, Modifier.padding(top = 36.dp).fillMaxWidth())

                Row(
                    Modifier.fillMaxWidth().padding(top = 28.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val enabled = p != null
                    val tint = if (enabled) textColor else c.tertiary
                    val unit = if (p?.radio != null) " istasyon" else ""
                    RoundIconButton(PanoIcons.Previous, "Önceki$unit", { MediaHub.previous() }, Color.Transparent, tint, size = 88.dp, iconSize = 40.dp)
                    val playLabel = if (p?.isPlaying == true) "Duraklat" else "Oynat"
                    Box(
                        Modifier.size(108.dp).clip(skin.play).background(skin.playFill).then(skin.playEdge?.let { Modifier.border(it, skin.play) } ?: Modifier)
                            .clickable(role = Role.Button) { if (enabled) MediaHub.playPause() else Launch.music(context, null) }
                            .semantics { contentDescription = playLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (p?.isPlaying == true) PanoIcons.Pause else PanoIcons.Play, contentDescription = null, tint = skin.playInk, modifier = Modifier.size(46.dp))
                    }
                    RoundIconButton(PanoIcons.Next, "Sonraki$unit", { MediaHub.next() }, Color.Transparent, tint, size = 88.dp, iconSize = 40.dp)
                }

                // Kaynak tuşları (Spotify / Radyo / …): uygulamaya girmeden kaynağa geç.
                SourceButtons(Modifier.padding(top = 24.dp).fillMaxWidth())
            }
        }
    }
}

/**
 * Müzik kaynakları için büyük tuşlar: Spotify, Radyo, Bluetooth… Çalan kaynak dolu renkte; dokununca
 * o kaynak kaldığı yerden çalar, diğeri durur ([MediaHub.switchTo]). Kapalı uygulama açılıp çalınır.
 */
@Composable
internal fun SourceButtons(modifier: Modifier, align: Alignment = Alignment.Center, dense: Boolean = false) {
    val c = glass()
    val skin = controlSkin()
    val context = LocalContext.current
    val version by MediaHub.sourcesVersion.collectAsState()
    val playing by MediaHub.state.collectAsState()
    val sources = remember(version, playing?.packageName, playing?.radio != null, playing?.isPlaying) { MediaHub.sources(context) }
    if (sources.isEmpty()) return
    // Çok kaynak olunca (son uygulamalar + Medya + Radyo) taşmasın diye yatay kaydırılır; azsa ortalanır.
    Box(modifier, contentAlignment = align) {
        val scroll = rememberScrollState()
        Row(Modifier.scrollFade(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            sources.forEach { s ->
                val on = s.current
                Row(
                    Modifier.height(64.dp).clip(skin.source).background(if (on) skin.onFill else skin.keyFill)
                        .then((if (on) skin.onEdge else skin.keyEdge)?.let { Modifier.border(it, skin.source) } ?: Modifier)
                        .clickable(role = Role.Button, onClickLabel = "${s.label} çal") { MediaHub.switchTo(context, s) }
                        .padding(horizontal = if (dense) 24.dp else 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val fg = if (on) skin.onInk else c.text
                    // Dar satırda her düğmede aynı olan nota simgesi çizilmez: adlar sığar, kesilmez.
                    if (!dense || s.radio) Icon(if (s.radio) PanoIcons.Radio else PanoIcons.Music, contentDescription = null, tint = fg, modifier = Modifier.size(26.dp))
                    Text(s.label, color = fg, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = if (!dense || s.radio) 10.dp else 0.dp))
                }
            }
        }
    }
}

/** Yana kayan satırın devamı olan kenarı solar: düğme bıçak gibi kesilmiş görünmez. */
private fun Modifier.scrollFade(scroll: ScrollState): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val w = minOf(72.dp.toPx(), size.width / 4)
    if (scroll.canScrollBackward) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = w), blendMode = BlendMode.DstIn)
    if (scroll.canScrollForward) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - w, endX = size.width), blendMode = BlendMode.DstIn)
}

