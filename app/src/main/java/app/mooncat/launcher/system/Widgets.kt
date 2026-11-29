package app.mooncat.launcher.system

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Process
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import android.os.UserManager
import app.mooncat.launcher.core.WidgetEntry
import app.mooncat.launcher.data.Store

/**
 * Hosts third-party widgets on the widget page. Widgets run with their own app's
 * permissions and may connect to the Internet on their own; the UI says so first.
 */
class WidgetController(private val context: Context, private val store: Store) {

    private val manager = AppWidgetManager.getInstance(context)
    val host = AppWidgetHost(context, HOST_ID)

    private var pendingId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingInfo: AppWidgetProviderInfo? = null

    fun start() = runCatching { host.startListening() }
    fun stop() = runCatching { host.stopListening() }

    /** [cellsWide] x [cellsHigh]: approximate size in home-screen cells. */
    data class Provider(val info: AppWidgetProviderInfo, val label: String, val appLabel: String, val cellsWide: Int, val cellsHigh: Int)

    fun providers(): List<Provider> {
        val users = context.getSystemService(UserManager::class.java)?.userProfiles ?: listOf(Process.myUserHandle())
        val pm = context.packageManager
        return users.flatMap { user ->
            runCatching { manager.getInstalledProvidersForProfile(user) }.getOrDefault(emptyList())
        }.map { info ->
            val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString() }
                .getOrDefault(info.provider.packageName)
            val density = context.resources.displayMetrics.density
            Provider(info, info.loadLabel(pm) ?: app, app, cells(info.minWidth / density), cells(info.minHeight / density))
        }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.label.lowercase() }))
    }

    /** Android's classic formula: cells = ceil((dp + 30) / 70). */
    private fun cells(dp: Float): Int = kotlin.math.ceil((dp + 30f) / 70f).toInt().coerceIn(1, 8)

    /** Preview image scaled to fit, or the widget icon. Call off the main thread. */
    fun preview(info: AppWidgetProviderInfo, maxW: Int, maxH: Int): ImageBitmap? = runCatching {
        val dpi = context.resources.displayMetrics.densityDpi
        val drawable = info.loadPreviewImage(context, dpi) ?: info.loadIcon(context, dpi) ?: return@runCatching null
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: maxH
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: maxH
        val scale = minOf(maxW.toFloat() / w, maxH.toFloat() / h, 1f)
        drawable.toBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1)).asImageBitmap()
    }.getOrNull()

    /** Starts adding a widget. Returns true when it was added immediately. */
    fun add(activity: Activity, info: AppWidgetProviderInfo): Boolean {
        val id = host.allocateAppWidgetId()
        pendingId = id
        pendingInfo = info
        val bound = runCatching { manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }.getOrDefault(false)
        if (bound) return configureOrFinish(activity)
        // Ask Android for a one-time authorization to bind this widget.
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        @Suppress("DEPRECATION")
        val started = runCatching { activity.startActivityForResult(intent, REQ_BIND) }.isSuccess
        if (!started) cancelPending()
        return false
    }

    private fun configureOrFinish(activity: Activity): Boolean {
        val info = pendingInfo ?: return false
        if (info.configure != null) {
            val ok = runCatching {
                host.startAppWidgetConfigureActivityForResult(activity, pendingId, 0, REQ_CONFIGURE, null)
            }.isSuccess
            if (ok) return false
        }
        finishAdd()
        return true
    }

    /** Call from Activity.onActivityResult. Returns true when the result was ours. */
    fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int): Boolean {
        when (requestCode) {
            REQ_BIND -> {
                if (resultCode == Activity.RESULT_OK) configureOrFinish(activity) else cancelPending()
                return true
            }
            REQ_CONFIGURE -> {
                if (resultCode == Activity.RESULT_OK) finishAdd() else cancelPending()
                return true
            }
        }
        return false
    }

    private fun finishAdd() {
        val id = pendingId
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val info = pendingInfo
        val density = context.resources.displayMetrics.density
        val minHeightDp = info?.let { (it.minHeight / density).toInt() } ?: 180
        store.setWidgets(store.widgets.value + WidgetEntry(id, minHeightDp.coerceIn(80, 600)))
        pendingId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingInfo = null
    }

    private fun cancelPending() {
        if (pendingId != AppWidgetManager.INVALID_APPWIDGET_ID) runCatching { host.deleteAppWidgetId(pendingId) }
        pendingId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingInfo = null
    }

    fun remove(id: Int) {
        runCatching { host.deleteAppWidgetId(id) }
        store.setWidgets(store.widgets.value.filterNot { it.id == id })
    }

    fun resize(id: Int, heightDp: Int) {
        store.setWidgets(store.widgets.value.map { if (it.id == id) it.copy(heightDp = heightDp.coerceIn(80, 600)) else it })
    }

    fun move(id: Int, delta: Int) {
        val list = store.widgets.value.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        store.setWidgets(list)
    }

    fun createView(id: Int): AppWidgetHostView? {
        val info = manager.getAppWidgetInfo(id) ?: return null
        return runCatching { host.createView(context.applicationContext, id, info) }.getOrNull()
    }

    /** Drops stored widgets whose ids Android no longer knows (e.g. after a restore). */
    fun cleanUp() {
        val alive = store.widgets.value.filter { manager.getAppWidgetInfo(it.id) != null }
        if (alive.size != store.widgets.value.size) store.setWidgets(alive)
    }

    fun clearAll() {
        runCatching { host.deleteHost() }
        store.setWidgets(emptyList())
    }

    companion object {
        const val HOST_ID = 2611
        const val REQ_BIND = 51
        const val REQ_CONFIGURE = 52
    }
}
