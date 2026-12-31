package app.pano.launcher.ui

import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView

/** BYD klavyesinin alt kenarının rengi (araç ekranından ölçüldü, 31.12.2026). */
private val KeyboardColor = Color(0xFF1B1B1B)

/**
 * Klavyenin altında açıkta kalan şerit (px). Android 10'da klavye, gizli olsa bile sistemin alt çubuğuna yer bırakır
 * (araçta 60 px); o yer saydamdır ve Pano'nun alt çubuğu yarım görünür. Klavye ekranın altından en az [bar] kadar
 * yukarıda bitmiyorsa kapalıdır.
 */
internal fun keyboardGap(sdk: Int, height: Int, visibleBottom: Int, bar: Int): Int =
    if (sdk < Build.VERSION_CODES.R && bar > 0 && height - visibleBottom > bar * 2) bar else 0

/** Klavye açıkken altındaki boşluğu klavyenin rengiyle kapatır. Klavyenin yeri sistemindir, Pano değiştiremez. */
@Composable
internal fun BoxScope.KeyboardGap() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return
    val view = LocalView.current
    var gap by remember { mutableStateOf(0) }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnGlobalLayoutListener { gap = measure(view) }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    if (gap > 0) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(with(LocalDensity.current) { gap.toDp() }).background(KeyboardColor))
}

@Suppress("DEPRECATION")
private fun measure(view: View): Int {
    val root = view.rootView
    val visible = Rect().also(root::getWindowVisibleDisplayFrame)
    return keyboardGap(Build.VERSION.SDK_INT, root.height, visible.bottom, root.rootWindowInsets?.stableInsetBottom ?: 0)
}
