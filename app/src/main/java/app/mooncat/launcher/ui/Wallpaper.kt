package app.mooncat.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.mooncat.launcher.R
import app.mooncat.launcher.core.Settings
import kotlin.math.roundToInt

private val NightGradient = Brush.verticalGradient(listOf(Color(0xFF3B2A6B), Color(0xFF15182E)))

/**
 * Moon Cat's wallpaper: the image cropped to fill the screen, zoomed by [zoom] (1 = fill)
 * and positioned by [x], [y] from -1 to 1, then darkened by [dim] (0 to 1).
 * Without an image it shows a night gradient.
 */
@Composable
fun WallpaperLayer(image: ImageBitmap?, zoom: Float, x: Float, y: Float, dim: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().clipToBounds().background(Color(0xFF15182E))) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(x, y),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        // Zoom towards the chosen point so the position keeps working when zoomed.
                        transformOrigin = TransformOrigin((x + 1f) / 2f, (y + 1f) / 2f)
                    },
            )
        } else {
            Box(Modifier.fillMaxSize().background(NightGradient))
        }
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

/** Wallpaper layer using the saved settings, with a given dimming. */
@Composable
fun SavedWallpaper(image: ImageBitmap?, s: Settings, dimPercent: Int) {
    WallpaperLayer(image, s.wallpaperZoom / 100f, s.wallpaperX / 100f, s.wallpaperY / 100f, dimPercent / 100f)
}

/**
 * Full-screen editor: drag to move, pinch to zoom, or use the sliders.
 * Nothing is saved until "Save".
 */
@Composable
fun WallpaperAdjustDialog(l: Launcher, image: ImageBitmap?, onDismiss: () -> Unit) {
    val start = l.store.settings.value
    var zoom by remember { mutableFloatStateOf(start.wallpaperZoom / 100f) }
    var x by remember { mutableFloatStateOf(start.wallpaperX / 100f) }
    var y by remember { mutableFloatStateOf(start.wallpaperY / 100f) }
    var dim by remember { mutableFloatStateOf(start.wallpaperDim / 100f) }
    val moon = LocalMoon.current
    val maxZoom = Settings.WALLPAPER_ZOOM.last / 100f

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize()) {
            WallpaperLayer(
                image, zoom, x, y, dim,
                Modifier.pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(1f, maxZoom)
                        // Moving the finger right shows more of the left side: lower bias.
                        x = (x - pan.x / (size.width / 2f) / zoom).coerceIn(-1f, 1f)
                        y = (y - pan.y / (size.height / 2f) / zoom).coerceIn(-1f, 1f)
                    }
                },
            )
            // Sample of how home texts will look.
            Column(Modifier.systemBarsPadding().padding(24.dp)) {
                Text("21:30", color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Light, style = homeShadowStyle())
                Text(l.string(R.string.wallpaper_adjust_hint), color = Color.White, fontSize = 14.sp, style = homeShadowStyle())
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .systemBarsPadding()
                    .padding(12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(moon.panel.copy(alpha = 0.92f))
                    .padding(12.dp),
            ) {
                LiveSlider(l.string(R.string.wallpaper_zoom), "${(zoom * 100).roundToInt()} %", zoom, 1f..maxZoom) { zoom = it }
                LiveSlider(l.string(R.string.wallpaper_horizontal), "${(x * 100).roundToInt()}", x, -1f..1f) { x = it }
                LiveSlider(l.string(R.string.wallpaper_vertical), "${(y * 100).roundToInt()}", y, -1f..1f) { y = it }
                LiveSlider(l.string(R.string.wallpaper_dim), "${(dim * 100).roundToInt()} %", dim, 0f..0.8f) { dim = it }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { zoom = 1f; x = 0f; y = 0f }) { Text(l.string(R.string.wallpaper_reset), color = moon.textMuted) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(l.string(R.string.action_cancel), color = moon.textMuted) }
                    TextButton(onClick = {
                        l.store.updateSettings {
                            it.copy(
                                wallpaperZoom = (zoom * 100).roundToInt(),
                                wallpaperX = (x * 100).roundToInt(),
                                wallpaperY = (y * 100).roundToInt(),
                                wallpaperDim = (dim * 100).roundToInt(),
                            )
                        }
                        onDismiss()
                    }) { Text(l.string(R.string.action_save), color = moon.accent) }
                }
            }
        }
    }
}

@Composable
private fun homeShadowStyle() =
    androidx.compose.material.LocalTextStyle.current.copy(
        shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), androidx.compose.ui.geometry.Offset(0f, 2f), 6f),
    )

@Composable
private fun LiveSlider(title: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val moon = LocalMoon.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = moon.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(value, color = moon.accent, fontSize = 13.sp)
        }
        Slider(
            value = current,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = moon.accent, activeTrackColor = moon.accent),
            modifier = Modifier.height(36.dp),
        )
    }
}
