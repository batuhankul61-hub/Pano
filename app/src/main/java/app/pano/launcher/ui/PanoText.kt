package app.pano.launcher.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified

/** Seçili temanın yazı boyutu çarpanı; [DesignCanvas] verir, dışında 1. */
val LocalTextScale = compositionLocalOf { 1f }

/**
 * Küçük yazı tam büyür, büyük rakam (hız, saat) olduğu gibi kalır: zaten okunuyor ve büyürse yanındakini örtüyor.
 * 36 birime kadar tam çarpan, 60 birimden sonra 1, arası düz geçiş.
 */
internal fun taperedTextScale(scale: Float, size: Float): Float = 1f + (scale - 1f) * ((60f - size) / 24f).coerceIn(0f, 1f)

/**
 * Pano'nun bütün yazıları: Material yazısı × [LocalTextScale]. Material'in `Text`'i yerine bu kullanılır.
 * Çarpan `Density.fontScale` ile verilmez: Compose 1,03'ten büyük ölçekte Android 14'ün eğrisini uyguluyor,
 * 30 birimden büyük yazılar hiç büyümüyor.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current,
    /** Yeri sabit olan yazı en çok bu kadar büyür. */
    maxScale: Float = Float.MAX_VALUE,
) {
    val k = taperedTextScale(LocalTextScale.current.coerceAtMost(maxScale), (if (fontSize.isSpecified) fontSize else style.fontSize).let { if (it.isSp) it.value else 0f })
    fun TextUnit.scaled(fallback: TextUnit): TextUnit = (if (isSpecified) this else fallback).let { if (it.isSpecified && k != 1f) it * k else it }
    androidx.compose.material3.Text(
        text, modifier, color, fontSize = fontSize.scaled(style.fontSize), fontStyle = fontStyle, fontWeight = fontWeight, fontFamily = fontFamily,
        letterSpacing = letterSpacing.scaled(style.letterSpacing), textDecoration = textDecoration, textAlign = textAlign,
        lineHeight = lineHeight.scaled(style.lineHeight), overflow = overflow, softWrap = softWrap, maxLines = maxLines, style = style,
    )
}
