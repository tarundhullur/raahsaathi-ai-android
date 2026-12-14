package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.GeoPoint
import com.example.model.ObstacleReport
import com.example.services.maps.GeoMath
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.NavyCanvas
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.UrgentCrimson
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh

/**
 * Interactive native OpenStreetMap slippy-tile map with high-contrast walking route polyline,
 * user GPS marker, destination pin, community obstacle pins, pan, zoom, and recenter controls.
 */
@Composable
fun OsmMapView(
    center: GeoPoint,
    userLocation: GeoPoint? = null,
    destination: GeoPoint? = null,
    routePolyline: List<GeoPoint> = emptyList(),
    obstacles: List<ObstacleReport> = emptyList(),
    initialZoom: Int = 16,
    followCenter: Boolean = true,
    showControls: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var zoom by remember { mutableIntStateOf(initialZoom.coerceIn(12, 18)) }
    var mapLat by remember { mutableDoubleStateOf(center.latitude) }
    var mapLng by remember { mutableDoubleStateOf(center.longitude) }
    var isFollowing by remember { mutableIntStateOf(if (followCenter) 1 else 0) }

    LaunchedEffect(center.latitude, center.longitude, isFollowing) {
        if (isFollowing == 1) {
            mapLat = center.latitude
            mapLng = center.longitude
        }
    }

    val tileSizeDp = 256.dp
    val tileSizePx = with(density) { tileSizeDp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .background(NavyCanvas)
            .clipToBounds()
            .pointerInput(zoom) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    isFollowing = 0
                    val (cx, cy) = GeoMath.latLonToTileDouble(mapLat, mapLng, zoom)
                    val nextX = cx - dragAmount.x / tileSizePx
                    val nextY = cy - dragAmount.y / tileSizePx
                    val n = 2.0.pow(zoom)
                    val newLng = (nextX / n) * 360.0 - 180.0
                    val latRad = atan(sinh(PI * (1.0 - 2.0 * nextY / n)))
                    val newLat = Math.toDegrees(latRad).coerceIn(-85.0, 85.0)
                    mapLat = newLat
                    mapLng = newLng.coerceIn(-180.0, 180.0)
                }
            }
            .testTag("osm_map_view")
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        val (centerTileX, centerTileY) = GeoMath.latLonToTileDouble(mapLat, mapLng, zoom)
        val centerTileIntX = floor(centerTileX).toInt()
        val centerTileIntY = floor(centerTileY).toInt()
        val maxTileIndex = (1 shl zoom) - 1

        val tilesXRadius = ((widthPx / tileSizePx) / 2f).toInt() + 1
        val tilesYRadius = ((heightPx / tileSizePx) / 2f).toInt() + 1

        // 1. Real OpenStreetMap Tiles
        for (dx in -tilesXRadius..tilesXRadius) {
            for (dy in -tilesYRadius..tilesYRadius) {
                val tx = centerTileIntX + dx
                val ty = centerTileIntY + dy
                if (ty < 0 || ty > maxTileIndex) continue
                val wrappedTx = ((tx % (maxTileIndex + 1)) + (maxTileIndex + 1)) % (maxTileIndex + 1)

                val offsetX = (widthPx / 2f) + ((tx - centerTileX) * tileSizePx).toFloat()
                val offsetY = (heightPx / 2f) + ((ty - centerTileY) * tileSizePx).toFloat()

                val tileUrl = "https://tile.openstreetmap.org/$zoom/$wrappedTx/$ty.png"
                val request = remember(tileUrl) {
                    ImageRequest.Builder(context)
                        .data(tileUrl)
                        .addHeader("User-Agent", "RaahSaathiAI-Android/1.0 (Accessible Navigation)")
                        .crossfade(false)
                        .build()
                }

                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .size(tileSizeDp)
                        .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                )
            }
        }

        // Subtle dark-navy atmospheric veil so electric-blue route & markers have high contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NavyCanvas.copy(alpha = 0.28f))
        )

        // 2. High-Contrast Route Polyline, Obstacle Markers, User GPS Beacon & Destination Pin
        Canvas(modifier = Modifier.fillMaxSize()) {
            fun geoToScreen(pt: GeoPoint): Offset {
                val (tx, ty) = GeoMath.latLonToTileDouble(pt.latitude, pt.longitude, zoom)
                val sx = (size.width / 2f) + ((tx - centerTileX) * tileSizePx).toFloat()
                val sy = (size.height / 2f) + ((ty - centerTileY) * tileSizePx).toFloat()
                return Offset(sx, sy)
            }

            if (routePolyline.size >= 2) {
                val path = Path()
                routePolyline.forEachIndexed { idx, pt ->
                    val o = geoToScreen(pt)
                    if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                // Outer dark outline for contrast over light map roads
                drawPath(
                    path = path,
                    color = Color(0xFF06152B),
                    style = Stroke(width = 18f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Inner bright electric-blue path
                drawPath(
                    path = path,
                    color = ElectricBlueBright,
                    style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Community obstacle reports on map
            obstacles.forEach { report ->
                val pos = geoToScreen(GeoPoint(report.latitude, report.longitude))
                if (pos.x in -40f..(size.width + 40f) && pos.y in -40f..(size.height + 40f)) {
                    drawCircle(color = Color.Black, radius = 15f, center = pos)
                    drawCircle(color = CautionAmber, radius = 11f, center = pos)
                }
            }

            // Destination marker
            if (destination != null) {
                val destPos = geoToScreen(destination)
                drawCircle(color = SafeEmerald.copy(alpha = 0.30f), radius = 34f, center = destPos)
                drawCircle(color = Color.White, radius = 18f, center = destPos)
                drawCircle(color = UrgentCrimson, radius = 13f, center = destPos)
            }

            // Live User GPS Marker
            if (userLocation != null) {
                val userPos = geoToScreen(userLocation)
                drawCircle(color = ElectricBlue.copy(alpha = 0.28f), radius = 40f, center = userPos)
                drawCircle(color = Color.White, radius = 17f, center = userPos)
                drawCircle(color = ElectricBlue, radius = 12f, center = userPos)
            }
        }

        // 3. OpenStreetMap Attribution
        Surface(
            color = NavyCanvas.copy(alpha = 0.82f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = "© OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        // 4. Zoom & Recenter Controls
        if (showControls) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { zoom = (zoom + 1).coerceAtMost(18) },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_zoom_in_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom in map")
                }
                SmallFloatingActionButton(
                    onClick = { zoom = (zoom - 1).coerceAtLeast(12) },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_zoom_out_button")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom out map")
                }
                SmallFloatingActionButton(
                    onClick = {
                        isFollowing = 1
                        val target = userLocation ?: center
                        mapLat = target.latitude
                        mapLng = target.longitude
                    },
                    containerColor = ElectricBlue,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_recenter_button")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Recenter map on current location")
                }
            }
        }
    }
}
