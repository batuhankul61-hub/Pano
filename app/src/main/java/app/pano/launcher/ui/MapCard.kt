package app.pano.launcher.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.view.ViewGroup
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.pano.launcher.Launch
import app.pano.launcher.settings.LocalStyle
import app.pano.launcher.settings.MapContrast
import app.pano.launcher.settings.MapNightStyle
import app.pano.launcher.settings.MapStyle
import app.pano.launcher.settings.RouteColor
import app.pano.launcher.settings.Settings
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.SymbolLayer
import app.pano.launcher.ui.theme.linkColor
import app.pano.launcher.ui.theme.Accent
import app.pano.launcher.ui.theme.LocalPano
import app.pano.launcher.ui.theme.TitanPano
import androidx.compose.runtime.collectAsState
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.navigation.Route
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.android.location.LocationComponent
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.OnLocationCameraTransitionListener
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/** OpenFreeMap stilleri: ücretsiz, API anahtarı gerekmez, veriler OpenStreetMap'ten. */
// Gündüz ve gece stilleri Ayarlar > Harita'dan seçiliyor (MapStyle, MapNightStyle).

/** Konum henüz bilinmiyorsa gösterilecek yer. */
private val FALLBACK = LatLng(41.0082, 28.9784)

internal fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
fun MapCard(modifier: Modifier) {
    val context = LocalContext.current
    val colors = LocalPano.current
    var locationGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        locationGranted = hasLocationPermission(context)
    }

    Box(
        modifier.surface(RoundedCornerShape(30.dp), if (colors.isDark) Color(0xFF16181C) else Color(0xFFE8E8ED), colors.isDark, colors.hairline),
    ) {
        LiveMap(Modifier.fillMaxSize(), dark = colors.isDark, showLocation = locationGranted)

        // Harita kartı sadece önizleme; dokununca tam navigasyon uygulaması açılır.
        // Navigasyon uygulaması kartın kendisinden büyüyerek açılır.
        val mapSrc = rememberLaunchSource()
        Box(Modifier.fillMaxSize().launchSource(mapSrc).clickable(role = Role.Button) { Launch.maps(context, mapSrc.anchor()) })

        // OpenStreetMap lisansı gereği harita verisinin kaynağı görünür olmalı.
        Text(
            "© OpenFreeMap © OpenMapTiles © OpenStreetMap",
            color = colors.secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 14.dp),
        )

        if (!locationGranted) {
            Row(
                Modifier.align(Alignment.TopEnd).padding(16.dp).height(44.dp).clip(RoundedCornerShape(22.dp))
                    .background(colors.glass)
                    .clickable(role = Role.Button) {
                        permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(PanoIcons.Location, contentDescription = null, tint = linkColor(), modifier = Modifier.size(20.dp))
                Text("Konumumu göster", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }

        Row(
            Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().height(76.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.glass)
                .padding(start = 14.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(colors.raised), contentAlignment = Alignment.Center) {
                Icon(PanoIcons.Navigation, contentDescription = null, tint = colors.text, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Navigasyon", color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (locationGranted) "Rota için dokun" else "Konum izni verilmedi",
                    color = colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                )
            }
            Box(
                Modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(colors.text)
                    .clickable(role = Role.Button) { Launch.maps(context, mapSrc.anchor()) }.padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Başla", color = colors.inverseText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Uygulama boyunca yaşayan tek harita. Eskiden ana ekrandan her çıkışta harita yok edilip dönüşte
 * stil ve karolar baştan yükleniyordu; bu ekran geçişlerinde 100+ ms takılmaya yol açıyordu.
 * Artık harita bir kez oluşturuluyor, ekranlar arasında yalnızca yerinden alınıp geri takılıyor.
 */
class MapHolder internal constructor(val view: MapView) {
    internal var map: MapLibreMap? = null
    internal var styleUrl: String? = null
    internal var locationRequested = false
    internal var locationOn = false
    /** Kameranın en son hangi navigasyon aşamasına göre ayarlandığı (aynı aşamada tekrar ayarlanmasın). */
    internal var cameraPhase: String? = null
    /** Kaydırma / yakınlaştırma jestleri açık mı (yalnızca Ufuk düzeninde). */
    internal var interactive = false
    internal var gestureListenerAdded = false
    /** Gece stili yarım kaldıysa yeniden yükler (bkz. LiveMap); gerekmiyorsa null. */
    internal var restyle: (() -> Unit)? = null
    /** İlk stil yüklendi mi; öncesinde harita açık renk boş zemindir. */
    internal val ready = mutableStateOf(false)
    /** Son kullanılan kenar boşlukları; "Ortala" kamerayı bunlarla yeniden kurar. */
    internal var lastBottomInset = 0.33f
    internal var lastEndInset = 0f
    /** Harita ufka uzanan eğik zemin olarak çiziliyor (Gece Ufku). */
    internal var horizon = false
    /** Haritanın solunda panellerin kapladığı pay (oran); araç görünen kısmın ortasına kayar. */
    internal var startInset = 0f
    /** GPS'in bildirdiği gidiş yönü (derece); araç hareket etmeden bilinmez. */
    internal val heading = mutableStateOf<Float?>(null)
    /** Haritaya iletilen son konum. */
    internal val position = mutableStateOf<LatLng?>(null)
    /** Kullanıcı haritayı elle kaydırdı ya da yakınlaştırdı: kamera aracı izlemiyor. */
    internal val freeCamera = mutableStateOf(false)
    internal val locationActive = mutableStateOf(false)
    /** Haritada uzun basılan nokta (yalnızca jestler açıkken). */
    internal val pressed = mutableStateOf<LatLng?>(null)
    /** Kamera her kıpırdadığında artar; uzun basılan noktanın iğnesi yerini buna göre günceller. */
    internal val cameraTick = androidx.compose.runtime.mutableIntStateOf(0)
}

/**
 * Harita düğmeleri için: yakınlaştır / uzaklaştır ve "Ortala". Araç izlenirken düğmeyle
 * yakınlaştırmak izlemeyi bozmaz; parmakla kaydırmak ya da sıkıştırmak bozar.
 */
class MapControls internal constructor(private val holder: MapHolder) {
    /** Harita elle oynatıldı mı (Ortala düğmesi bunu gösterir). */
    val isFree: Boolean get() = holder.freeCamera.value

    /** Konum katmanı açık mı (izin var ve harita aracı izleyebiliyor). */
    val hasLocation: Boolean get() = holder.locationActive.value

    /** Gidiş yönü (derece, kuzey = 0); bilinmiyorsa null. */
    /** Haritanın ilk stili yüklendi mi. */
    val ready: Boolean get() = holder.ready.value

    val heading: Float? get() = holder.heading.value

    /** Son bilinen konum; yoksa null. */
    val position: LatLng? get() = holder.position.value

    fun zoomIn() = zoom(1.0)
    fun zoomOut() = zoom(-1.0)

    private fun zoom(delta: Double) {
        val map = holder.map ?: return
        val target = (map.cameraPosition.zoom + delta).coerceIn(3.0, 19.0)
        val location = if (holder.locationOn) map.locationComponent else null
        if (location != null && location.cameraMode != CameraMode.NONE) {
            location.zoomWhileTracking(target, 300)
        } else {
            map.animateCamera(CameraUpdateFactory.zoomTo(target), 300)
        }
    }

    fun recenter() = recenterMap(holder)

    /**
     * Araç izlenirken yakınlığı değiştirir (hıza göre otomatik yakınlık için). Harita elle
     * oynatıldıysa ya da izleme yoksa bir şey yapmaz.
     */
    fun setTrackingZoom(zoom: Double) {
        val map = holder.map ?: return
        if (holder.freeCamera.value || !holder.locationOn) return
        val location = map.locationComponent
        if (location.cameraMode == CameraMode.NONE) return
        if (kotlin.math.abs(map.cameraPosition.zoom - zoom) < 0.2) return
        location.zoomWhileTracking(zoom, 1_500)
    }

    /** Uzun basılan nokta; yoksa null. */
    val pressed: LatLng? get() = holder.pressed.value

    fun clearPressed() { holder.pressed.value = null }

    /**
     * [point]'in harita görünümündeki yeri (piksel). Okurken kamera sayacını da okur; böylece
     * harita kayınca çağıran yeniden çizilir.
     */
    fun screenPosition(point: LatLng): android.graphics.PointF? {
        holder.cameraTick.intValue
        return holder.map?.projection?.toScreenLocation(point)
    }
}

@Composable
internal fun rememberMapControls(): MapControls {
    val holder = checkNotNull(LocalMapHolder.current) { "rememberMapControls, ProvideMapHolder içinde kullanılmalı" }
    return remember(holder) { MapControls(holder) }
}

/** Kamerayı navigasyon durumuna göre yeniden kurar (araç takibi / rota önizlemesi). */
private fun recenterMap(holder: MapHolder) {
    val map = holder.map ?: return
    holder.cameraPhase = null
    val s = PanoNav.state.value
    applyNavCamera(holder, map, holder.view, s?.route, s?.phase, holder.lastBottomInset, holder.lastEndInset)
}

private val LocalMapHolder = staticCompositionLocalOf<MapHolder?> { null }

/** Haritayı activity ömrü boyunca tutar; PanoApp tüm ekranları bununla sarar. */
@Composable
fun ProvideMapHolder(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember {
        MapLibre.getInstance(context)
        MapHolder(MapView(context).apply { onCreate(null) })
    }
    val mapView = holder.view

    DisposableEffect(lifecycleOwner, mapView) {
        var started = false
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!started) { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> if (!resumed) { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> if (resumed) { mapView.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> if (started) { mapView.onStop(); started = false }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    CompositionLocalProvider(LocalMapHolder provides holder, content = content)
}

/** Paylaşılan haritayı bu karta yerleştirir. Stil ve konum katmanı yalnızca gerçekten değişince yeniden kurulur. */
@Composable
internal fun LiveMap(
    modifier: Modifier,
    dark: Boolean,
    showLocation: Boolean,
    bottomInset: Float = 0.33f,
    endInset: Float = 0f,
    /** Kaydırma ve sıkıştırarak yakınlaştırma. Kapalıyken harita yalnızca gösterir (Klasik, CarPlay). */
    interactive: Boolean = false,
    /** Eğik, gidiş yönüne dönük, 3B binalı zemin haritası (Gece Ufku). */
    horizon: Boolean = false,
    /** Haritanın solunu örten panellerin payı (oran); yalnızca [horizon] ile. */
    startInset: Float = 0f,
    /** Araç okunun boyu (1 = varsayılan). Sürücü göstergesinde ok küçük ekranda fazla büyük kalıyordu. */
    puckScale: Float = 1f,
    /** Kendi gece şehri olmayan temalarda da gece şehri (Titan'ın nötr çelik grisi) çiz: göstergede düz koyu stil seçilmiyor. */
    cityFallback: Boolean = false,
) {
    val context = LocalContext.current
    val holder = checkNotNull(LocalMapHolder.current) { "LiveMap, ProvideMapHolder içinde kullanılmalı" }
    val mapView = holder.view

    // Harita hazır olup konum katmanı açıldığında dolar; konum güncellemeleri buraya iletilir.
    var locationMap by remember { mutableStateOf(if (holder.locationOn) holder.map else null) }

    val settings = LocalStyle.current
    // Kendi gece haritası olan temalarda (`nightOnly`) harita stili seçimi geçerli değil.
    val ownMap = settings.look.nightOnly || cityFallback
    val styleUrl = when {
        ownMap -> MapNightStyle.Dark.url
        dark -> settings.mapNight.url
        else -> settings.map.dayUrl
    }
    // Temanın harita zemini yalnızca sade stillerde; Renkli/Parlak/Lacivert seçildiyse kendi rengi kalır.
    val pano = LocalPano.current
    val plain = ownMap || if (dark) settings.mapNight == MapNightStyle.Dark else settings.map == MapStyle.Clean
    val land = (pano.map ?: TitanPano.map.takeIf { cityFallback })?.takeIf { plain }
    val water = land?.let { lerp(it, pano.accent ?: it, 0.22f) }
    // Gece Ufku paleti dikeyde de aynı gece şehri renklerini kullanır; ufka uzanan kamera yalnız yatayda.
    val night = when {
        !dark -> null
        pano.horizon -> HorizonCity
        pano.panorama -> PanoramaCity
        pano.hyper -> HyperCity
        pano.alloy -> AlloyCity
        pano.titan -> TitanCity
        pano.dawn -> DawnCity
        pano.clear && land != null -> ClearCity
        cityFallback -> TitanCity
        else -> null
    }
    val look = MapLook(
        dark, settings.mapContrast == MapContrast.High,
        settings.mapText.scale, land?.toArgb(), water?.toArgb(),
        night = night,
    )
    // Stil ve görünüm ayarı birlikte anahtar: biri değişince stil yeniden yüklenip ayar uygulanır.
    val styleKey = "$styleUrl|$look|$puckScale"
    val routeColor = settings.routeColor
    LaunchedEffect(locationMap) { holder.locationActive.value = locationMap != null }
    LaunchedEffect(styleKey, showLocation, bottomInset, endInset, interactive, startInset) {
        mapView.getMapAsync { map ->
            holder.map = map
            holder.interactive = interactive
            holder.lastBottomInset = bottomInset
            holder.lastEndInset = endInset
            if (holder.horizon != horizon || holder.startInset != startInset) {
                holder.horizon = horizon
                holder.startInset = startInset
                holder.cameraPhase = null // eğim ve yakınlık yeni görünüme göre yeniden kurulsun
            }
            map.uiSettings.apply {
                setAllGesturesEnabled(interactive)
                if (interactive) {
                    // Araçta döndürme ve eğme kafa karıştırır; yalnızca kaydırma ve yakınlaştırma.
                    isRotateGesturesEnabled = false
                    isTiltGesturesEnabled = false
                }
                isLogoEnabled = false
                isCompassEnabled = false
                // Atıf yazısını kartın köşesinde kendimiz gösteriyoruz (MapCard).
                isAttributionEnabled = false
            }
            // Kartın altındaki panel haritanın bir kısmını kapatıyor; merkezi görünen kısma kaydır.
            // Yeniden takılan harita henüz ölçülmemiş olabilir, bu yüzden yerleşimden sonra ayarlanıyor.
            mapView.post {
                val preview = PanoNav.state.value?.phase == NavPhase.Preview
                val top = if (horizon && !preview) mapView.height * (1f - bottomInset) * HORIZON_TOP_PADDING else 0f
                val start = if (horizon && !preview) mapView.width * startInset else 0f
                map.setPadding(start.toInt(), top.toInt(), (mapView.width * endInset).toInt(), (mapView.height * bottomInset).toInt())
                map.triggerRepaint() // yeniden takılan yüzey boş kalmasın
            }
            // Parmakla oynatılınca araç takibi bırakılır; "Ortala" geri getirir.
            if (!holder.gestureListenerAdded) {
                holder.gestureListenerAdded = true
                mapView.addOnDidFinishLoadingStyleListener { mapView.post { holder.restyle?.invoke() } }
                map.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE && holder.interactive) {
                        holder.freeCamera.value = true
                        if (holder.locationOn) map.locationComponent.cameraMode = CameraMode.NONE
                    }
                }
                // Uzun basınca seçilen nokta (Ufuk: "Buraya git").
                map.addOnMapLongClickListener { point ->
                    if (!holder.interactive) return@addOnMapLongClickListener false
                    holder.pressed.value = point
                    true
                }
                // İğne varken kamera hareketini Compose'a bildir; yoksa boşuna yeniden çizim olmasın.
                map.addOnCameraMoveListener { if (holder.pressed.value != null) holder.cameraTick.intValue++ }
            }
            if (!interactive) holder.pressed.value = null
            // Elle oynatılmış harita, jestsiz bir düzene geçilince kendiliğinden ortalanır.
            if (!interactive && holder.freeCamera.value) mapView.post { recenterMap(holder) }
            if (map.cameraPosition.zoom < 3) {
                map.cameraPosition = CameraPosition.Builder().target(FALLBACK).zoom(13.0).build()
            }
            if (holder.styleUrl == styleKey && holder.locationRequested == showLocation) {
                if (holder.locationOn) locationMap = map
                return@getMapAsync
            }
            holder.styleUrl = styleKey
            holder.locationRequested = showLocation
            holder.locationOn = false
            locationMap = null
            val onStyle = Style.OnStyleLoaded { style ->
                holder.ready.value = true
                applyLook(style, look)
                if (showLocation && enableLocation(context, map, style, night?.arrow, puckScale)) {
                    holder.locationOn = true
                    locationMap = map
                }
                // Stil değişince katmanlar silinir; rota varsa yeniden çiz.
                drawRoute(style, PanoNav.state.value?.route, Settings.state.value.routeColor, night)
                holder.cameraPhase = null
                // Konum yokken aşağıdaki etki yeniden çalışmaz; eğim burada kurulur ya da ufuktan kalan eğim sıfırlanır.
                if (!holder.locationOn && (horizon || map.cameraPosition.tilt > 0)) mapView.post { recenterMap(holder) }
            }
            // Açılışta stil art arda iki kez istenebiliyor; ilkinin geciken "yüklendi" olayı geri çağrımı
            // harcarsa gece şehri uygulanmamış (gri) kalır. O zaman stil bir kez daha yüklenir.
            holder.restyle = if (look.night == null || look.land == null) null else {
                {
                    val style = map.style
                    if (style?.getSource("openmaptiles") != null && style.getLayer(BUILDINGS_3D) == null) {
                        holder.restyle = null
                        android.util.Log.i("PanoMap", "gece stili eksik, yeniden yükleniyor")
                        map.setStyle(Style.Builder().fromUri(styleUrl), onStyle)
                    }
                }
            }
            map.setStyle(Style.Builder().fromUri(styleUrl), onStyle)
        }
    }

    // Pano navigasyonu: rotayı çiz, önizlemede rotanın tamamını göster, yönlendirmede aracı izle.
    val nav by PanoNav.state.collectAsState()
    val route = nav?.route
    val phase = nav?.phase
    LaunchedEffect(route, phase, locationMap, endInset, routeColor, horizon, night, startInset) {
        mapView.getMapAsync { map ->
            val style = map.style?.takeIf { it.isFullyLoaded } ?: return@getMapAsync
            drawRoute(style, route, routeColor, night)
            applyNavCamera(holder, map, mapView, route, phase, bottomInset, endInset)
        }
    }

    // Konumu doğrudan Android'in GPS ve ağ kaynaklarından okuyoruz. Google servislerine
    // ihtiyaç duymadığı için Google Play olmayan araç ekranlarında da çalışır.
    val currentMap = locationMap
    DisposableEffect(currentMap) {
        if (currentMap == null) return@DisposableEffect onDispose {}
        val stop = startLocationUpdates(context) { location ->
            currentMap.locationComponent.forceLocationUpdate(location)
            holder.position.value = LatLng(location.latitude, location.longitude)
            // Dururken GPS yönü savrulur; yalnızca hareket hâlindeyken okunur, durunca son yön kalır.
            if (location.hasBearing() && location.speed > 1f) holder.heading.value = location.bearing
        }
        onDispose { stop() }
    }

    // Önceki karttan kalan üst görünümden ayırıp buraya tak.
    AndroidView(factory = { mapView.also { (it.parent as? ViewGroup)?.removeView(it) } }, modifier = modifier)
}

private const val ROUTE_SOURCE = "pano-route"
private const val ROUTE_CASING = "pano-route-casing"
private const val ROUTE_LINE = "pano-route-line"
/** MapLibre konum katmanının en alttaki katmanı; rota onun altına çizilir ki araç oku üstte kalsın. */
private const val LOCATION_BOTTOM_LAYER = "mapbox-location-shadow-layer"

/** Rotayı haritaya çizer; [route] null ise siler. */
private fun drawRoute(style: Style, route: Route?, color: RouteColor, night: CityPalette? = null) {
    if (route == null) {
        style.removeLayer(ROUTE_LINE)
        style.removeLayer(ROUTE_CASING)
        style.removeSource(ROUTE_SOURCE)
        return
    }
    // Gece temalarında rota sahnenin ışığı; kullanıcı başka renk seçtiyse onunki kalır.
    val own = night?.takeIf { color == RouteColor.Blue }
    val casingColor = own?.routeGlow ?: color.casing
    val lineColor = own?.route ?: color.line
    val line = LineString.fromLngLats(route.lats.indices.map { Point.fromLngLat(route.lons[it], route.lats[it]) })
    val source = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE)
    if (source != null) {
        source.setGeoJson(line)
        style.getLayer(ROUTE_CASING)?.setProperties(PropertyFactory.lineColor(casingColor))
        style.getLayer(ROUTE_LINE)?.setProperties(PropertyFactory.lineColor(lineColor))
        return
    }
    style.addSource(GeoJsonSource(ROUTE_SOURCE, line))
    val casing = LineLayer(ROUTE_CASING, ROUTE_SOURCE).withProperties(
        PropertyFactory.lineColor(casingColor),
        if (night != null) PropertyFactory.lineWidth(byZoom(10f, 38f)) else PropertyFactory.lineWidth(12f),
        PropertyFactory.lineBlur(if (night != null) 14f else 0f), // yola düşen yumuşak ışık
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )
    val top = LineLayer(ROUTE_LINE, ROUTE_SOURCE).withProperties(
        PropertyFactory.lineColor(lineColor),
        if (night != null) PropertyFactory.lineWidth(byZoom(5f, 18f)) else PropertyFactory.lineWidth(7f),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )
    if (style.getLayer(LOCATION_BOTTOM_LAYER) != null) {
        style.addLayerBelow(casing, LOCATION_BOTTOM_LAYER)
        style.addLayerAbove(top, ROUTE_CASING)
    } else {
        style.addLayer(casing)
        style.addLayer(top)
    }
}

/** Kuş bakışı önizlemede ince, araca yakınken geniş çizgi. */
private fun byZoom(far: Float, near: Float) = Expression.interpolate(
    Expression.linear(), Expression.zoom(), Expression.stop(12f, far), Expression.stop(16.5f, near),
)

/** Haritanın okunabilirlik ayarları (Ayarlar > Harita). */
private data class MapLook(
    val dark: Boolean, val highContrast: Boolean, val textScale: Float,
    /** Temanın kara ve su rengi (ARGB); null = stilin kendi rengi. */
    val land: Int? = null, val water: Int? = null,
    /** Gece temasının şehir renkleri ve 3B binaları; null = yok. */
    val night: CityPalette? = null,
)

/** 3B binalı gece şehrinin renkleri (temaya göre). */
private data class CityPalette(
    val casing: String, val motorway: String, val major: String, val minor: String, val path: String, val rail: String,
    val waterway: String, val water: String, val park: String, val label: String, val labelHalo: String,
    val building: String, val buildingOpacity: Float,
    /** Binalar tek yönden aydınlanır: çatı parlak, yüzler koyu (blok görünümü). */
    val sideLight: Boolean,
    val route: String, val routeGlow: String,
    /** Araç oku; null = MapLibre'nin kendi oku. */
    val arrow: Int? = null,
)

private val HorizonCity = CityPalette(
    casing = "#0C1B2B", motorway = "#6E9CC4", major = "#4F7FA8", minor = "#2A4F70", path = "#12263A", rail = "#16293D",
    waterway = "#12304A", water = "#0F2B45", park = "#0A2229", label = "#9DB4CA", labelHalo = "#07121E",
    building = "#152C44", buildingOpacity = 0.8f, sideLight = false, route = "#FFB47A", routeGlow = "#7A4A26",
)

/** Panoramik: neredeyse siyah zeminde lacivert yollar, açık mavi çatılı bloklar, parlak mavi rota. */
private val PanoramaCity = CityPalette(
    casing = "#081226", motorway = "#2C5C9C", major = "#1D3F70", minor = "#142B4C", path = "#0C1A30", rail = "#0F2038",
    waterway = "#0B2546", water = "#08203F", park = "#07172A", label = "#8FA9C8", labelHalo = "#050B16",
    building = "#203C68", buildingOpacity = 0.94f, sideLight = true, route = "#4DB8FF", routeGlow = "#1456E0",
    arrow = app.pano.launcher.R.drawable.ic_panorama_arrow,
)

/** HyperX: renksiz antrasit bloklar ve gri yollar; su da nötr (kırmızıyla karışınca kahverengi oluyordu), tek renk kırmızı rota. */
private val HyperCity = CityPalette(
    casing = "#0D0E12", motorway = "#5A5D69", major = "#424550", minor = "#2A2C34", path = "#191A20", rail = "#1C1D23",
    waterway = "#14171D", water = "#12151B", park = "#0E1013", label = "#9A9CA8", labelHalo = "#08080B",
    building = "#30323B", buildingOpacity = 0.94f, sideLight = true, route = "#FF2A45", routeGlow = "#B00020",
    arrow = app.pano.launcher.R.drawable.ic_hyper_arrow,
)

/** Kızıl Alaşım: sıcak grafit bloklar, altın rota. Kızıl yalnızca levhalarda; harita çamurlaşmasın. */
private val AlloyCity = CityPalette(
    casing = "#0F0D0E", motorway = "#7A6A50", major = "#544C44", minor = "#332F2E", path = "#1D1A1A", rail = "#211E1E",
    waterway = "#16181B", water = "#131518", park = "#111010", label = "#B3A69C", labelHalo = "#0A0808",
    building = "#383233", buildingOpacity = 0.94f, sideLight = true, route = "#FFC65C", routeGlow = "#8A5A12",
    arrow = app.pano.launcher.R.drawable.ic_alloy_arrow,
)

/** Titan: açık çelik grisi bloklar ve yollar, buz mavisi rota. */
private val TitanCity = CityPalette(
    casing = "#141A1E", motorway = "#8C9BA5", major = "#667580", minor = "#3F4A52", path = "#252D32", rail = "#2A3237",
    waterway = "#1F333E", water = "#1B2E38", park = "#1A2222", label = "#BBC7CF", labelHalo = "#12171B",
    building = "#4A565E", buildingOpacity = 0.9f, sideLight = true, route = "#A5E1FF", routeGlow = "#2F7EA6",
    arrow = app.pano.launcher.R.drawable.ic_titan_arrow,
)

/** Şafak: lacivert zeminde mavi-gri yollar, açık mavi rota. */
private val DawnCity = CityPalette(
    casing = "#0A1026", motorway = "#7C93DC", major = "#5468AC", minor = "#34437A", path = "#1A2348", rail = "#1E2850",
    waterway = "#12295C", water = "#0F2350", park = "#0C1C30", label = "#B4C1E8", labelHalo = "#070B1E",
    building = "#1C2750", buildingOpacity = 0.85f, sideLight = true, route = "#8FB4FF", routeGlow = "#2F5BD0",
    arrow = app.pano.launcher.R.drawable.ic_titan_arrow,
)

/** Sade: siyah zeminde gri yollar, koyu lacivert su, beyaz rota. */
private val ClearCity = CityPalette(
    casing = "#050607", motorway = "#959BA3", major = "#737A82", minor = "#4B5157", path = "#2A2E32", rail = "#1E2124",
    waterway = "#122434", water = "#0E1D2B", park = "#0B100D", label = "#C3C7CC", labelHalo = "#000000",
    building = "#1A1D20", buildingOpacity = 0.6f, sideLight = false, route = "#FFFFFF", routeGlow = "#4A4F55",
)

/** Rota dışındaki yol katmanları değil (raylar, iskeleler, düşük yakınlıktaki silik yollar). */
private fun isRoadLayer(id: String) =
    listOf("rail", "pier", "ferry", "aeroway", "subtle", "area").none { id.contains(it) }

private fun c(hex: String) = Expression.color(android.graphics.Color.parseColor(hex))

/**
 * Yüklenen stile okunabilirlik ayarlarını uygular. OpenFreeMap'in gece stili yolları neredeyse
 * arka planla aynı tonda çiziyor; yüksek kontrastta yollar sınıfına göre belirgin renk alır,
 * yazılar zıt renkli kalın kenarlıkla çizilir. Bir katman beklenmedik biçimdeyse olduğu gibi bırakılır.
 */
private fun applyLook(style: Style, look: MapLook) {
    if (look.land != null && look.water != null) {
        tintGround(style, look.land, look.water, look.dark)
        look.night?.let { nightCity(style, it) }
    }
    if (!look.highContrast && look.textScale == 1f) return
    val d = look.dark
    for (layer in style.layers) runCatching {
        when (layer) {
            is LineLayer -> if (look.highContrast && layer.sourceLayer == "transportation" && isRoadLayer(layer.id)) {
                if (layer.id.contains("casing")) {
                    layer.setProperties(PropertyFactory.lineColor(if (d) "#3A3F47" else "#7D838C"), PropertyFactory.lineOpacity(1f))
                } else {
                    layer.setProperties(
                        PropertyFactory.lineColor(
                            Expression.match(
                                Expression.get("class"),
                                c(if (d) "#9AA0A8" else "#B9BEC6"),
                                Expression.stop("motorway", c(if (d) "#F0A23A" else "#E5821A")),
                                Expression.stop("trunk", c(if (d) "#E6CF78" else "#F2BE22")),
                                Expression.stop("primary", c(if (d) "#E6CF78" else "#F2BE22")),
                                Expression.stop("secondary", c(if (d) "#D2D6DC" else "#FFE68A")),
                                Expression.stop("tertiary", c(if (d) "#D2D6DC" else "#FFE68A")),
                                Expression.stop("path", c(if (d) "#6B7079" else "#C9CDD3")),
                            ),
                        ),
                        PropertyFactory.lineOpacity(1f),
                    )
                }
            }
            is SymbolLayer -> {
                if (look.textScale != 1f) scaleTextSize(layer, look.textScale)
                if (look.highContrast && !layer.id.contains("shield") && !layer.id.contains("way")) {
                    layer.setProperties(
                        PropertyFactory.textColor(if (d) "#F2F2F7" else "#111114"),
                        PropertyFactory.textHaloColor(if (d) "#000000" else "#FFFFFF"),
                        PropertyFactory.textHaloWidth(2f),
                        PropertyFactory.textHaloBlur(0f),
                    )
                }
            }
        }
    }
}

/** Kara, su ve binaları temanın rengine boyar; yollar ve yazılar stilin kendi renginde kalır. */
private fun tintGround(style: Style, land: Int, water: Int, dark: Boolean) {
    val building = lerp(Color(land), if (dark) Color.White else Color.Black, 0.06f).toArgb()
    for (layer in style.layers) runCatching {
        when (layer) {
            is BackgroundLayer -> layer.setProperties(PropertyFactory.backgroundColor(land))
            is FillLayer -> when {
                layer.sourceLayer == "water" -> layer.setProperties(PropertyFactory.fillColor(water))
                layer.id.contains("residential") || layer.id.contains("pier") ->
                    layer.setProperties(PropertyFactory.fillColor(land))
                layer.sourceLayer == "building" -> layer.setProperties(PropertyFactory.fillColor(building))
            }
        }
    }
}

/** Gece şehri: temanın renginde yollar, sönük yazılar, yakında 3B binalar. */
private fun nightCity(style: Style, p: CityPalette) {
    for (layer in style.layers) runCatching {
        when (layer) {
            is LineLayer -> when {
                layer.sourceLayer == "transportation" && isRoadLayer(layer.id) -> layer.setProperties(
                    PropertyFactory.lineColor(
                        when {
                            layer.id.contains("casing") -> p.casing
                            layer.id.contains("motorway") -> p.motorway
                            layer.id.contains("major") -> p.major
                            layer.id.contains("path") -> p.path
                            else -> p.minor
                        },
                    ),
                )
                layer.sourceLayer == "transportation" -> layer.setProperties(PropertyFactory.lineColor(p.rail))
                layer.sourceLayer == "waterway" -> layer.setProperties(PropertyFactory.lineColor(p.waterway))
            }
            is FillLayer -> when {
                layer.sourceLayer == "water" -> layer.setProperties(PropertyFactory.fillColor(p.water))
                layer.id.contains("park") || layer.id.contains("wood") -> layer.setProperties(PropertyFactory.fillColor(p.park))
                layer.sourceLayer == "building" -> layer.setProperties(PropertyFactory.visibility(Property.NONE))
            }
            is SymbolLayer -> layer.setProperties(
                PropertyFactory.textColor(p.label), PropertyFactory.textHaloColor(p.labelHalo), PropertyFactory.textHaloWidth(1.4f),
            )
        }
    }
    if (style.getSource("openmaptiles") == null || style.getLayer(BUILDINGS_3D) != null) return
    val buildings = FillExtrusionLayer(BUILDINGS_3D, "openmaptiles").apply {
        sourceLayer = "building"
        minZoom = 14f
        setProperties(
            PropertyFactory.fillExtrusionColor(p.building),
            PropertyFactory.fillExtrusionHeight(Expression.coalesce(Expression.get("render_height"), Expression.literal(6))),
            PropertyFactory.fillExtrusionBase(Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0))),
            PropertyFactory.fillExtrusionOpacity(p.buildingOpacity),
            PropertyFactory.fillExtrusionVerticalGradient(true),
        )
    }
    if (p.sideLight) runCatching {
        style.light?.apply {
            anchor = Property.ANCHOR_MAP
            setColor("#FFFFFF")
            intensity = 0.55f
            position = org.maplibre.android.style.light.Position(1.3f, 210f, 28f)
        }
    }
    // Yazılar ve rota binaların üstünde kalsın.
    val firstLabel = style.layers.firstOrNull { it is SymbolLayer && it.sourceLayer == "transportation_name" }
    if (firstLabel != null) style.addLayerBelow(buildings, firstLabel.id) else style.addLayer(buildings)
}

private const val BUILDINGS_3D = "pano-buildings-3d"

/** Ufuk görünümünde araç noktasının üstünde kalan pay (harita boyunun oranı); büyüdükçe görüş ufka yaklaşır. */
private const val HORIZON_TOP_PADDING = 0.62f

/** Ufuk görünümünde aracın yere bastığı nokta (harita boyunun oranı): üst boşlukla altın ortası. */
internal const val HORIZON_CAR_ANCHOR = (1f + HORIZON_TOP_PADDING) / 2f

/** MapLibre'nin izin verdiği en büyük eğim. */
private const val HORIZON_TILT = 60.0

/**
 * Yazı boyutunu büyütür. Boyut çoğunlukla yakınlığa göre değişen bir ifade; yakınlık ifadesi
 * başka bir ifadenin içine konamadığı için çarpım yerine ifadedeki çıktı sayıları büyütülür.
 */
private fun scaleTextSize(layer: SymbolLayer, scale: Float) {
    val size = layer.textSize
    if (!size.isExpression) {
        layer.setProperties(PropertyFactory.textSize((size.value ?: 16f) * scale))
        return
    }
    val json = com.google.gson.JsonParser.parseString(size.expression.toString()).asJsonArray
    val op = json[0].asString
    val firstOutput = when (op) { "interpolate" -> 4; "step" -> 2; else -> return }
    var i = firstOutput
    while (i < json.size()) {
        val v = json[i]
        if (v.isJsonPrimitive && v.asJsonPrimitive.isNumber) json.set(i, com.google.gson.JsonPrimitive(v.asFloat * scale))
        i += 2 // [.., girdi, çıktı, girdi, çıktı ..]
    }
    layer.setProperties(PropertyFactory.textSize(Expression.raw(json.toString())))
}

/**
 * Kamera: önizlemede rotanın tamamı, yönlendirmede araç arkadan ve yakından (gidiş yönüne dönük),
 * navigasyon yokken her zamanki kuzey yukarı takip. Yalnızca aşama değişince ayarlanır.
 */
private fun applyNavCamera(holder: MapHolder, map: MapLibreMap, view: MapView, route: Route?, phase: NavPhase?, bottomInset: Float, endInset: Float = 0f) {
    // endInset: haritanın sağında üstüne kart açılan kısım (oran); rota ve araç görünen kısma sığdırılır.
    val key = "${phase}-${route?.hashCode()}-$endInset-${holder.startInset}"
    val right = (view.width * endInset).toInt()
    if (holder.cameraPhase == key) return
    holder.cameraPhase = key
    holder.freeCamera.value = false
    val location = if (holder.locationOn) map.locationComponent else null
    val h = view.height
    if (holder.horizon) {
        applyHorizonCamera(map, location, view, route, phase, bottomInset, right, (view.width * holder.startInset).toInt())
        return
    }
    when {
        phase == NavPhase.Preview && route != null -> {
            location?.cameraMode = CameraMode.NONE
            location?.renderMode = RenderMode.NORMAL
            map.setPadding(0, 0, 0, (h * bottomInset).toInt())
            val bounds = LatLngBounds.Builder().apply { route.lats.indices.forEach { include(LatLng(route.lats[it], route.lons[it])) } }.build()
            val pad = (minOf(view.width, h) * 0.12f).toInt()
            map.easeCamera(CameraUpdateFactory.newLatLngBounds(bounds, pad, (h * 0.22f).toInt(), pad + right, pad + (h * bottomInset).toInt()), 600)
        }
        phase == NavPhase.Active && route != null -> {
            // Araç ekranın alt üçte birinde, önü görünsün; üstte manevra kartı var.
            map.setPadding(0, (h * 0.45f).toInt(), right, (h * bottomInset).toInt())
            location?.renderMode = RenderMode.GPS
            location?.track(CameraMode.TRACKING_GPS, zoom = 16.5, tilt = 45.0)
        }
        else -> {
            map.setPadding(0, 0, right, (h * bottomInset).toInt())
            location?.renderMode = RenderMode.NORMAL
            location?.track(CameraMode.TRACKING, zoom = 13.0, tilt = 0.0)
            if (location == null) map.easeCamera(CameraUpdateFactory.tiltTo(0.0))
        }
    }
}

/** Gece Ufku: önizlemede rotaya tepeden bakış; diğer her durumda aracın arkasından ufka doğru. */
private fun applyHorizonCamera(
    map: MapLibreMap, location: LocationComponent?, view: MapView, route: Route?, phase: NavPhase?, bottomInset: Float, right: Int, left: Int,
) {
    val h = view.height
    val bottom = (h * bottomInset).toInt()
    if (phase == NavPhase.Preview && route != null) {
        location?.cameraMode = CameraMode.NONE
        location?.renderMode = RenderMode.NORMAL
        map.setPadding(0, 0, 0, bottom)
        val bounds = LatLngBounds.Builder().apply { route.lats.indices.forEach { include(LatLng(route.lats[it], route.lons[it])) } }.build()
        val pad = (h * 0.14f).toInt()
        map.easeCamera(CameraUpdateFactory.newLatLngBounds(bounds, 0.0, 0.0, pad, pad, pad + right, pad + bottom), 600)
        return
    }
    map.setPadding(left, ((h - bottom) * HORIZON_TOP_PADDING).toInt(), right, bottom)
    val zoom = if (phase == NavPhase.Active) 17.0 else 16.3
    if (location == null) {
        val now = map.cameraPosition
        map.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(now).zoom(zoom).tilt(HORIZON_TILT).build()), 600)
        return
    }
    location.renderMode = RenderMode.GPS
    location.track(CameraMode.TRACKING_GPS, zoom, HORIZON_TILT)
}

/** Kamera modunu değiştirir; yakınlaştırma ve eğim geçiş bitince uygulanır (geçiş sırasında yok sayılıyor). */
private fun LocationComponent.track(mode: Int, zoom: Double, tilt: Double) {
    setCameraMode(mode, object : OnLocationCameraTransitionListener {
        override fun onLocationCameraTransitionFinished(cameraMode: Int) {
            zoomWhileTracking(zoom, 800)
            tiltWhileTracking(tilt, 800)
        }
        override fun onLocationCameraTransitionCanceled(cameraMode: Int) {}
    })
}

@SuppressLint("MissingPermission")
private fun enableLocation(context: Context, map: MapLibreMap, style: Style, arrow: Int?, scale: Float = 1f): Boolean {
    if (!hasLocationPermission(context)) return false
    return try {
        map.locationComponent.apply {
            activateLocationComponent(
                LocationComponentActivationOptions.builder(context, style)
                    .useDefaultLocationEngine(false)
                    .apply {
                        if (arrow != null || scale != 1f) locationComponentOptions(
                            LocationComponentOptions.builder(context)
                                .apply { if (arrow != null) gpsDrawable(arrow) }
                                .apply { if (scale != 1f) minZoomIconScale(0.6f * scale).maxZoomIconScale(scale) }
                                .build(),
                        )
                    }
                    .build(),
            )
            isLocationComponentEnabled = true
            cameraMode = CameraMode.TRACKING
            renderMode = RenderMode.NORMAL
        }
        true
    } catch (_: SecurityException) {
        false // İzin geri alındıysa harita konumsuz devam eder.
    }
}

/** GPS ve ağ konumunu dinler; dinlemeyi durduran bir fonksiyon döndürür. */
@SuppressLint("MissingPermission")
private fun startLocationUpdates(context: Context, onLocation: (Location) -> Unit): () -> Unit {
    val manager = context.getSystemService(LocationManager::class.java) ?: return {}
    if (!hasLocationPermission(context)) return {}
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

    // Hemen bir şey göstermek için en taze bilinen konumla başla.
    providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
        ?.let(onLocation)

    // Lambda olarak yazılmamalı: Android 10'da (araç) onProviderDisabled/Enabled/StatusChanged soyut;
    // GPS kapanınca çağrılıyor ve lambda bunları içermediği için Pano AbstractMethodError ile çöküyordu.
    val listener = object : LocationListener {
        override fun onLocationChanged(location: android.location.Location) = onLocation(location)
        @Deprecated("API 29") override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }
    providers.forEach { provider ->
        try {
            manager.requestLocationUpdates(provider, 1_000L, 5f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }
    return { manager.removeUpdates(listener) }
}
