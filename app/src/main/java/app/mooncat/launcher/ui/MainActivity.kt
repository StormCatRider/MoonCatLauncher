package app.mooncat.launcher.ui

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import app.mooncat.launcher.MoonCatApp
import app.mooncat.launcher.core.Themes

class MainActivity : FragmentActivity() {

    lateinit var launcher: Launcher
        private set

    private var createCallback: ((Uri?) -> Unit)? = null
    private var openCallback: ((Uri?) -> Unit)? = null
    private var treeCallback: ((Uri?) -> Unit)? = null
    private var permissionCallback: ((Boolean) -> Unit)? = null

    private val createBinary = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        createCallback?.invoke(uri); createCallback = null
    }
    private val createJson = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        createCallback?.invoke(uri); createCallback = null
    }
    private val open = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        openCallback?.invoke(uri); openCallback = null
    }
    private val tree = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        treeCallback?.invoke(uri); treeCallback = null
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionCallback?.invoke(granted); permissionCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        launcher = Launcher(this, application as MoonCatApp)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { launcher.back() }
        })
        // Pick the right window format before the first frame.
        val settings = launcher.store.settings.value
        val theme = Themes.resolve(settings.themeId, launcher.store.customThemes.value)
        showWallpaper(settings.showWallpaper || theme.isTransparent, theme.background)
        setContent { LauncherRoot(launcher) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) launcher.onHomePressed()
    }

    override fun onStart() {
        super.onStart()
        launcher.widgets.start()
    }

    override fun onStop() {
        super.onStop()
        launcher.widgets.stop()
        launcher.onStop()
    }

    @Deprecated("Widget binding and configuration still report through onActivityResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        launcher.widgets.onActivityResult(this, requestCode, resultCode)
    }

    /**
     * Shows Android's wallpaper behind the launcher, or a solid window color.
     *
     * The window must also switch to a translucent pixel format. With an opaque format
     * Android never clears the screen between frames, so with a see-through background
     * every frame piles on top of the previous one.
     */
    fun showWallpaper(show: Boolean, color: Int) {
        if (show) {
            window.setFormat(PixelFormat.TRANSLUCENT)
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(color or 0xFF000000.toInt()))
            window.setFormat(PixelFormat.OPAQUE)
        }
    }

    fun createDocument(name: String, json: Boolean, onResult: (Uri?) -> Unit) {
        createCallback = onResult
        runCatching { if (json) createJson.launch(name) else createBinary.launch(name) }.onFailure { createCallback = null; onResult(null) }
    }

    fun openDocument(mimeTypes: Array<String>, onResult: (Uri?) -> Unit) {
        openCallback = onResult
        runCatching { open.launch(mimeTypes) }.onFailure { openCallback = null; onResult(null) }
    }

    fun openTree(onResult: (Uri?) -> Unit) {
        treeCallback = onResult
        runCatching { tree.launch(null) }.onFailure { treeCallback = null; onResult(null) }
    }

    fun requestContacts(onResult: (Boolean) -> Unit) {
        permissionCallback = onResult
        permission.launch(Manifest.permission.READ_CONTACTS)
    }
}
