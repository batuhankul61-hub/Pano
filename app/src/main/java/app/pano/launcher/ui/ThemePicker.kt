package app.pano.launcher.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.pano.launcher.R
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.Settings
import app.pano.launcher.settings.ThemeMode
import app.pano.launcher.settings.ThemeTextSize
import app.pano.launcher.settings.VisualTheme
import app.pano.launcher.ui.theme.Corner
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.ui.theme.corner
import app.pano.launcher.ui.theme.onActiveColor
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Temanın kartındaki görüntü: Pano'nun o temadaki gerçek ekranı (emülatörden, 640×360). */
@DrawableRes
private fun preview(theme: VisualTheme): Int = when (theme) {
    VisualTheme.Ufuk -> R.drawable.theme_ufuk
    VisualTheme.Horizon -> R.drawable.theme_horizon
    VisualTheme.Panorama -> R.drawable.theme_panorama
    VisualTheme.HyperX -> R.drawable.theme_hyperx
    VisualTheme.Alloy -> R.drawable.theme_alloy
    VisualTheme.Titan -> R.drawable.theme_titan
    VisualTheme.Cift -> R.drawable.theme_cift
    VisualTheme.Clear -> R.drawable.theme_clear
    VisualTheme.CarPlay -> R.drawable.theme_carplay
    VisualTheme.Classic -> R.drawable.theme_classic
}

/** Panoramik'in kartı: iki kenarı hafif eğik. */
private val PanoramaCardShape = GenericShape { s, _ ->
    val d = s.height * 0.12f
    moveTo(d, 0f); lineTo(s.width, 0f); lineTo(s.width - d, s.height); lineTo(0f, s.height); close()
}

/** Kartların altındaki sabit satırlar: ad, durum/düğme, sayfa çizgileri, gündüz/gece, yazı boyutu. */
private val BelowCards = 312.dp

/** Yandaki kartların boyu ve parlaklığı (ortadakine göre). */
private val PageGap = 20.dp
private const val SideScale = 0.76f
private const val SideAlpha = 0.5f

/**
 * Tema seçici: ortada temanın büyük ekran görüntüsü, yanlarda komşuları. Kaydırmak yalnızca gezdirir;
 * ortadaki karta ya da "Bu temayı kullan"a dokununca tema değişir. Yandaki karta dokunmak onu ortaya getirir.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThemePicker(modifier: Modifier = Modifier) {
    val c = LocalPano.current
    val style = LocalStyle.current
    val themes = VisualTheme.entries
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = style.look.ordinal) { themes.size }
    val shape: Shape = when {
        c.panorama -> PanoramaCardShape
        c.hyper -> HyperPanelShape
        c.alloy -> AlloyPanelShape
        else -> corner(Corner.Tile, 28.dp)
    }

    /** Ortadan uzaklık: 0 = ortada, ±1 = yanda. */
    fun away(page: Int): Float = ((page - pager.currentPage) - pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
    fun use(theme: VisualTheme) = Settings.update { it.copy(look = theme) }

    BoxWithConstraints(modifier) {
        val cardW: Dp = min(maxWidth * 0.76f, (maxHeight - BelowCards).coerceAtLeast(200.dp) * (16f / 9f))
        val cardH = cardW * (9f / 16f)
        val side = (maxWidth - cardW) / 2
        // Yandaki kartın görünen kısmı. Ad oraya ortalanır; sığmayacak kadar darsa (HyperX, dikey) gizlenir.
        val sideVisible = side - PageGap
        val sideNameShift = ((cardW * SideScale - sideVisible) / 2).coerceAtLeast(0.dp) / SideScale
        val sideName = sideVisible >= 130.dp

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                state = pager,
                pageSize = PageSize.Fixed(cardW),
                contentPadding = PaddingValues(horizontal = side),
                pageSpacing = PageGap,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val theme = themes[page]
                val current = theme == style.look
                Column(
                    Modifier.width(cardW).graphicsLayer {
                        // Küçülen kart ortadakine doğru çekilir.
                        val away = away(page)
                        val scale = 1f - (1f - SideScale) * abs(away)
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - (1f - SideAlpha) * abs(away)
                        translationX = -away * size.width * (1f - SideScale) / 2f
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painterResource(preview(theme)), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(cardW).height(cardH).clip(shape)
                            .border(if (current) 4.dp else 2.dp, if (current) activeColor() else c.hairline, shape)
                            .clickable(role = Role.RadioButton) {
                                if (page == pager.currentPage) use(theme) else scope.launch { pager.animateScrollToPage(page) }
                            }
                            .semantics {
                                contentDescription = "Tema: ${theme.label}"
                                selected = current
                            },
                    )
                    Text(
                        theme.label, color = c.text, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.padding(top = 10.dp).graphicsLayer {
                            val away = away(page)
                            translationX = -away * sideNameShift.toPx()
                            if (!sideName) alpha = 1f - abs(away)
                        },
                    )
                }
            }

            val focused = themes[pager.currentPage]
            Box(Modifier.padding(top = 6.dp).height(60.dp), contentAlignment = Alignment.Center) {
                if (focused == style.look) {
                    Text("Kullanılıyor", color = activeColor(), fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    Box(
                        Modifier.height(60.dp).clip(corner(Corner.Control, 30.dp)).background(activeColor())
                            .clickable(role = Role.Button) { use(focused) }.padding(horizontal = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Bu temayı kullan", color = onActiveColor(), fontSize = 19.sp, fontWeight = FontWeight.Bold) }
                }
            }

            Row(Modifier.padding(top = 12.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val dot: Shape = if (c.panorama || c.hyper) SlantShape else RoundedCornerShape(4.dp)
                themes.forEachIndexed { i, _ ->
                    val on = i == pager.currentPage
                    Spacer(Modifier.width(if (on) 46.dp else 26.dp).height(8.dp).background(if (on) activeColor() else c.tertiary.copy(alpha = 0.45f), dot))
                }
            }

            Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
            if (style.look == VisualTheme.Cift) WallpaperRow()
            Row(Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Gündüz / Gece", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Box(Modifier.weight(1f).padding(start = 16.dp), contentAlignment = Alignment.CenterEnd) {
                    if (style.look.nightOnly) {
                        Text("Bu tema hep gece renklerinde", color = c.secondary, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    } else {
                        Segmented(ThemeMode.entries.map { it.label }, style.theme.ordinal, { i ->
                            Settings.update { it.copy(theme = ThemeMode.entries[i]) }
                        }, Modifier.width(400.dp))
                    }
                }
            }
            // Seçili temanın yazı boyutu; orta ekranla birlikte sürücü göstergesine de gider.
            Row(Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Yazı boyutu", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Box(Modifier.weight(1f).padding(start = 16.dp), contentAlignment = Alignment.CenterEnd) {
                    Segmented(ThemeTextSize.entries.filter { it <= style.look.maxTextSize }.map { it.label }, style.textSize.ordinal, { i ->
                        Settings.update { it.withTextSize(ThemeTextSize.entries[i]) }
                    }, Modifier.width(400.dp))
                }
            }
        }
    }
}
