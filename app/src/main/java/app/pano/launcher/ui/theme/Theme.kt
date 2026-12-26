package app.pano.launcher.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pano.launcher.R
import app.pano.launcher.settings.FontChoice
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.StyleSettings
import app.pano.launcher.settings.ThemeMode
import app.pano.launcher.settings.VisualTheme

/** Inter: Apple'ın SF yazı tipine en yakın açık lisanslı font. */
val Inter = FontFamily(
    Font(R.font.inter_light, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/**
 * Renkler bilinçli olarak neredeyse renksiz: siyah, beyaz ve griler.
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
    // Aşağıdakiler yalnızca kendi kimliği olan temalarda dolu; null = klasik görünüm aynen kalır.
    val accent: Color? = null,       // "Tek renk" vurgu seçiliyken etkin öğelerin rengi
    val onAccent: Color? = null,
    val map: Color? = null,          // harita zemini
    val bar: Color? = null,          // alt çubuk zemini
    val corners: PanoCorners? = null,
    val speedWeight: FontWeight = FontWeight.Light,
    val contours: Boolean = false,   // araç sütununun arkasındaki izolin motifi
    /** Ufuk düzeni yatayda gökyüzü + ufka uzanan harita olarak çizilir ([app.pano.launcher.ui.HorizonHome]). */
    val horizon: Boolean = false,
    /** Ufuk düzeni siyah üst şerit + yan ray + eğik kesik paneller olarak çizilir ([app.pano.launcher.ui.PanoramaHome]). */
    val panorama: Boolean = false,
    /** Ufuk düzeni ekranı kesen eğik enerji yarığı ve tuş takımı çubukla çizilir ([app.pano.launcher.ui.HyperHome]). */
    val hyper: Boolean = false,
)

/** Temanın köşe yarıçapları (tasarım birimi). */
data class PanoCorners(val panel: Dp, val tile: Dp, val control: Dp, val chip: Dp)

enum class Corner { Panel, Tile, Control, Chip }

/** Temanın köşesi; tema belirlemiyorsa bileşenin kendi yarıçapı [default]. */
@Composable
fun corner(role: Corner, default: Dp): RoundedCornerShape {
    val t = LocalPano.current.corners ?: return RoundedCornerShape(default)
    return RoundedCornerShape(
        when (role) {
            Corner.Panel -> t.panel
            Corner.Tile -> t.tile
            Corner.Control -> t.control
            Corner.Chip -> t.chip
        },
    )
}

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

private val IzolinCorners = PanoCorners(panel = 18.dp, tile = 12.dp, control = 10.dp, chip = 8.dp)

/**
 * Kıyı İzolini (tasarım: Gemini): topografik haritaların eş yükselti çizgilerinden. Gündüz taş ve
 * keten, gece koyu arduvaz; vurgu gece mavisi (yeşil şarja, kırmızı/turuncu uyarıya ayrılmış).
 */
val IzolinLight = PanoColors(
    background = Color(0xFFF4EFE6),
    card = Color(0xFFEAE3D5),
    raised = Color(0xFFFFFFFF),
    hairline = Color(0xFFD4C9B4),
    text = Color(0xFF141815),
    secondary = Color(0xFF47524B),
    tertiary = Color(0xFF6B756E),
    inverseText = Color(0xFFF4EFE6),
    glass = Color(0xE6F4EFE6),
    isDark = false,
    accent = Color(0xFF1D4F7A),
    onAccent = Color(0xFFFFFFFF),
    map = Color(0xFFE6DEC8),
    bar = Color(0xFFE8E0CE),
    corners = IzolinCorners,
    speedWeight = FontWeight.SemiBold,
    contours = true,
)

val IzolinDark = PanoColors(
    background = Color(0xFF0E1311),
    card = Color(0xFF161D1A),
    raised = Color(0xFF1F2824),
    hairline = Color(0xFF2B3732),
    text = Color(0xFFE6EBE8),
    secondary = Color(0xFF9BA8A1),
    tertiary = Color(0xFF6E7D75),
    inverseText = Color(0xFF0E1311),
    glass = Color(0xE6161D1A),
    isDark = true,
    accent = Color(0xFF6FA8DC),
    onAccent = Color(0xFF0B1218),
    map = Color(0xFF121816),
    bar = Color(0xFF131917),
    corners = IzolinCorners,
    speedWeight = FontWeight.SemiBold,
    contours = true,
)

/**
 * Gece Ufku (tasarım: Gemini): alacakaranlık gökyüzü, ufka uzanan harita, tek sıcak vurgu şeftali-altın.
 * Yalnızca gece hâli var; tema gündüze ayarlıyken de koyu çizilir.
 */
val HorizonPano = PanoColors(
    background = Color(0xFF040812),
    card = Color(0xFF0B1826),
    raised = Color(0xFF16293D),
    hairline = Color(0x24C8DCF0),
    text = Color(0xFFF4F8FC),
    secondary = Color(0xFFA9BDD0),
    tertiary = Color(0xFF6F879E),
    inverseText = Color(0xFF07101C),
    glass = Color(0xD90D1C2C),
    isDark = true,
    accent = Color(0xFFFFB47A),
    onAccent = Color(0xFF1A0F06),
    map = Color(0xFF081421),
    bar = Color(0xFF040810),
    corners = PanoCorners(panel = 28.dp, tile = 24.dp, control = 24.dp, chip = 12.dp),
    horizon = true,
)

/**
 * Panoramik (tasarım: Gemini): baştan başa siyah gösterge şeridi, eğik kesik paneller, mavi ışık
 * çizgileri ve blok binalı lacivert gece haritası. Yalnızca gece hâli var.
 */
val PanoramaPano = PanoColors(
    background = Color(0xFF03060C),
    card = Color(0xFF08111F),
    raised = Color(0xFF14253C),
    hairline = Color(0x3D6FA4DC),
    text = Color(0xFFF2F8FF),
    secondary = Color(0xFF9DB3CC),
    tertiary = Color(0xFF6C84A0),
    inverseText = Color(0xFF03101C),
    glass = Color(0xE008111F),
    isDark = true,
    accent = Color(0xFF57C7FF),
    onAccent = Color(0xFF03101C),
    map = Color(0xFF060D1A),
    bar = Color(0xFF010204),
    corners = PanoCorners(panel = 8.dp, tile = 6.dp, control = 6.dp, chip = 4.dp),
    speedWeight = FontWeight.Bold,
    panorama = true,
)

/**
 * HyperX (tasarım: Gemini, onaylı taslak): antrasit karbon zemin, eğik kırmızı enerji yarığı, kalın
 * italik yazı ve klavye tuşu gibi alt çubuk. Yalnızca gece hâli var.
 */
val HyperPano = PanoColors(
    background = Color(0xFF060608),
    card = Color(0xFF0E0E12),
    raised = Color(0xFF1D1E25),
    hairline = Color(0xFF353741),
    text = Color(0xFFF7F7F9),
    secondary = Color(0xFFABADB8),
    tertiary = Color(0xFF767885),
    inverseText = Color(0xFF0B0B0E),
    glass = Color(0xEB101116),
    isDark = true,
    accent = Color(0xFFF01F3A),
    onAccent = Color.White,
    map = Color(0xFF0A0B0E),
    bar = Color(0xFF060608),
    corners = PanoCorners(panel = 5.dp, tile = 4.dp, control = 4.dp, chip = 3.dp),
    speedWeight = FontWeight.Bold,
    hyper = true,
)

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
    val dark = style.look == VisualTheme.Horizon || style.look == VisualTheme.Panorama || style.look == VisualTheme.HyperX || when (style.theme) {
        ThemeMode.Auto -> auto.dark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colors = when (style.look) {
        VisualTheme.Classic -> if (dark) DarkPano else LightPano
        VisualTheme.Izolin -> if (dark) IzolinDark else IzolinLight
        VisualTheme.Horizon -> HorizonPano
        VisualTheme.Panorama -> PanoramaPano
        VisualTheme.HyperX -> HyperPano
    }
    val font = if (style.font == FontChoice.Inter) Inter else FontFamily.Default
    CompositionLocalProvider(LocalPano provides colors, LocalStyle provides style, LocalAutoTheme provides auto) {
        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
            CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = font, color = colors.text, fontStyle = if (colors.hyper) FontStyle.Italic else null)) {
                content()
            }
        }
    }
}

/** Etkin öğelerin rengi: seçilen vurgu rengi; "tek renk" seçiliyse temanın vurgusu, o da yoksa yazı rengi. */
@Composable
fun activeColor(): Color = LocalStyle.current.accent.color ?: LocalPano.current.accent ?: LocalPano.current.text

/** Etkin öğenin üstündeki yazı/ikon rengi. */
@Composable
fun onActiveColor(): Color = if (LocalStyle.current.accent.color == null) LocalPano.current.run { onAccent ?: inverseText } else Color.White

/** Bağlantı ve bilgi rengi: vurgu seçilmediyse sistem mavisi. */
@Composable
fun linkColor(): Color = LocalStyle.current.accent.color ?: LocalPano.current.accent ?: Accent.Blue

/** [linkColor] zemininin üstündeki yazı/ikon rengi. */
@Composable
fun onLinkColor(): Color =
    if (LocalStyle.current.accent.color == null) LocalPano.current.onAccent ?: Color.White else Color.White

/** Sürgü ve gösterge dolgusu: vurgusu olan temada vurgu, klasikte yazı rengi. */
@Composable
fun fillColor(): Color = if (LocalPano.current.accent != null) activeColor() else LocalPano.current.text
