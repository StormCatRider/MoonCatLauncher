package app.mooncat.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * Moon Cat's own wallpaper: an image the user picks, copied into the app's private
 * storage and drawn by the launcher itself. Android's system wallpaper is not touched.
 */
class WallpaperStore(private val context: Context) {

    private val file = File(context.filesDir, "wallpaper.jpg")

    private val _image = MutableStateFlow<ImageBitmap?>(null)
    val image: StateFlow<ImageBitmap?> = _image

    val hasImage: Boolean get() = file.isFile

    suspend fun load() {
        _image.value = withContext(Dispatchers.IO) {
            if (!file.isFile) null else runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
        }
    }

    /**
     * Decodes the picked image (EXIF rotation included), scales it to about the screen
     * size so it stays light in memory, and saves it as JPEG. Returns false on failure.
     */
    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val metrics = context.resources.displayMetrics
            val target = max(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1080)
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > target) {
                    val scale = target.toFloat() / longest
                    decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val tmp = File(context.filesDir, "wallpaper.tmp")
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
            _image.value = bitmap.asImageBitmap()
        }.isSuccess
    }

    fun clear() {
        file.delete()
        _image.value = null
    }
}
