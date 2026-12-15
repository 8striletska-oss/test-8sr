package info.sr8.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import mil.nga.grid.features.Bounds
import mil.nga.mgrs.MGRS
import mil.nga.mgrs.grid.GridType
import mil.nga.mgrs.gzd.GridZones
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory as PF
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point as GeoPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt

/** MGRS: перетворення координат (бібліотека NGA, працює без мережі). */
object Mgrs {
    fun format(lat: Double, lon: Double): String = try {
        val s = MGRS.from(lon, lat).coordinate(GridType.METER)
        // 36UXA1234567890 → 36U XA 12345 67890
        val m = Regex("^(\\d{1,2}[A-Z])([A-Z]{2})(\\d{5})(\\d{5})$").find(s)
        if (m != null) "${m.groupValues[1]} ${m.groupValues[2]} ${m.groupValues[3]} ${m.groupValues[4]}" else s
    } catch (_: Exception) { "%.5f, %.5f".format(lat, lon) }

    /** Розібрати MGRS (пробіли дозволені). Повертає (lat, lon) або null. */
    fun parse(text: String): Pair<Double, Double>? = try {
        val s = text.uppercase().replace(" ", "")
        if (!MGRS.isMGRS(s)) null else MGRS.parse(s).toPoint().let { it.latitude to it.longitude }
    } catch (_: Exception) { null }

    /** Лінії сітки для видимої області: (lon1, lat1, lon2, lat2). */
    fun gridLines(w: Double, s: Double, e: Double, n: Double, zoom: Double): List<DoubleArray> {
        val type = when {
            zoom >= 12.5 -> GridType.KILOMETER
            zoom >= 9.0 -> GridType.TEN_KILOMETER
            else -> return emptyList()
        }
        val bounds = Bounds.degrees(w, s, e, n)
        val out = ArrayList<DoubleArray>()
        try {
            for (zone in GridZones.getGridRange(bounds)) {
                val lines = zone.getLines(bounds, type) ?: continue
                for (l in lines) {
                    val a = l.point1; val b = l.point2
                    out += doubleArrayOf(a.longitude, a.latitude, b.longitude, b.latitude)
                    if (out.size > 3000) return out
                }
            }
        } catch (_: Exception) { }
        return out
    }
}

/** Стиль мапи. На тесті — OpenFreeMap; у проді підставимо свій сервер тайлів (MAP_STYLE під час збірки). */
val MapStyleUrl: String get() = BuildConfig.MAP_STYLE

data class MapPointUi(
    val id: String, val name: String, val lat: Double, val lon: Double,
    val kind: PType, val highlight: Boolean = false, val opacity: Float = 1f,
)

data class MapArrowUi(
    val id: String, val fromLat: Double, val fromLon: Double, val toLat: Double, val toLon: Double,
    val color: Color, val opacity: Float = 1f, val dashed: Boolean = false,
    /** Рядки підпису (позивні) і нижній рядок (час). null — без підпису. */
    val label: List<String>? = null, val sub: String = "",
    /** Кружечок із кількістю людей (коли підписи сховані). */
    val badge: Int? = null,
    val bend: Double = 0.28,
)

data class MapRingUi(val lat: Double, val lon: Double, val color: Color)

/** Квадратична крива між двома точками (у локальній площині). */
private fun curve(a: MapArrowUi, n: Int = 28): List<DoubleArray> {
    val k = cos(Math.toRadians((a.fromLat + a.toLat) / 2))
    val x0 = a.fromLon * k; val y0 = a.fromLat; val x1 = a.toLon * k; val y1 = a.toLat
    val dx = x1 - x0; val dy = y1 - y0; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-9)
    // Нормаль праворуч від напрямку руху.
    val cx = (x0 + x1) / 2 + dy / d * a.bend * d
    val cy = (y0 + y1) / 2 - dx / d * a.bend * d
    return (0..n).map { i ->
        val t = i.toDouble() / n
        val x = (1 - t) * (1 - t) * x0 + 2 * (1 - t) * t * cx + t * t * x1
        val y = (1 - t) * (1 - t) * y0 + 2 * (1 - t) * t * cy + t * t * y1
        doubleArrayOf(x / k, y, t)
    }
}

private fun bearing(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
    val k = cos(Math.toRadians((aLat + bLat) / 2))
    return Math.toDegrees(atan2((bLon - aLon) * k, bLat - aLat))
}

/** Картинки для мапи: підписи-плашки, назви точок, лічильники, наконечник стрілки. */
private object MapBitmaps {
    fun head(density: Float): Bitmap {
        val s = (18 * density).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        val path = Path().apply { moveTo(s / 2f, 0f); lineTo(s.toFloat(), s.toFloat()); lineTo(s / 2f, s * 0.72f); lineTo(0f, s.toFloat()); close() }
        c.drawPath(path, p)
        return bmp
    }

    fun pill(lines: List<String>, sub: String, color: Int, density: Float): Bitmap {
        val main = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFE6EDF3.toInt(); textSize = 11.5f * density; typeface = Typeface.DEFAULT_BOLD }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = 10.5f * density; typeface = Typeface.DEFAULT_BOLD }
        val padX = 8 * density; val padY = 5 * density; val lh = 14 * density
        val w = (lines.maxOfOrNull { main.measureText(it) } ?: 0f).coerceAtLeast(if (sub.isNotEmpty()) small.measureText(sub) else 0f) + padX * 2
        val h = lh * (lines.size + if (sub.isNotEmpty()) 1 else 0) + padY * 2
        val bmp = Bitmap.createBitmap(w.toInt() + 2, h.toInt() + 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = RectF(1f, 1f, w, h)
        c.drawRoundRect(r, 7 * density, 7 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xEB0D1117.toInt() })
        c.drawRoundRect(r, 7 * density, 7 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 1.4f * density })
        var y = padY + lh * 0.78f
        lines.forEach { c.drawText(it, (w - main.measureText(it)) / 2, y, main); y += lh }
        if (sub.isNotEmpty()) c.drawText(sub, (w - small.measureText(sub)) / 2, y, small)
        return bmp
    }

    fun name(text: String, color: Int, density: Float): Bitmap {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = 13f * density; typeface = Typeface.DEFAULT_BOLD }
        val halo = Paint(p).apply { this.color = 0xFF0D1117.toInt(); style = Paint.Style.STROKE; strokeWidth = 4f * density; strokeJoin = Paint.Join.ROUND }
        val w = p.measureText(text) + 8 * density; val h = 20 * density
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawText(text, 4 * density, 15 * density, halo)
        c.drawText(text, 4 * density, 15 * density, p)
        return bmp
    }

    fun badge(n: Int, color: Int, density: Float): Bitmap {
        val s = (22 * density).toInt()
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawCircle(s / 2f, s / 2f, s / 2f - 1.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFF0D1117.toInt() })
        c.drawCircle(s / 2f, s / 2f, s / 2f - 1.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 2f * density })
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFE6EDF3.toInt(); textSize = 11.5f * density; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        c.drawText("$n", s / 2f, s / 2f + 4 * density, p)
        return bmp
    }
}

private fun Color.hex(): String = "#%06X".format(0xFFFFFF and toArgb())

private fun pointFeature(lat: Double, lon: Double, f: Feature.() -> Unit): Feature =
    Feature.fromGeometry(GeoPoint.fromLngLat(lon, lat)).apply(f)

/**
 * Справжня мапа (MapLibre). Точки, вигнуті стрілки з підписами, кільця зустрічей, сітка MGRS.
 * onMapClick — тап по порожньому місцю, onPointClick — тап по точці.
 */
@Composable
fun MissionMap(
    points: List<MapPointUi>,
    arrows: List<MapArrowUi>,
    rings: List<MapRingUi>,
    fitKey: Any,
    showGrid: Boolean,
    bottomPaddingDp: Int,
    onMapClick: ((Double, Double) -> Unit)?,
    onPointClick: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var cameraTick by remember { mutableStateOf(0) }
    val clickMap by rememberUpdatedState(onMapClick)
    val clickPoint by rememberUpdatedState(onPointClick)

    DisposableEffect(lifecycle, mapView) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        // Новий спостерігач одразу отримує ON_START/ON_RESUME для поточного стану.
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            val st = lifecycle.currentState
            if (st.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (st.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }

    DisposableEffect(mapView) {
        mapView.getMapAsync { m ->
            m.uiSettings.isLogoEnabled = false
            m.uiSettings.isCompassEnabled = true
            m.uiSettings.setCompassMargins(0, (110 * density).toInt(), (16 * density).toInt(), 0)
            m.setStyle(Style.Builder().fromUri(MapStyleUrl)) { s ->
                setupLayers(s, density)
                style = s
                map = m
            }
            m.addOnCameraIdleListener { cameraTick++ }
            m.addOnMapClickListener { ll ->
                val pt = m.projection.toScreenLocation(ll)
                val r = 24 * density
                val hits = m.queryRenderedFeatures(RectF(pt.x - r, pt.y - r, pt.x + r, pt.y + r), "pts")
                val id = hits.firstOrNull()?.getStringProperty("id")
                val onPoint = clickPoint
                val onMap = clickMap
                if (id != null && onPoint != null) { onPoint(id); true }
                else if (onMap != null) { onMap(ll.latitude, ll.longitude); true }
                else false
            }
        }
        onDispose { }
    }

    // Дані на мапі.
    LaunchedEffect(style, points, arrows, rings) {
        val s = style ?: return@LaunchedEffect
        val lines = ArrayList<Feature>(); val heads = ArrayList<Feature>(); val labels = ArrayList<Feature>()
        arrows.forEach { a ->
            val c = curve(a)
            val body = c.filter { it[2] in 0.07..0.88 }
            val col = a.color.hex()
            lines += Feature.fromGeometry(LineString.fromLngLats(body.map { GeoPoint.fromLngLat(it[0], it[1]) })).apply {
                addStringProperty("color", col); addNumberProperty("op", a.opacity); addBooleanProperty("dash", a.dashed)
            }
            val tip = c.first { it[2] >= 0.88 }; val pre = c.last { it[2] <= 0.8 }
            heads += pointFeature(tip[1], tip[0]) {
                addStringProperty("color", col); addNumberProperty("op", a.opacity)
                addNumberProperty("rot", bearing(pre[1], pre[0], tip[1], tip[0]))
            }
            val mid = c[c.size / 2]
            val img = when {
                a.label != null -> "lab_" + (a.label.joinToString("|") + a.sub + col).hashCode()
                a.badge != null -> "bad_" + (a.badge.toString() + col).hashCode()
                else -> null
            }
            if (img != null) {
                if (s.getImage(img) == null) {
                    s.addImage(img, if (a.label != null) MapBitmaps.pill(a.label, a.sub, a.color.toArgb(), density) else MapBitmaps.badge(a.badge!!, a.color.toArgb(), density))
                }
                labels += pointFeature(mid[1], mid[0]) { addStringProperty("img", img); addNumberProperty("op", if (a.label != null) 1.0 else a.opacity.toDouble()) }
            }
        }
        val pts = points.map { p ->
            pointFeature(p.lat, p.lon) {
                addStringProperty("id", p.id)
                addStringProperty("fill", when { p.highlight -> "#E6A817"; p.kind == PType.MID -> "#8B949E"; else -> "#E6EDF3" })
                addStringProperty("stroke", when { p.highlight -> "#E6A81766"; p.kind == PType.MEET -> "#F0883E"; else -> "#0D1117" })
                addNumberProperty("sw", if (p.highlight) 6 else if (p.kind == PType.MEET) 3 else 2)
                addNumberProperty("op", p.opacity)
            }
        }
        val names = points.map { p ->
            val img = "nm_" + (p.name + p.highlight).hashCode()
            if (s.getImage(img) == null) s.addImage(img, MapBitmaps.name(p.name, if (p.highlight) 0xFFE6A817.toInt() else 0xFFE6EDF3.toInt(), density))
            pointFeature(p.lat, p.lon) { addStringProperty("img", img); addNumberProperty("op", p.opacity) }
        }
        val rg = rings.map { r -> pointFeature(r.lat, r.lon) { addStringProperty("color", r.color.hex()) } }
        s.getSourceAs<GeoJsonSource>("arrows")?.setGeoJson(FeatureCollection.fromFeatures(lines))
        s.getSourceAs<GeoJsonSource>("heads")?.setGeoJson(FeatureCollection.fromFeatures(heads))
        s.getSourceAs<GeoJsonSource>("labels")?.setGeoJson(FeatureCollection.fromFeatures(labels))
        s.getSourceAs<GeoJsonSource>("pts")?.setGeoJson(FeatureCollection.fromFeatures(pts))
        s.getSourceAs<GeoJsonSource>("names")?.setGeoJson(FeatureCollection.fromFeatures(names))
        s.getSourceAs<GeoJsonSource>("rings")?.setGeoJson(FeatureCollection.fromFeatures(rg))
    }

    // Показати всі точки.
    LaunchedEffect(map, fitKey) {
        val m = map ?: return@LaunchedEffect
        val all = points.map { LatLng(it.lat, it.lon) }
        if (all.isEmpty()) return@LaunchedEffect
        if (all.size == 1) { m.moveCamera(CameraUpdateFactory.newLatLngZoom(all[0], 13.0)); return@LaunchedEffect }
        val b = LatLngBounds.Builder().includes(all).build()
        val px = (48 * density).toInt()
        m.moveCamera(CameraUpdateFactory.newLatLngBounds(b, px, (150 * density).toInt(), px, ((bottomPaddingDp + 30) * density).toInt()))
    }

    // Сітка MGRS для видимої області.
    LaunchedEffect(style, showGrid, cameraTick) {
        val s = style ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        val src = s.getSourceAs<GeoJsonSource>("grid") ?: return@LaunchedEffect
        if (!showGrid) { src.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>())); return@LaunchedEffect }
        val vb = m.projection.visibleRegion.latLngBounds
        val ls = Mgrs.gridLines(vb.longitudeWest, vb.latitudeSouth, vb.longitudeEast, vb.latitudeNorth, m.cameraPosition.zoom)
        src.setGeoJson(FeatureCollection.fromFeatures(ls.map { l ->
            Feature.fromGeometry(LineString.fromLngLats(listOf(GeoPoint.fromLngLat(l[0], l[1]), GeoPoint.fromLngLat(l[2], l[3]))))
        }))
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun setupLayers(s: Style, density: Float) {
    listOf("grid", "arrows", "heads", "labels", "pts", "names", "rings").forEach { s.addSource(GeoJsonSource(it)) }
    s.addImage("head", MapBitmaps.head(density), true)
    val color = Expression.toColor(Expression.get("color"))
    val op = Expression.get("op")
    s.addLayer(LineLayer("grid", "grid").withProperties(
        PF.lineColor("rgba(70, 110, 200, 0.75)"), PF.lineWidth(1.2f),
    ))
    s.addLayer(LineLayer("arrows-solid", "arrows").withFilter(Expression.eq(Expression.get("dash"), false)).withProperties(
        PF.lineColor(color), PF.lineOpacity(op), PF.lineWidth(4f), PF.lineCap(Property.LINE_CAP_ROUND), PF.lineJoin(Property.LINE_JOIN_ROUND),
    ))
    s.addLayer(LineLayer("arrows-dash", "arrows").withFilter(Expression.eq(Expression.get("dash"), true)).withProperties(
        PF.lineColor(color), PF.lineOpacity(op), PF.lineWidth(4f), PF.lineDasharray(arrayOf(1.6f, 1.4f)),
    ))
    s.addLayer(SymbolLayer("heads", "heads").withProperties(
        PF.iconImage("head"), PF.iconColor(color), PF.iconOpacity(op), PF.iconRotate(Expression.get("rot")),
        PF.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP), PF.iconAllowOverlap(true), PF.iconIgnorePlacement(true),
    ))
    s.addLayer(CircleLayer("rings", "rings").withProperties(
        PF.circleRadius(20f), PF.circleColor("rgba(0, 0, 0, 0)"), PF.circleStrokeColor(color), PF.circleStrokeWidth(2.5f),
    ))
    s.addLayer(CircleLayer("pts", "pts").withProperties(
        PF.circleRadius(8f), PF.circleColor(Expression.toColor(Expression.get("fill"))), PF.circleOpacity(op),
        PF.circleStrokeColor(Expression.toColor(Expression.get("stroke"))), PF.circleStrokeWidth(Expression.get("sw")),
        PF.circleStrokeOpacity(op),
    ))
    s.addLayer(CircleLayer("pts-dot", "pts").withProperties(PF.circleRadius(3f), PF.circleColor("#0D1117"), PF.circleOpacity(op)))
    s.addLayer(SymbolLayer("names", "names").withProperties(
        PF.iconImage(Expression.get("img")), PF.iconAnchor(Property.ICON_ANCHOR_LEFT), PF.iconOffset(arrayOf(9f, 0f)),
        PF.iconOpacity(op), PF.iconAllowOverlap(true), PF.iconIgnorePlacement(true),
    ))
    s.addLayer(SymbolLayer("labels", "labels").withProperties(
        PF.iconImage(Expression.get("img")), PF.iconOpacity(op), PF.iconAllowOverlap(true), PF.iconIgnorePlacement(true),
    ))
}
