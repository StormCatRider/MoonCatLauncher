package app.mooncat.launcher.system

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import app.mooncat.launcher.R

/** One row of the permission inspector, read from the installed package on the device. */
data class PermissionRow(
    val name: String,
    val title: Int,
    val explanation: Int,
    val granted: Boolean,
    val sensitive: Boolean,
    /** Android settings screen that controls it, if any. */
    val settingsAction: String?,
)

object PermissionInspector {

    private class Info(val title: Int, val explanation: Int, val sensitive: Boolean, val action: String? = null)

    private val KNOWN: Map<String, Info> = mapOf(
        "android.permission.QUERY_ALL_PACKAGES" to Info(R.string.perm_query_title, R.string.perm_query_text, true),
        "android.permission.READ_CONTACTS" to Info(R.string.perm_contacts_title, R.string.perm_contacts_text, true),
        "android.permission.REQUEST_DELETE_PACKAGES" to Info(R.string.perm_delete_title, R.string.perm_delete_text, false),
        "android.permission.EXPAND_STATUS_BAR" to Info(R.string.perm_statusbar_title, R.string.perm_statusbar_text, false),
        "com.android.alarm.permission.SET_ALARM" to Info(R.string.perm_alarm_title, R.string.perm_alarm_text, false),
        "android.permission.USE_BIOMETRIC" to Info(R.string.perm_biometric_title, R.string.perm_biometric_text, false),
        "android.permission.USE_FINGERPRINT" to Info(R.string.perm_biometric_title, R.string.perm_biometric_text, false),
        "android.permission.VIBRATE" to Info(R.string.perm_vibrate_title, R.string.perm_vibrate_text, false),
        "android.permission.SET_WALLPAPER" to Info(R.string.perm_wallpaper_title, R.string.perm_wallpaper_text, false),
    )

    /** Capabilities Moon Cat must never request. */
    val FORBIDDEN = setOf(
        "android.permission.INTERNET",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_BACKGROUND_LOCATION",
    )

    fun requested(context: Context): List<PermissionRow> {
        val info = packageInfo(context) ?: return emptyList()
        val names = info.requestedPermissions ?: return emptyList()
        val flags = info.requestedPermissionsFlags
        return names.mapIndexed { i, name ->
            val granted = flags != null && i < flags.size && (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            val known = KNOWN[name]
            when {
                known != null -> PermissionRow(name, known.title, known.explanation, granted, known.sensitive, known.action)
                name.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") ->
                    PermissionRow(name, R.string.perm_internal_title, R.string.perm_internal_text, granted, false, null)
                // Anything without an explanation is shown as sensitive.
                else -> PermissionRow(name, R.string.perm_unknown_title, R.string.perm_unknown_text, granted, true, null)
            }
        }.distinctBy { it.name }
    }

    /** True when the installed package requests none of the forbidden capabilities. */
    fun isOffline(context: Context): Boolean {
        val names = packageInfo(context)?.requestedPermissions ?: return true
        return names.none { it in FORBIDDEN }
    }

    data class Special(val title: Int, val explanation: Int, val enabled: Boolean, val action: String)

    fun specialAccess(context: Context): List<Special> = listOf(
        Special(
            R.string.special_home_title, R.string.special_home_text,
            Actions.isDefaultLauncher(context), Settings.ACTION_HOME_SETTINGS,
        ),
        Special(
            R.string.special_accessibility_title, R.string.special_accessibility_text,
            MoonAccessibilityService.isEnabled, Settings.ACTION_ACCESSIBILITY_SETTINGS,
        ),
    )

    @Suppress("DEPRECATION")
    private fun packageInfo(context: Context): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }
    }.getOrNull()
}
