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

/** Okunaklı temasının yazısı: ince istenen her yazı yarı kalın, kalan her şey kalın çizilir. */
private val InterThick = FontFamily(
    Font(R.font.inter_semibold, FontWeight.Light),
    Font(R.font.inter_semibold, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.Medium),
    Font(R.font.inter_bold, FontWeight.SemiBold),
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
    val accent: Color? = null,       // etkin öğelerin rengi; null = tek renk (siyah/beyaz)
    val onAccent: Color? = null,
    val map: Color? = null,          // harita zemini
    val bar: Color? = null,          // alt çubuk zemini
    val corners: PanoCorners? = null,
    val speedWeight: FontWeight = FontWeight.Light,
    /** Ufuk düzeni yatayda gökyüzü + ufka uzanan harita olarak çizilir ([app.pano.launcher.ui.HorizonHome]). */
    val horizon: Boolean = false,
    /** Ufuk düzeni siyah üst şerit + yan ray + eğik kesik paneller olarak çizilir ([app.pano.launcher.ui.PanoramaHome]). */
    val panorama: Boolean = false,
    /** Ufuk düzeni ekranı kesen eğik enerji yarığı ve tuş takımı çubukla çizilir ([app.pano.launcher.ui.HyperHome]). */
    val hyper: Boolean = false,
    /** Ufuk düzeni altta birbirine geçen metal levhalarla çizilir ([app.pano.launcher.ui.AlloyHome]). */
    val alloy: Boolean = false,
    /** Ufuk düzeni hız cetveli, çerçeveli harita ve modüllerle çizilir ([app.pano.launcher.ui.TitanHome]). */
    val titan: Boolean = false,
    /** Ufuk düzeni büyük bloklar, adı yazılı düğmeler ve en altta şarj barıyla çizilir ([app.pano.launcher.ui.ClearHome]). */
    val clear: Boolean = false,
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

/** Kızıl Alaşım: kızıl ve grafit metal levhalar, altın pahlar. Yalnızca gece hâli var. */
val AlloyPano = PanoColors(
    background = Color(0xFF0A0607),
    card = Color(0xFF140E0F),
    raised = Color(0xFF2A2021),
    hairline = Color(0x4DE8B557),
    text = Color(0xFFFFF8F0),
    secondary = Color(0xFFC9B6AE),
    tertiary = Color(0xFF8C7A75),
    inverseText = Color(0xFF1A0F06),
    glass = Color(0xEB1A1112),
    isDark = true,
    accent = Color(0xFFE8B557),
    onAccent = Color(0xFF1E1204),
    map = Color(0xFF0D0B0C),
    bar = Color(0xFF0C0708),
    corners = PanoCorners(panel = 6.dp, tile = 5.dp, control = 5.dp, chip = 3.dp),
    speedWeight = FontWeight.Bold,
    alloy = true,
)

/** Titan: fırçalanmış çelik zemin, ince ölçüm çizgileri, tek vurgu buz mavisi. Yalnızca gece hâli var. */
val TitanPano = PanoColors(
    background = Color(0xFF12171B),
    card = Color(0xFF1A2025),
    raised = Color(0xFF2B343B),
    hairline = Color(0xFF3E4951),
    text = Color(0xFFF1F5F7),
    secondary = Color(0xFFB0BBC3),
    tertiary = Color(0xFF77848D),
    inverseText = Color(0xFF10161A),
    glass = Color(0xEB1E252A),
    isDark = true,
    accent = Color(0xFFA5E1FF),
    onAccent = Color(0xFF0B1A22),
    map = Color(0xFF171C20),
    bar = Color(0xFF151A1E),
    corners = PanoCorners(panel = 4.dp, tile = 4.dp, control = 4.dp, chip = 3.dp),
    titan = true,
)

private val ClearCorners = PanoCorners(panel = 28.dp, tile = 24.dp, control = 22.dp, chip = 14.dp)

/** Okunaklı, gece: siyah zemin, beyaz kalın yazı, tek vurgu sarı. İkincil yazılar da bilerek parlak. */
val ClearDarkPano = PanoColors(
    background = Color(0xFF05070B),
    card = Color(0xFF1B1F29),
    raised = Color(0xFF343A48),
    hairline = Color(0xFF4A5163),
    text = Color.White,
    secondary = Color(0xFFDDE2EC),
    tertiary = Color(0xFFA3ABBA),
    inverseText = Color.Black,
    glass = Color(0xFF1B1F29),
    isDark = true,
    accent = Color(0xFFFFC800),
    onAccent = Color.Black,
    map = Color(0xFF0B0E15),
    bar = Color(0xFF05070B),
    corners = ClearCorners,
    speedWeight = FontWeight.Bold,
    clear = true,
)

/** Okunaklı, gündüz: beyaz zemin, siyah kalın yazı, koyu kenarlar, tek vurgu lacivert; güneşte okunsun diye. */
val ClearLightPano = PanoColors(
    background = Color.White,
    card = Color(0xFFF1F3F7),
    raised = Color(0xFFD6DBE4),
    hairline = Color(0xFF5A6274),
    text = Color.Black,
    secondary = Color(0xFF232833),
    tertiary = Color(0xFF5F6777),
    inverseText = Color.White,
    glass = Color(0xFFF1F3F7),
    isDark = false,
    accent = Color(0xFF0A3A9E),
    onAccent = Color.White,
    map = Color(0xFFF4F5F8),
    bar = Color.White,
    corners = ClearCorners,
    speedWeight = FontWeight.Bold,
    clear = true,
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
    val dark = style.look.nightOnly || when (style.theme) {
        ThemeMode.Auto -> auto.dark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colors = when (style.look) {
        VisualTheme.Horizon -> HorizonPano
        VisualTheme.Panorama -> PanoramaPano
        VisualTheme.HyperX -> HyperPano
        VisualTheme.Alloy -> AlloyPano
        VisualTheme.Titan -> TitanPano
        VisualTheme.Clear -> if (dark) ClearDarkPano else ClearLightPano
        VisualTheme.Ufuk, VisualTheme.CarPlay, VisualTheme.Classic -> if (dark) DarkPano else LightPano
    }
    CompositionLocalProvider(LocalPano provides colors, LocalStyle provides style, LocalAutoTheme provides auto) {
        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
            CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = if (colors.clear) InterThick else Inter, color = colors.text, fontStyle = if (colors.hyper) FontStyle.Italic else null)) {
                content()
            }
        }
    }
}

/** Etkin öğelerin rengi: temanın vurgusu, yoksa yazı rengi. */
@Composable
fun activeColor(): Color = LocalPano.current.run { accent ?: text }

/** Etkin öğenin üstündeki yazı/ikon rengi. */
@Composable
fun onActiveColor(): Color = LocalPano.current.run { onAccent ?: inverseText }

/** Bağlantı ve bilgi rengi: temanın vurgusu, yoksa sistem mavisi. */
@Composable
fun linkColor(): Color = LocalPano.current.accent ?: Accent.Blue

/** [linkColor] zemininin üstündeki yazı/ikon rengi. */
@Composable
fun onLinkColor(): Color = LocalPano.current.onAccent ?: Color.White

/** Sürgü ve gösterge dolgusu: vurgusu olan temada vurgu, diğerlerinde yazı rengi. */
@Composable
fun fillColor(): Color = activeColor()
