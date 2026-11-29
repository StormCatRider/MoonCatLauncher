package app.mooncat.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import app.mooncat.launcher.core.IconPackFilter
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Icon packs in the common ADW / Nova format: the pack declares one of the theme
 * actions below and maps components to drawables in res/xml/appfilter.xml (or assets).
 * Apps missing from the pack keep their own icon.
 */
class IconPacks(private val context: Context) {

    data class Pack(val pkg: String, val label: String)

    private var loadedPkg: String? = null
    private var resources: Resources? = null
    private var map: Map<String, String> = emptyMap()

    fun installed(): List<Pack> {
        val pm = context.packageManager
        return ACTIONS.flatMap { action ->
            runCatching { pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
        }
            .map { it.activityInfo.packageName }
            .distinct()
            .map { pkg ->
                val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                Pack(pkg, label)
            }
            .sortedBy { it.label.lowercase() }
    }

    /** Call off the main thread. Returns null when the pack has no icon for this app. */
    @Synchronized
    fun drawable(pkg: String, componentKey: String, densityDpi: Int): Drawable? {
        if (loadedPkg != pkg) load(pkg)
        val res = resources ?: return null
        val name = map[componentKey] ?: return null
        var id = res.getIdentifier(name, "drawable", pkg)
        if (id == 0) id = res.getIdentifier(name, "mipmap", pkg)
        if (id == 0) return null
        return runCatching { res.getDrawableForDensity(id, densityDpi, null) }.getOrNull()
    }

    private fun load(pkg: String) {
        loadedPkg = pkg
        resources = null
        map = emptyMap()
        val res = runCatching { context.packageManager.getResourcesForApplication(pkg) }.getOrNull() ?: return
        resources = res
        map = runCatching { IconPackFilter.build(readAppFilter(res, pkg)) }.getOrDefault(emptyMap())
    }

    private fun readAppFilter(res: Resources, pkg: String): Sequence<Pair<String?, String?>> {
        val entries = ArrayList<Pair<String?, String?>>()
        val xmlId = res.getIdentifier("appfilter", "xml", pkg)
        val parser: XmlPullParser = if (xmlId != 0) {
            res.getXml(xmlId)
        } else {
            val stream = runCatching { res.assets.open("appfilter.xml") }.getOrNull() ?: return emptySequence()
            XmlPullParserFactory.newInstance().newPullParser().apply { setInput(stream, "UTF-8") }
        }
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && entries.size < MAX_ENTRIES) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                entries.add(parser.getAttributeValue(null, "component") to parser.getAttributeValue(null, "drawable"))
            }
            event = parser.next()
        }
        return entries.asSequence()
    }

    @Synchronized
    fun clear() {
        loadedPkg = null
        resources = null
        map = emptyMap()
    }

    companion object {
        private const val MAX_ENTRIES = 50_000
        val ACTIONS = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.gau.go.launcherex.theme",
        )
    }
}
