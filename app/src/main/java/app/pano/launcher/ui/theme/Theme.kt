package app.pano.launcher.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.pano.launcher.R
import app.pano.launcher.settings.ColorPalette
import app.pano.launcher.settings.FontChoice
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.StyleSettings
import app.pano.launcher.settings.ThemeMode

/** Inter: Apple'ın SF yazı tipine en yakın açık lisanslı font. */
val Inter = FontFamily(
    Font(R.font.inter_light, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/**
 * Klasik palet bilinçli olarak neredeyse renksiz: siyah, beyaz ve griler. Diğer paletler
 * (`ColorPalette`) zemine hafif bir ton verir; yapı aynı kalır.
 * Renk yalnızca bir şeyin durumunu anlatırken kullanılıyor (mavi = etkin, kırmızı/mavi = sıcak/soğuk).
 */
data class PanoColors(
    val background: Color,
    val card: Color,
    val raised: Color,      // kart içindeki buton/kontrol zemini
    val hairline: Color,    // ince ayırıcı ve kart kenarı
    val text: Color,
    val secondary: Color,
    val tertiary: Color,
    val inverseText: Color,
    val glass: Color,       // harita üstündeki buzlu cam paneller
    val isDark: Boolean,
)

val LightPano = PanoColors(
    background = Color(0xFFF2F2F4),
    card = Color(0xFFFFFFFF),
    raised = Color(0xFFF4F4F6),
    hairline = Color(0x14000000),
    text = Color(0xFF0B0B0C),
    secondary = Color(0xFF6E6E73),
    tertiary = Color(0xFFAEAEB2),
    inverseText = Color(0xFFFFFFFF),
    glass = Color(0xEBFFFFFF),
    isDark = false,
)

val DarkPano = PanoColors(
    background = Color(0xFF000000),
    card = Color(0xFF121214),
    raised = Color(0xFF1E1E21),
    hairline = Color(0x17FFFFFF),
    text = Color(0xFFF5F5F7),
    secondary = Color(0xFF98989F),
    tertiary = Color(0xFF5A5A60),
    inverseText = Color(0xFF0B0B0C),
    glass = Color(0xE01C1C1F),
    isDark = true,
)

/** Kısa yol: yalnızca zemin tonları değişen paletler için ortak yapı. Yazı tonları hafifçe palete çekilir. */
private fun pano(
    dark: Boolean,
    background: Long, card: Long, raised: Long,
    text: Long, secondary: Long, tertiary: Long,
    glass: Long,
) = PanoColors(
    background = Color(background),
    card = Color(card),
    raised = Color(raised),
    hairline = if (dark) Color(0x17FFFFFF) else Color(0x14000000),
    text = Color(text),
    secondary = Color(secondary),
    tertiary = Color(tertiary),
    inverseText = if (dark) Color(0xFF0B0B0C) else Color(0xFFFFFFFF),
    glass = Color(glass),
    isDark = dark,
)

/**
 * BYD DiLink havası: gecede mavi-siyah zemin ve lacivert kartlar, gündüzde soğuk gri-mavi.
 * Tonlar araç ekranından göz kararı; BYD SystemUI kaynağındaki renk değerleriyle sonra düzeltilecek.
 */
val BydLight = pano(false, 0xFFEAEFF5, 0xFFFFFFFF, 0xFFE6ECF3, 0xFF0D1522, 0xFF5B687B, 0xFFA2ADBC, 0xEBFFFFFF)
val BydDark = pano(true, 0xFF05090F, 0xFF101722, 0xFF1A2331, 0xFFE9F0F9, 0xFF8B99AD, 0xFF4C586A, 0xE0121A26)

val NavyLight = pano(false, 0xFFE9EDF7, 0xFFFFFFFF, 0xFFE4E9F5, 0xFF0E1630, 0xFF5D6685, 0xFFA5ACC4, 0xEBFFFFFF)
val NavyDark = pano(true, 0xFF0A1022, 0xFF131B34, 0xFF1E2846, 0xFFEEF1FA, 0xFF939BB6, 0xFF525A78, 0xE0141C36)

/** Grafit: simsiyah yerine yumuşak koyu gri; gece gözü daha az yorar. */
val GraphiteLight = pano(false, 0xFFE6E6E8, 0xFFF6F6F7, 0xFFEBEBED, 0xFF161618, 0xFF66666B, 0xFFA8A8AD, 0xEBF6F6F7)
val GraphiteDark = pano(true, 0xFF19191B, 0xFF242427, 0xFF303034, 0xFFF0F0F2, 0xFF9C9CA2, 0xFF5E5E64, 0xE0262629)

val OceanLight = pano(false, 0xFFE6F2F3, 0xFFFFFFFF, 0xFFE1EEEF, 0xFF0B1E22, 0xFF55707A, 0xFF9FB5BA, 0xEBFFFFFF)
val OceanDark = pano(true, 0xFF051518, 0xFF0E2227, 0xFF173238, 0xFFE8F5F6, 0xFF88A5AB, 0xFF486369, 0xE0102429)

val ForestLight = pano(false, 0xFFEBF1EB, 0xFFFFFFFF, 0xFFE6EDE6, 0xFF101C14, 0xFF5D7062, 0xFFA5B4A8, 0xEBFFFFFF)
val ForestDark = pano(true, 0xFF0A130D, 0xFF142019, 0xFF1F2E25, 0xFFECF4EE, 0xFF8FA595, 0xFF506556, 0xE016231B)

/** Kum: sıcak bej gündüz, kahve tonlu gece. */
val SandLight = pano(false, 0xFFF3EEE5, 0xFFFFFCF6, 0xFFEFE8DC, 0xFF1D1912, 0xFF75695A, 0xFFB7AC9C, 0xEBFFFCF6)
val SandDark = pano(true, 0xFF14110D, 0xFF211D17, 0xFF2E2921, 0xFFF6F1E8, 0xFFA59A8B, 0xFF625A4E, 0xE0231F19)

val WineLight = pano(false, 0xFFF4ECEE, 0xFFFFFFFF, 0xFFF0E6E9, 0xFF22101A, 0xFF7A5D66, 0xFFBCA5AC, 0xEBFFFFFF)
val WineDark = pano(true, 0xFF15090D, 0xFF231218, 0xFF321C23, 0xFFF7ECEF, 0xFFAD9199, 0xFF6A5058, 0xE0261419)

/** Seçilen paletin gündüz ya da gece renkleri. */
fun paletteColors(palette: ColorPalette, dark: Boolean): PanoColors = when (palette) {
    ColorPalette.Classic -> if (dark) DarkPano else LightPano
    ColorPalette.Byd -> if (dark) BydDark else BydLight
    ColorPalette.Navy -> if (dark) NavyDark else NavyLight
    ColorPalette.Graphite -> if (dark) GraphiteDark else GraphiteLight
    ColorPalette.Ocean -> if (dark) OceanDark else OceanLight
    ColorPalette.Forest -> if (dark) ForestDark else ForestLight
    ColorPalette.Sand -> if (dark) SandDark else SandLight
    ColorPalette.Wine -> if (dark) WineDark else WineLight
}

object Accent {
    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF30D158)
    val Red = Color(0xFFFF453A)
    val Cold = Color(0xFF3B9BFF)
    val Warm = Color(0xFFFF6A3D)
    val SwitchOff = Color(0x29787880)
}

val LocalPano = staticCompositionLocalOf { LightPano }

@Composable
fun PanoTheme(style: StyleSettings, content: @Composable () -> Unit) {
    val auto = rememberAutoTheme()
    val dark = when (style.theme) {
        ThemeMode.Auto -> auto.dark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colors = paletteColors(style.palette, dark)
    val font = if (style.font == FontChoice.Inter) Inter else FontFamily.Default
    CompositionLocalProvider(LocalPano provides colors, LocalStyle provides style, LocalAutoTheme provides auto) {
        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
            CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = font, color = colors.text)) {
                content()
            }
        }
    }
}

/** Etkin öğelerin rengi: "tek renk" seçiliyse yazı rengi, değilse seçilen vurgu rengi. */
@Composable
fun activeColor(): Color = LocalStyle.current.accent.color ?: LocalPano.current.text

/** Etkin öğenin üstündeki yazı/ikon rengi. */
@Composable
fun onActiveColor(): Color = if (LocalStyle.current.accent.color == null) LocalPano.current.inverseText else Color.White

/** Bağlantı ve bilgi rengi: vurgu seçilmediyse sistem mavisi. */
@Composable
fun linkColor(): Color = LocalStyle.current.accent.color ?: Accent.Blue
