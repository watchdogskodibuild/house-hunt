package com.househunt.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.househunt.app.data.House
import com.househunt.app.data.HouseStatus
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File

/** Remembers which set of houses the map was last fitted to, so it only re-zooms when that changes. */
private class FitState { var key: String? = null }

/**
 * A free OpenStreetMap map showing houses as price pins. Tapping a pin calls [onOpen].
 * With a single house it zooms in on it.
 */
@Composable
fun HousesMap(
    houses: List<House>,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    extraPins: List<com.househunt.app.data.Place> = emptyList(),
    onOpen: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val fit = remember { FitState() }
    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        }
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 6.0
            controller.setZoom(8.0)
            controller.setCenter(GeoPoint(31.95, 34.85)) // central Israel
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { mv ->
            mv.setOnTouchListener(if (interactive) null else View.OnTouchListener { _, _ -> true })
            mv.overlays.clear()
            val located = houses.filter { it.lat != null && it.lng != null }
            located.forEach { h ->
                mv.overlays.add(
                    Marker(mv).apply {
                        position = GeoPoint(h.lat!!, h.lng!!)
                        icon = BitmapDrawable(mv.resources, pinBitmap(mv.context, h))
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = h.displayName
                        setOnMarkerClickListener { _, _ ->
                            onOpen(h.id)
                            true
                        }
                    },
                )
            }
            // Our important places, as brass pins with their name.
            extraPins.forEach { p ->
                mv.overlays.add(
                    Marker(mv).apply {
                        position = GeoPoint(p.lat, p.lng)
                        icon = BitmapDrawable(mv.resources, labelPin(mv.context, "📍 " + p.name, Palette.Brass.toArgb()))
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = p.name
                        setOnMarkerClickListener { _, _ -> true }
                    },
                )
            }
            val points = located.map { GeoPoint(it.lat!!, it.lng!!) } + extraPins.map { GeoPoint(it.lat, it.lng) }
            val key = located.joinToString { "${it.id}:${it.lat}:${it.lng}" } + extraPins.joinToString { it.id }
            if (key != fit.key) {
                fit.key = key
                mv.post {
                    when {
                        points.size == 1 -> {
                            mv.controller.setZoom(16.0)
                            mv.controller.setCenter(points[0])
                        }
                        points.size > 1 -> {
                            val box = BoundingBox.fromGeoPoints(points)
                            mv.zoomToBoundingBox(box.increaseByScale(1.4f), false, 80)
                        }
                    }
                }
            }
            mv.invalidate()
        },
    )
}

/** A small price tag pin: ink for houses we're considering, red for favorites, grey for "not for us". */
private fun pinBitmap(context: Context, h: House): Bitmap {
    val bg = when {
        h.status == HouseStatus.NOT_FOR_ME -> 0xFF8C98A5.toInt()
        h.favorite -> Palette.Heart.toArgb()
        else -> Palette.Ink.toArgb()
    }
    return labelPin(context, shortPrice(h.price), bg)
}

private fun labelPin(context: Context, text: String, bg: Int): Bitmap {
    val d = context.resources.displayMetrics.density
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 13 * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val padH = 9 * d
    val boxH = 26 * d
    val tail = 7 * d
    val w = (paint.measureText(text) + padH * 2).toInt()
    val bmp = Bitmap.createBitmap(w, (boxH + tail).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
    c.drawRoundRect(RectF(0f, 0f, w.toFloat(), boxH), boxH / 2, boxH / 2, fill)
    c.drawPath(
        Path().apply {
            moveTo(w / 2f - tail, boxH - 1)
            lineTo(w / 2f, boxH + tail)
            lineTo(w / 2f + tail, boxH - 1)
            close()
        },
        fill,
    )
    val y = boxH / 2 - (paint.descent() + paint.ascent()) / 2
    c.drawText(text, padH, y, paint)
    return bmp
}

/**
 * A map for choosing a point: tap anywhere to move the pin there. [point] is the current choice.
 * [focus] changes re-center the map (e.g. after pasting a Google Maps link).
 */
@Composable
fun PickerMap(
    point: Pair<Double, Double>?,
    focus: Int,
    modifier: Modifier = Modifier,
    onPick: (Double, Double) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val fit = remember { FitState() }
    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        }
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 6.0
            controller.setZoom(if (point != null) 17.0 else 8.0)
            controller.setCenter(point?.let { GeoPoint(it.first, it.second) } ?: GeoPoint(31.95, 34.85))
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }
    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { mv ->
            mv.overlays.clear()
            mv.overlays.add(
                org.osmdroid.views.overlay.MapEventsOverlay(object : org.osmdroid.events.MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                        onPick(p.latitude, p.longitude)
                        return true
                    }

                    override fun longPressHelper(p: GeoPoint): Boolean = false
                }),
            )
            if (point != null) {
                mv.overlays.add(
                    Marker(mv).apply {
                        position = GeoPoint(point.first, point.second)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        setOnMarkerClickListener { _, _ -> true }
                    },
                )
            }
            val key = focus.toString()
            if (key != fit.key) {
                fit.key = key
                if (point != null && focus > 0) {
                    mv.post {
                        mv.controller.setZoom(17.0)
                        mv.controller.setCenter(GeoPoint(point.first, point.second))
                    }
                }
            }
            mv.invalidate()
        },
    )
}
