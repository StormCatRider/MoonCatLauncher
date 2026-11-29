package app.mooncat.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import app.mooncat.launcher.core.AppKey
import app.mooncat.launcher.core.SearchText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One launchable activity, in the owner or a work profile. */
class AppEntry(
    val key: AppKey,
    val label: String,
    val autoCategory: String,
    val user: UserHandle,
    val isWorkProfile: Boolean,
    val info: LauncherActivityInfo,
) {
    val id: String get() = key.id
    val sortKey: String = SearchText.normalize(label)
}

class AppsRepository(private val context: Context, private val scope: CoroutineScope) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps

    private var refreshJob: Job? = null

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = refresh()
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = refresh()
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = refresh()
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = refresh()
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = refresh()
    }

    init {
        launcherApps.registerCallback(callback)
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val list = withContext(Dispatchers.IO) { load() }
            _apps.value = list
        }
    }

    private fun load(): List<AppEntry> {
        val me = Process.myUserHandle()
        val out = ArrayList<AppEntry>()
        for (user in launcherApps.profiles) {
            val serial = runCatching { userManager.getSerialNumberForUser(user) }.getOrDefault(0L)
            val activities = runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
            for (info in activities) {
                if (info.componentName.packageName == context.packageName) continue
                out.add(
                    AppEntry(
                        key = AppKey(info.componentName.packageName, info.componentName.className, serial),
                        label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName },
                        autoCategory = autoCategory(info.applicationInfo),
                        user = user,
                        isWorkProfile = user != me,
                        info = info,
                    )
                )
            }
        }
        return out.sortedBy { it.sortKey }
    }

    fun find(key: AppKey): AppEntry? = _apps.value.firstOrNull { it.key == key }
    fun find(id: String): AppEntry? = _apps.value.firstOrNull { it.id == id }

    fun component(entry: AppEntry) = ComponentName(entry.key.pkg, entry.key.cls)

    companion object {
        /** Automatic categories come from what each app declares to Android. */
        fun autoCategory(ai: ApplicationInfo): String = when (ai.category) {
            ApplicationInfo.CATEGORY_GAME -> "GAME"
            ApplicationInfo.CATEGORY_AUDIO -> "AUDIO"
            ApplicationInfo.CATEGORY_VIDEO -> "VIDEO"
            ApplicationInfo.CATEGORY_IMAGE -> "IMAGE"
            ApplicationInfo.CATEGORY_SOCIAL -> "SOCIAL"
            ApplicationInfo.CATEGORY_NEWS -> "NEWS"
            ApplicationInfo.CATEGORY_MAPS -> "MAPS"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "PRODUCTIVITY"
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> "ACCESSIBILITY"
            else -> "OTHER"
        }

        val AUTO_CATEGORIES = listOf("GAME", "AUDIO", "VIDEO", "IMAGE", "SOCIAL", "NEWS", "MAPS", "PRODUCTIVITY", "ACCESSIBILITY", "OTHER")
    }
}

/** Loads and caches icons off the main thread. */
class IconLoader(private val context: Context, private val packs: IconPacks) {

    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun cached(entry: AppEntry, sizePx: Int, themed: Boolean, pack: String? = null): ImageBitmap? =
        cache.get(cacheKey(entry, sizePx, themed, pack))

    /** [pack]: icon pack package; ignored for themed icons, which use Android's monochrome layer. */
    suspend fun load(entry: AppEntry, sizePx: Int, themed: Boolean, pack: String? = null): ImageBitmap? {
        val key = cacheKey(entry, sizePx, themed, pack)
        cache.get(key)?.let { return it }
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val density = context.resources.displayMetrics.densityDpi
                val fromPack = if (!themed && pack != null) packs.drawable(pack, "${entry.key.pkg}/${entry.key.cls}", density) else null
                val drawable = fromPack ?: entry.info.getBadgedIcon(density)
                if (themed) monochrome(drawable, sizePx) else drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            }.getOrNull()
        } ?: return null
        val image = bitmap.asImageBitmap()
        cache.put(key, image)
        return image
    }

    /**
     * Android 13+ themed icon layer, drawn white so the UI can tint it with the accent.
     * Returns null when the app has no monochrome layer.
     */
    private fun monochrome(drawable: android.graphics.drawable.Drawable, size: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val adaptive = drawable as? AdaptiveIconDrawable ?: return null
        val mono = adaptive.monochrome?.mutate() ?: return null
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // Layers are 108dp with the visible 72dp in the middle: extend by a quarter on each side.
        val extra = size / 4
        mono.setBounds(-extra, -extra, size + extra, size + extra)
        mono.colorFilter = PorterDuffColorFilter(android.graphics.Color.WHITE, PorterDuff.Mode.SRC_IN)
        mono.draw(canvas)
        return bitmap
    }

    private fun cacheKey(entry: AppEntry, sizePx: Int, themed: Boolean, pack: String?) = "${entry.id}|$sizePx|$themed|${pack ?: ""}"

    fun clear() {
        cache.evictAll()
        packs.clear()
    }
}
