package app.pano.launcher.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pano.launcher.R
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.Settings
import app.pano.launcher.ui.theme.Corner
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.activeColor
import app.pano.launcher.ui.theme.corner
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Şafak temasının kullanıcı duvar kağıtları. Görseller yalnızca cihazdaki `duvar-kagitlari` klasöründe
 * durur (`/sdcard/Android/data/app.pano.launcher/files/duvar-kagitlari`); uygulamaya ve depoya girmez.
 * Ayarlardan eklenir ya da klasöre `adb push` ile konur.
 */
internal object Wallpapers {
    /** Uygulamayla gelen görseller (Gemini ile ya da kodla üretildi); ayarda [key] olarak saklanır. */
    enum class Builtin(val key: String, val label: String, @DrawableRes val res: Int) {
        Mist("yerlesik:sis", "Sis", R.drawable.duvar_sis),
        Lake("yerlesik:aksam_golu", "Akşam gölü", R.drawable.duvar_aksam_golu),
        Silk("yerlesik:gunbatimi_ipek", "Gün batımı ipeği", R.drawable.duvar_gunbatimi_ipek),
        Navy("yerlesik:lacivert_ipek", "Lacivert ipek", R.drawable.duvar_lacivert_ipek),
        Sea("yerlesik:deniz_yesili", "Deniz yeşili", R.drawable.duvar_deniz_yesili),
        Sunset("yerlesik:gun_batimi", "Gün batımı", R.drawable.duvar_gun_batimi),
        Smoke("yerlesik:duman", "Duman", R.drawable.duvar_duman),
        Violet("yerlesik:mor_isik", "Mor ışık", R.drawable.duvar_mor_isik),
        Copper("yerlesik:bakir_isik", "Bakır ışık", R.drawable.duvar_bakir_isik),
    }

    fun builtin(key: String): Builtin? = Builtin.entries.find { it.key == key }

    /** Yerleşik görsel; zaten bu ekrana göre üretildiği için ayrıca karartılmaz. */
    fun loadBuiltin(context: Context, b: Builtin, sample: Int = 1): Loaded? = runCatching {
        val o = BitmapFactory.Options().apply { inSampleSize = sample; inScaled = false }
        Loaded(BitmapFactory.decodeResource(context.resources, b.res, o)!!.asImageBitmap(), 0f)
    }.onFailure { Log.w(TAG, "yerleşik görsel açılamadı: $it") }.getOrNull()

    private const val TAG = "Wallpapers"
    private const val MAX_SIDE = 1920
    private val types = setOf("jpg", "jpeg", "png", "webp")

    /** Görsel, yazılar okunsun diye üstüne gereken karartma (0–0,5) ve sol yarı ([side]) ya da saatin köşesi ([clock]) kalabalıksa oranın ek karartması. */
    class Loaded(val image: ImageBitmap, val dim: Float, val side: Float = 0f, val clock: Float = 0f)

    private fun dir(context: Context): File? = context.getExternalFilesDir("duvar-kagitlari")

    /** "2-…" "10-…"dan önce gelir. */
    internal val byNumber = compareBy<String>({ it.takeWhile(Char::isDigit).toLongOrNull() ?: Long.MAX_VALUE }, { it })

    fun list(context: Context): List<String> =
        dir(context)?.listFiles()?.filter { it.isFile && it.extension.lowercase() in types }?.map { it.name }?.sortedWith(byNumber).orEmpty()

    /** Seçilen görseli küçültüp klasöre yazar; dosya adını döndürür, görsel okunamazsa null. */
    fun add(context: Context, uri: Uri): String? = runCatching {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val long = maxOf(info.size.width, info.size.height)
                if (long > MAX_SIDE) d.setTargetSize(
                    (info.size.width * MAX_SIDE / long).coerceAtLeast(1), (info.size.height * MAX_SIDE / long).coerceAtLeast(1),
                )
            }
        } else context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }!!
        val file = File(dir(context)!!, "ek-${System.currentTimeMillis()}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        file.name
    }.onFailure { Log.w(TAG, "görsel eklenemedi: $it") }.getOrNull()

    fun remove(context: Context, name: String) {
        if (name in list(context)) File(dir(context), name).delete()
    }

    /** Görseli uzun kenarı en az [side] kalacak kadar küçülterek açar. */
    fun load(context: Context, name: String, side: Int = MAX_SIDE): Loaded? = runCatching {
        if (name !in list(context)) return null
        val path = File(dir(context), name).path
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        val long = maxOf(o.outWidth, o.outHeight)
        o.inSampleSize = 1
        while (long / (o.inSampleSize * 2) >= side) o.inSampleSize *= 2
        o.inJustDecodeBounds = false
        val b = BitmapFactory.decodeFile(path, o) ?: return null
        val light = lightness(b)
        Loaded(b.asImageBitmap(), dimFor(light.average().toFloat()), sideFor(light), clockFor(light))
    }.onFailure { Log.w(TAG, "görsel açılamadı: $it") }.getOrNull()

    /** 32×18'e küçültülmüş görselin parlaklığı, 0–1. */
    private fun lightness(b: Bitmap): List<Float> {
        val s = Bitmap.createScaledBitmap(b, 32, 18, true)
        val px = IntArray(32 * 18).also { s.getPixels(it, 0, 32, 0, 0, 32, 18) }
        return px.map { (0.299f * (it shr 16 and 255) + 0.587f * (it shr 8 and 255) + 0.114f * (it and 255)) / 255f }
    }

    /** Sağ üstteki saatin arkası ne kadar parlaksa o köşe o kadar koyulaşır. */
    internal fun clockFor(light: List<Float>): Float {
        val corner = light.filterIndexed { i, _ -> i % 32 >= 25 && i / 32 < 4 }
        return ((corner.max() - 0.3f) * 1.2f).coerceIn(0f, 0.6f)
    }

    /** Sol yarıdaki (hız ve bilgilerin arkası) parlaklık dalgalanması arttıkça orası daha çok koyulaşır. */
    internal fun sideFor(light: List<Float>): Float {
        val left = light.filterIndexed { i, _ -> i % 32 < 15 }
        val mean = left.average()
        val spread = kotlin.math.sqrt(left.sumOf { (it - mean) * (it - mean) } / left.size).toFloat()
        return ((spread - 0.07f) * 3.4f).coerceIn(0f, 0.45f)
    }

    /** Koyu görsel olduğu gibi kalır, parlak olan yazılar okunacak kadar koyulaşır. */
    internal fun dimFor(brightness: Float): Float = ((brightness - 0.22f) * 0.9f).coerceIn(0f, 0.5f)
}

/** Seçili duvar kağıdı; seçilmemişse ya da açılamıyorsa null (şafak manzarası). */
@Composable
internal fun rememberWallpaper(): Wallpapers.Loaded? {
    val context = LocalContext.current
    val name = LocalStyle.current.wallpaper
    val loaded by produceState<Wallpapers.Loaded?>(null, name) {
        value = if (name.isEmpty()) null else withContext(Dispatchers.IO) {
            Wallpapers.builtin(name)?.let { Wallpapers.loadBuiltin(context, it) } ?: Wallpapers.load(context, name)
        }
    }
    return loaded
}

/** Ayarlar › Görünüm: Şafak'ın duvar kağıtları, sonda "Ekle". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WallpaperRow() {
    val c = LocalPano.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = LocalStyle.current.wallpaper
    var version by remember { mutableIntStateOf(0) }
    val names = remember(version) { Wallpapers.list(context) }
    fun use(name: String) = Settings.update { it.copy(wallpaper = name) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val name = withContext(Dispatchers.IO) { Wallpapers.add(context, uri) }
            if (name != null) { version++; use(name) } else Toast.makeText(context, "Bu görsel açılamadı", Toast.LENGTH_SHORT).show()
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Duvar kağıdı", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (current in names) Box(
                Modifier.height(56.dp).clip(corner(Corner.Control, 28.dp)).clickable(role = Role.Button) {
                    Wallpapers.remove(context, current); use(""); version++
                }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Seçileni sil", color = c.secondary, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp)) {
            WallpaperTile(painterResource(R.drawable.safak_zemin), "Şafak", current !in names && Wallpapers.builtin(current) == null) { use("") }
            Wallpapers.Builtin.entries.forEach { b ->
                key(b) {
                    val thumb by produceState<ImageBitmap?>(null, b) { value = withContext(Dispatchers.IO) { Wallpapers.loadBuiltin(context, b, 8)?.image } }
                    WallpaperTile(thumb?.let { BitmapPainter(it) }, b.label, b.key == current) { use(b.key) }
                }
            }
            names.forEach { name ->
                key(name) {
                    val thumb by produceState<ImageBitmap?>(null, name) { value = withContext(Dispatchers.IO) { Wallpapers.load(context, name, 240)?.image } }
                    WallpaperTile(thumb?.let { BitmapPainter(it) }, name.substringBeforeLast('.'), name == current) { use(name) }
                }
            }
            Box(
                Modifier.size(160.dp, 90.dp).clip(corner(Corner.Control, 18.dp)).background(c.raised).clickable(role = Role.Button) {
                    runCatching { picker.launch("image/*") }
                        .onFailure { Toast.makeText(context, "Bu cihazda görsel seçici yok", Toast.LENGTH_SHORT).show() }
                }.semantics { contentDescription = "Duvar kağıdı ekle" },
                contentAlignment = Alignment.Center,
            ) { Icon(PanoIcons.Plus, contentDescription = null, tint = c.text, modifier = Modifier.size(34.dp)) }
        }
    }
}

@Composable
private fun WallpaperTile(painter: Painter?, label: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalPano.current
    val shape = corner(Corner.Control, 18.dp)
    Box(
        Modifier.size(160.dp, 90.dp).clip(shape).background(c.raised)
            .border(if (on) 4.dp else 1.dp, if (on) activeColor() else c.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Duvar kağıdı: $label"; selected = on },
    ) {
        if (painter != null) Image(
            painter, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().padding(if (on) 4.dp else 0.dp).clip(shape),
        )
    }
}
