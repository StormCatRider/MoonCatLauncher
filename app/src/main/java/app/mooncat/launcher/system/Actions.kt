package app.mooncat.launcher.system

import android.annotation.SuppressLint
import android.app.Activity
import android.app.SearchManager
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.widget.Toast
import app.mooncat.launcher.R
import app.mooncat.launcher.data.AppEntry

/** Small wrappers around Android intents and system services. */
object Actions {

    fun launch(context: Context, entry: AppEntry, bounds: Rect? = null): Boolean = try {
        context.getSystemService(LauncherApps::class.java)
            .startMainActivity(entry.info.componentName, entry.user, bounds, null)
        true
    } catch (e: Exception) {
        toast(context, R.string.error_cannot_open)
        false
    }

    fun appInfo(context: Context, entry: AppEntry) {
        runCatching {
            context.getSystemService(LauncherApps::class.java)
                .startAppDetailsActivity(entry.info.componentName, entry.user, null, null)
        }.onFailure { toast(context, R.string.error_cannot_open) }
    }

    fun uninstall(context: Context, entry: AppEntry) {
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:${entry.key.pkg}"))
            .putExtra(Intent.EXTRA_USER, entry.user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        start(context, intent)
    }

    /** Opens the notification shade. Falls back to the optional accessibility service. */
    @SuppressLint("WrongConstant")
    fun expandNotifications(context: Context) {
        val ok = runCatching {
            val service = context.getSystemService("statusbar")
            val cls = Class.forName("android.app.StatusBarManager")
            cls.getMethod("expandNotificationsPanel").invoke(service)
        }.isSuccess
        if (!ok && !MoonAccessibilityService.notifications()) toast(context, R.string.error_action_unavailable)
    }

    fun lockScreen(context: Context) {
        if (!MoonAccessibilityService.lock()) toast(context, R.string.lock_needs_accessibility)
    }

    /** Pomodoro: the user's clock app owns the alarm, so it rings even if the launcher is closed. */
    fun setTimer(context: Context, seconds: Int, message: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, message)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(context, intent)
    }

    /** Explicit web search only: the launcher itself has no Internet access. */
    fun webSearch(context: Context, query: String) {
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!start(context, search, quiet = true)) {
            val url = "https://duckduckgo.com/?q=" + Uri.encode(query)
            start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openUrl(context: Context, url: String) {
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openCalendarApp(context: Context) {
        start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openContact(context: Context, uri: Uri) {
        start(context, Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens a file with the app the user chooses. */
    fun openFile(context: Context, uri: Uri) {
        val type = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: "*/*"
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        start(context, Intent.createChooser(view, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun isDefaultLauncher(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = context.packageManager.resolveActivity(intent, 0)
        return info?.activityInfo?.packageName == context.packageName
    }

    fun requestDefaultLauncher(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = activity.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                @Suppress("DEPRECATION")
                runCatching { activity.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE) }
                    .onSuccess { return }
            }
        }
        start(activity, Intent(Settings.ACTION_HOME_SETTINGS))
    }

    fun openAppLanguageSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            start(context, Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            start(context, Intent(Settings.ACTION_LOCALE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openAccessibilitySettings(context: Context) =
        start(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun openOwnAppDetails(context: Context) =
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun openSettingsAction(context: Context, action: String) =
        start(context, Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    enum class WallpaperTarget { HOME, LOCK, BOTH }

    /** Sets the system wallpaper from a picked image. Call off the main thread. */
    fun setWallpaper(context: Context, uri: Uri, target: WallpaperTarget): Boolean = runCatching {
        val manager = WallpaperManager.getInstance(context)
        val flags = when (target) {
            WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
            WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
            WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }
        context.contentResolver.openInputStream(uri)?.use { manager.setStream(it, null, true, flags) } ?: error("no stream")
        Unit
    }.isSuccess

    /** Android's own wallpaper picker (live wallpapers, gallery...). */
    fun openWallpaperPicker(context: Context) {
        start(context, Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun start(context: Context, intent: Intent, quiet: Boolean = false): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        if (!quiet) toast(context, R.string.error_no_app)
        false
    } catch (e: SecurityException) {
        if (!quiet) toast(context, R.string.error_cannot_open)
        false
    }

    fun toast(context: Context, res: Int) = Toast.makeText(context, res, Toast.LENGTH_SHORT).show()

    const val REQ_ROLE = 41
}
