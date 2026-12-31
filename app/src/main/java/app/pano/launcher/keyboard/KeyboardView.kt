package app.pano.launcher.keyboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.VisualTheme
import app.pano.launcher.ui.ControlSkin
import app.pano.launcher.ui.PanoIcons
import app.pano.launcher.ui.controlSkin
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor

/** Boşlukta kaydırırken imleci bir harf götüren parmak yolu. */
private val STEER_STEP = 14.dp

private enum class KeyKind { Normal, Side, Action }

/** Tuşların temaya göre görünümü; hepsi [ControlSkin]'den gelir, yeni temada burada iş yoktur. */
private class KeySkin(val shape: Shape, val fill: Brush, val edge: BorderStroke?, val actionFill: Brush, val actionEdge: BorderStroke?, val actionInk: Color)

@Composable
private fun keySkin(skin: ControlSkin): KeySkin {
    // Yuvarlak düğmeli temalarda hap yerine yumuşak köşe: harfler yan yana daha düzenli duruyor.
    val round = LocalStyle.current.look in setOf(VisualTheme.Ufuk, VisualTheme.Clear, VisualTheme.Cift, VisualTheme.Horizon)
    val chip = skin.playFill == skin.keyFill
    return KeySkin(
        if (round) RoundedCornerShape(14.dp) else skin.key, skin.keyFill, skin.keyEdge,
        if (chip) skin.onFill else skin.playFill, if (chip) skin.onEdge else skin.playEdge, if (chip) skin.onInk else skin.playInk,
    )
}

/** Tasarım genişliği yatayda 1280, dikeyde 960 birim; araçta yatayda 1 birim = 1 px. */
@Composable
internal fun KeyboardView(k: PanoKeyboardService) {
    val metrics = LocalContext.current.resources.displayMetrics
    val portrait = metrics.heightPixels > metrics.widthPixels
    val scale = metrics.widthPixels / if (portrait) 960f else 1280f
    val skin = controlSkin()
    val keys = keySkin(skin)
    val trail = remember { GlideTrail() }
    val rowHeight = if (portrait) 88.dp else 68.dp
    CompositionLocalProvider(LocalDensity provides Density(scale, 1f)) {
        val inset = with(LocalDensity.current) { k.bottomInset.toDp() }
        Column(
            Modifier.fillMaxWidth().background(skin.bar).drawBehind(skin.barTop)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp + inset),
        ) {
            val rows = KeyboardModel.rows(k.page)
            val row = Modifier.fillMaxWidth().height(rowHeight)
            if (k.usesWords) SuggestionStrip(k)
            Column(Modifier.graphicsLayer { alpha = if (k.steering) 0.3f else 1f }.glideTyping(k.usesWords && k.page == KeyPage.Letters, trail, activeColor(), k::glide)) {
                Row(row) { rows[0].forEachIndexed { i, c -> Letter(k, keys, c, KeyboardModel.digit(k.page, 0, i)) } }
                Row(row) {
                    Spacer(Modifier.weight(0.5f))
                    rows[1].forEach { Letter(k, keys, it) }
                    Spacer(Modifier.weight(0.5f))
                }
                Row(row) {
                    when (k.page) {
                        KeyPage.Letters -> Key(
                            keys, 1.5f, "Büyük harf", if (k.shift == Shift.Off) KeyKind.Side else KeyKind.Action,
                            icon = if (k.shift == Shift.Lock) PanoIcons.ShiftLock else PanoIcons.Shift,
                        ) { k.pressShift() }
                        KeyPage.Symbols -> Key(keys, 1.5f, "Diğer simgeler", KeyKind.Side, text = "[ ] {") { k.page = KeyPage.More }
                        KeyPage.More -> Key(keys, 1.5f, "Rakamlar", KeyKind.Side, text = "123") { k.page = KeyPage.Symbols }
                    }
                    rows[2].forEach { Letter(k, keys, it) }
                    Key(keys, 1.5f, "Sil", KeyKind.Side, icon = PanoIcons.Backspace, repeat = true) { k.delete() }
                }
            }
            Row(row) {
                if (k.page == KeyPage.Letters) Key(keys, 1.5f, "Rakam ve simgeler", KeyKind.Side, text = "123") { k.page = KeyPage.Symbols }
                else Key(keys, 1.5f, "Harfler", KeyKind.Side, text = "ABC") { k.page = KeyPage.Letters }
                Key(keys, 1f, "Klavyeyi kapat", KeyKind.Side, icon = PanoIcons.ChevronDown) { k.close() }
                Key(keys, 1f, k.leftKey.toString(), text = k.leftKey.toString()) { k.type(k.leftKey.toString()) }
                Key(keys, 4f, "Boşluk", text = if (k.steering) "◂  İmleç  ▸" else "Türkçe", steer = k) { k.type(" ") }
                Key(keys, 1f, "İmleci sola götür", KeyKind.Side, icon = PanoIcons.ChevronLeft, repeat = true) { k.moveCursor(-1) }
                Key(keys, 1f, "İmleci sağa götür", KeyKind.Side, icon = PanoIcons.ChevronRight, repeat = true) { k.moveCursor(1) }
                Key(keys, 1f, "Nokta", text = ".") { k.type(".") }
                val (label, icon) = when (k.enter) {
                    EnterKind.Search -> "Ara" to PanoIcons.Search
                    EnterKind.Done -> "Tamam" to PanoIcons.Check
                    EnterKind.Next -> "Sonraki" to PanoIcons.ArrowRight
                    EnterKind.NewLine -> "Yeni satır" to PanoIcons.Return
                }
                Key(keys, 1.5f, label, KeyKind.Action, icon = icon) { k.pressEnter() }
            }
        }
    }
}

/** Öneriler; kaydırılıp yazılmış kelime vurguludur. Boşken de yer tutar: tuşlar yazarken oynamasın. */
@Composable
private fun SuggestionStrip(k: PanoKeyboardService) {
    val colors = LocalPano.current
    Row(Modifier.fillMaxWidth().height(56.dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        k.suggestions.forEachIndexed { i, word ->
            if (i > 0) Box(Modifier.width(1.dp).height(28.dp).background(colors.secondary.copy(alpha = 0.35f)))
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).clickable { k.pick(word) }.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                val written = word == k.glided
                Text(
                    word, color = if (written) activeColor() else colors.text, fontSize = 25.sp,
                    fontWeight = if (written) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RowScope.Letter(k: PanoKeyboardService, keys: KeySkin, c: Char, digit: Char? = null) {
    val shown = if (k.page == KeyPage.Letters) KeyboardModel.shown(c, k.shift) else c.toString()
    Key(keys, 1f, shown, text = shown, hint = digit?.toString(), onLong = digit?.let { { k.type(it.toString()) } }) { k.type(shown) }
}

/** Dokunma alanı hücrenin tamamıdır: iki tuşun arasına basmak da en yakın tuşa sayılır. */
@Composable
private fun RowScope.Key(
    keys: KeySkin,
    weight: Float,
    label: String,
    kind: KeyKind = KeyKind.Normal,
    text: String? = null,
    icon: ImageVector? = null,
    hint: String? = null,
    repeat: Boolean = false,
    steer: PanoKeyboardService? = null,
    onLong: (() -> Unit)? = null,
    onTap: () -> Unit,
) {
    val colors = LocalPano.current
    var pressed by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLong)
    val ink = if (kind == KeyKind.Action) keys.actionInk else colors.text
    Box(
        Modifier.weight(weight).fillMaxSize()
            .semantics { contentDescription = label; role = Role.Button; onClick { tap(); true } }
            .pointerInput(repeat) {
                awaitEachGesture {
                    val down = awaitFirstDown().also { it.consume() }
                    pressed = true
                    try {
                        if (repeat) {
                            tap()
                            var wait = 400L
                            while (true) {
                                try {
                                    withTimeout(wait) { waitForUpOrCancellation() }
                                    break
                                } catch (_: PointerEventTimeoutCancellationException) {
                                    tap()
                                    wait = 60L
                                }
                            }
                        } else if (steer != null) {
                            val up = try {
                                withTimeout(350L) { waitForUpOrCancellation() }
                            } catch (_: PointerEventTimeoutCancellationException) {
                                steer.startSteering()
                                // İlk harf hemen oynamasın: sayım parmağın basılı tutma bittiğindeki yerinden başlar.
                                var from = Float.NaN
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if (from.isNaN()) from = change.previousPosition.x
                                    change.consume()
                                    if (!change.pressed) break
                                    steer.steer(((change.position.x - from) / STEER_STEP.toPx()).toInt())
                                }
                                null
                            }
                            if (up != null) { up.consume(); tap() }
                        } else {
                            val up = try {
                                if (long == null) waitForUpOrCancellation() else withTimeout(450L) { waitForUpOrCancellation() }
                            } catch (_: PointerEventTimeoutCancellationException) {
                                long?.invoke()
                                waitForUpOrCancellation()
                                null
                            }
                            if (up != null) { up.consume(); tap() }
                        }
                    } finally {
                        pressed = false
                        steer?.stopSteering()
                    }
                }
            }
            .padding(4.dp)
            .clip(keys.shape)
            .background(if (kind == KeyKind.Action) keys.actionFill else keys.fill)
            .background(
                SolidColor(
                    when {
                        pressed -> ink.copy(alpha = 0.28f)
                        kind == KeyKind.Side -> colors.background.copy(alpha = 0.45f)
                        else -> Color.Transparent
                    },
                ),
            )
            .then((if (kind == KeyKind.Action) keys.actionEdge else keys.edge)?.let { Modifier.border(it, keys.shape) } ?: Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(30.dp), tint = ink)
        else if (text != null) Text(text, color = ink, fontSize = if (text.length == 1) 28.sp else 20.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (hint != null) Text(hint, Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 11.dp), color = colors.secondary, fontSize = 14.sp)
    }
}
