package app.mooncat.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutOpsTest {

    private fun app(id: String, pkg: String = "pkg.$id") = AppItem(id, AppKey(pkg, "$pkg.Main", 0))

    private fun sample(): HomeLayout = HomeLayout(
        pages = listOf(
            HomePage(
                "p1", "Inicio",
                listOf(
                    app("clock"),
                    FolderItem("weekend", "Weekend", listOf(FolderItem("tools", "Tools", listOf(app("calc"))))),
                    app("calendar"),
                ),
            ),
            HomePage("p2", "Trabajo", listOf(app("mail"))),
        ),
    )

    @Test fun findReturnsFolderPath() {
        val loc = LayoutOps.find(sample(), "calc")!!
        assertEquals(0, loc.page)
        assertEquals(listOf("weekend", "tools"), loc.folders.map { it.id })
    }

    @Test fun moveIntoNestedFolderKeepsEverything() {
        val moved = LayoutOps.move(sample(), "clock", LayoutOps.Target.Into("tools"))!!
        val tools = LayoutOps.find(moved, "tools")!!.item as FolderItem
        assertEquals(listOf("calc", "clock"), tools.children.map { it.id })
        assertEquals(LayoutOps.allItems(sample()).size, LayoutOps.allItems(moved).size)
    }

    @Test fun moveRejectsCycles() {
        assertNull(LayoutOps.move(sample(), "weekend", LayoutOps.Target.Into("tools")))
        assertNull(LayoutOps.move(sample(), "weekend", LayoutOps.Target.Into("weekend")))
        assertNull(LayoutOps.move(sample(), "weekend", LayoutOps.Target.Before("calc")))
    }

    @Test fun moveBetweenPages() {
        val moved = LayoutOps.move(sample(), "mail", LayoutOps.Target.Before("calendar"))!!
        assertEquals(listOf("clock", "weekend", "mail", "calendar"), moved.pages[0].items.map { it.id })
        assertTrue(moved.pages[1].items.isEmpty())
    }

    @Test fun dropAppOnAppCreatesFolderAtTargetPosition() {
        val result = LayoutOps.dropOnto(sample(), "clock", "calendar", "f1", "Carpeta")!!
        assertEquals(listOf("weekend", "f1"), result.pages[0].items.map { it.id })
        val folder = result.pages[0].items[1] as FolderItem
        assertEquals(listOf("calendar", "clock"), folder.children.map { it.id })
    }

    @Test fun dropOnFolderMovesInside() {
        val result = LayoutOps.dropOnto(sample(), "calendar", "weekend", "unused", "x")!!
        val weekend = LayoutOps.find(result, "weekend")!!.item as FolderItem
        assertEquals(listOf("tools", "calendar"), weekend.children.map { it.id })
    }

    @Test fun removeRefusesNonEmptyFolderUnlessAllowed() {
        assertNull(LayoutOps.remove(sample(), "weekend"))
        val removed = LayoutOps.remove(sample(), "weekend", allowNonEmpty = true)!!
        assertNull(LayoutOps.find(removed, "calc"))
        val ungrouped = LayoutOps.ungroup(sample(), "weekend")!!
        assertEquals(listOf("clock", "tools", "calendar"), ungrouped.pages[0].items.map { it.id })
    }

    @Test fun iconModePrecedence() {
        var layout = sample()
        layout = LayoutOps.updatePage(layout, 0) { it.copy(iconMode = IconMode.ICON_ONLY) }!!
        // Page applies.
        assertEquals(IconMode.ICON_ONLY, LayoutOps.resolveIconMode(layout, "clock", emptyMap(), IconMode.TEXT))
        // Nearest folder beats page.
        layout = LayoutOps.update(layout, "weekend") { (it as FolderItem).copy(iconMode = IconMode.MONO) }!!
        layout = LayoutOps.update(layout, "tools") { (it as FolderItem).copy(iconMode = IconMode.TEXT) }!!
        assertEquals(IconMode.TEXT, LayoutOps.resolveIconMode(layout, "calc", emptyMap(), IconMode.ICONS))
        // App beats folder.
        val appModes = mapOf(AppKey("pkg.calc", "pkg.calc.Main", 0).id to IconMode.ICONS)
        assertEquals(IconMode.ICONS, LayoutOps.resolveIconMode(layout, "calc", appModes, IconMode.TEXT))
        // Item beats app.
        layout = LayoutOps.update(layout, "calc") { (it as AppItem).copy(iconMode = IconMode.MONO) }!!
        assertEquals(IconMode.MONO, LayoutOps.resolveIconMode(layout, "calc", appModes, IconMode.TEXT))
        // Unknown id falls back to global.
        assertEquals(IconMode.ICONS, LayoutOps.resolveIconMode(layout, "nope", emptyMap(), IconMode.ICONS))
    }

    @Test fun shiftReordersInsideContainer() {
        val shifted = LayoutOps.shift(sample(), "calendar", -1)!!
        assertEquals(listOf("clock", "calendar", "weekend"), shifted.pages[0].items.map { it.id })
        assertNull(LayoutOps.shift(sample(), "clock", -1))
    }

    @Test fun pagesKeepHomeTargetConsistent() {
        var layout = LayoutOps.setHomeTarget(sample(), 1)!!
        layout = LayoutOps.removePage(layout, 1)!!
        assertEquals(1, layout.pages.size)
        assertEquals(0, layout.homeTarget)
        assertEquals(listOf("clock", "weekend", "calendar", "mail"), layout.pages[0].items.map { it.id })
        assertNull(LayoutOps.removePage(layout, 0))
        assertNotNull(LayoutOps.setHomeTarget(layout, HomeLayout.WIDGETS_PAGE))
        assertNull(LayoutOps.setHomeTarget(layout, 3))
    }

    @Test fun duplicateIdsAreInvalid() {
        val bad = HomeLayout(listOf(HomePage("p1", items = listOf(app("a"), app("a")))))
        assertFalse(LayoutOps.isValid(bad))
        assertNull(LayoutOps.addItem(sample(), app("clock"), LayoutOps.Target.PageEnd(0)))
    }

    @Test fun codecRoundTripKeepsNestedFoldersAndProfiles() {
        val layout = LayoutOps.update(sample(), "tools") {
            (it as FolderItem).copy(openMode = FolderOpenMode.FULLSCREEN, protected = true)
        }!!.let { l ->
            LayoutOps.addItem(l, AppItem("work", AppKey("pkg.mail", "pkg.mail.Main", 10)), LayoutOps.Target.Into("tools"))!!
        }
        val text = Json.write(LayoutCodec.encode(layout))
        val decoded = LayoutCodec.decode(Json.parseObject(text))
        assertEquals(layout, decoded)
        val work = LayoutOps.find(decoded, "work")!!.item as AppItem
        assertEquals(10L, work.app.user)
    }

    @Test(expected = IllegalArgumentException::class)
    fun codecRejectsUnknownItemType() {
        LayoutCodec.decode(Json.parseObject("""{"pages":[{"id":"p","items":[{"type":"x","id":"a"}]}]}"""))
    }
}
