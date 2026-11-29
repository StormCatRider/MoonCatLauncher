package app.mooncat.launcher.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.DayOfWeek

class BackupCryptoTest {
    // Fewer iterations keep the tests fast; the format is the same.
    private val crypto = BackupCrypto(iterations = 1_000)
    private val pass = "luna-gato-123".toCharArray()
    private val payload = mapOf("settings" to """{"gridColumns":7}""", "notes" to "[]", "ñ" to "acentos áé")

    private fun expect(error: BackupCrypto.Error, block: () -> Unit) {
        try { block(); fail("expected $error") } catch (e: BackupCrypto.BackupException) { assertEquals(error, e.error) }
    }

    @Test fun roundTrip() {
        val data = crypto.encrypt(payload, pass)
        assertArrayEquals(BackupCrypto.MAGIC, data.copyOfRange(0, 4))
        assertEquals(payload, crypto.decrypt(data, pass))
        assertFalse(String(data, Charsets.ISO_8859_1).contains("gridColumns"))
    }

    @Test fun wrongPassword() = expect(BackupCrypto.Error.WRONG_PASSWORD_OR_DAMAGED) {
        crypto.decrypt(crypto.encrypt(payload, pass), "otra-clave-1".toCharArray())
    }

    @Test fun tamperedHeaderAndBody() {
        val data = crypto.encrypt(payload, pass)
        expect(BackupCrypto.Error.WRONG_PASSWORD_OR_DAMAGED) { crypto.decrypt(data.copyOf().also { it[10] = (it[10] + 1).toByte() }, pass) }
        expect(BackupCrypto.Error.WRONG_PASSWORD_OR_DAMAGED) { crypto.decrypt(data.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }, pass) }
        expect(BackupCrypto.Error.WRONG_PASSWORD_OR_DAMAGED) { crypto.decrypt(data.copyOf(data.size - 5), pass) }
    }

    @Test fun formatChecks() {
        val data = crypto.encrypt(payload, pass)
        expect(BackupCrypto.Error.UNSUPPORTED_VERSION) { crypto.decrypt(data.copyOf().also { it[4] = 9 }, pass) }
        expect(BackupCrypto.Error.NOT_A_BACKUP) { crypto.decrypt("hola".toByteArray(), pass) }
        expect(BackupCrypto.Error.PASSWORD_TOO_SHORT) { crypto.encrypt(payload, "corta".toCharArray()) }
        expect(BackupCrypto.Error.TOO_LARGE) { crypto.decrypt(ByteArray(BackupCrypto.MAX_FILE + 1), pass) }
    }
}

class ThemesTest {
    @Test fun importKeepsKnownKeysAndIgnoresUnknown() {
        val file = """{"name":"Noche","colors":{"accent":"#FF112233","fontSize":"#FFFFFFFF","evil":{"x":1}}}"""
        val t = Themes.importFile(file.toByteArray(), "c1", emptyList())
        assertEquals("Noche", t.name)
        assertEquals(Themes.argb("#FF112233"), t.accent)
        assertEquals(Themes.LUNAR.background, t.background)
    }

    @Test fun invalidKnownValueRejectsWholeFile() {
        for (bad in listOf("#123456", "red", "#GG112233")) {
            try {
                Themes.importFile("""{"name":"x","colors":{"accent":"#FF000000","text":"$bad"}}""".toByteArray(), "c", emptyList())
                fail("accepted $bad")
            } catch (e: Themes.ImportException) { }
        }
        try { Themes.importFile(ByteArray(Themes.MAX_FILE_BYTES + 1), "c", emptyList()); fail() } catch (e: Themes.ImportException) { }
        try { Themes.importFile("""{"colors":{}}""".toByteArray(), "c", emptyList()); fail() } catch (e: Themes.ImportException) { }
    }

    @Test fun namesAreUniqueIgnoringCase() {
        val custom = listOf(Themes.LUNAR.copy(id = "c1", name = "Noche"))
        assertEquals(Themes.NameCheck.Duplicate, Themes.checkName("lunar", custom))
        assertEquals(Themes.NameCheck.Duplicate, Themes.checkName("NOCHE", custom))
        assertEquals(Themes.NameCheck.Ok, Themes.checkName("Noche", custom, exceptId = "c1"))
        assertEquals("Noche 2", Themes.uniqueName("Noche", custom))
        val full = List(Themes.MAX_CUSTOM) { Themes.LUNAR.copy(id = "c$it", name = "T$it") }
        assertEquals(Themes.NameCheck.TooMany, Themes.checkName("Nuevo", full))
    }

    @Test fun exportImportRoundTrip() {
        val t = Themes.AMOLED.copy(id = "c9", name = "Mío")
        val back = Themes.importFile(Themes.exportFile(t), "c9", emptyList())
        assertEquals(t, back)
        assertEquals("#FF15182E", Themes.formatColor(Themes.LUNAR.background))
    }
}

class FocusTest {
    private val weekdays = 0b001_1111

    @Test fun daySchedule() {
        val s = FocusSchedule(weekdays, 9 * 60, 17 * 60)
        assertTrue(Focus.scheduleActive(s, 1, 9 * 60))
        assertFalse(Focus.scheduleActive(s, 1, 17 * 60))
        assertFalse(Focus.scheduleActive(s, 6, 10 * 60))
    }

    @Test fun overnightBelongsToStartDay() {
        val friNight = FocusSchedule(1 shl 4, 22 * 60, 6 * 60)
        assertTrue(Focus.scheduleActive(friNight, 5, 23 * 60))
        assertTrue(Focus.scheduleActive(friNight, 6, 5 * 60))
        assertFalse(Focus.scheduleActive(friNight, 5, 5 * 60))
        val sunNight = FocusSchedule(1 shl 6, 23 * 60, 1 * 60)
        assertTrue(Focus.scheduleActive(sunNight, 1, 30))
    }

    @Test fun invalidSchedulesAreDropped() {
        assertFalse(Focus.isValid(FocusSchedule(0, 1, 2)))
        assertFalse(Focus.isValid(FocusSchedule(1, 60, 60)))
        assertFalse(Focus.isValid(FocusSchedule(1, -1, 60)))
        val decoded = DataCodec.focusFromJson(Json.parseObject("""{"apps":["a"],"schedules":[{"days":1,"start":5,"end":5},{"days":1,"start":0,"end":60}]}"""))
        assertEquals(1, decoded.schedules.size)
    }

    @Test fun onlyChosenAppsAndOnlyWhenActive() {
        val c = FocusConfig(apps = setOf("game"), duringPomodoro = true)
        assertTrue(Focus.shouldPause(c, "game", 3, 600, pomodoroRunning = true))
        assertFalse(Focus.shouldPause(c, "game", 3, 600, pomodoroRunning = false))
        assertFalse(Focus.shouldPause(c, "mail", 3, 600, pomodoroRunning = true))
    }
}

class DataTest {
    @Test fun tasksSortAndLimits() {
        val t = listOf(
            TaskItem("a", "sin fecha", null, false, 1),
            TaskItem("b", "hecha", 5, true, 2),
            TaskItem("c", "mañana", 10, false, 3),
            TaskItem("d", "hoy", 9, false, 4),
        )
        assertEquals(listOf("d", "c", "a", "b"), TaskOps.sorted(t).map { it.id })
        assertNull(TaskOps.add(t, TaskItem("e", "   ")))
        assertEquals(DataCodec.MAX_TASK_CHARS, TaskOps.add(emptyList(), TaskItem("e", "x".repeat(900)))!![0].text.length)
        assertEquals(setOf(10L, 9L), TaskOps.pendingDays(t))
        assertEquals(3, TaskOps.clearDone(t).size)
    }

    @Test fun categories() {
        var c = CategoryOps.addCustom(Categories(), "k1", "Juegos")!!
        assertNull(CategoryOps.addCustom(c, "k2", "juegos"))
        c = CategoryOps.assign(c, "app1", "k1")
        assertEquals("custom:k1", CategoryOps.categoryOf("app1", "GAME", c))
        assertEquals(c, CategoryOps.assign(c, "app2", "missing"))
        c = CategoryOps.delete(c, "k1")
        assertEquals("auto:GAME", CategoryOps.categoryOf("app1", "GAME", c))
        val decoded = DataCodec.categoriesFromJson(Json.parseObject("""{"custom":[{"id":"x","name":"A"}],"assignments":{"a":"x","b":"gone"}}"""))
        assertEquals(mapOf("a" to "x"), decoded.assignments)
    }

    @Test fun searchIgnoresCaseAndAccents() {
        assertTrue(SearchText.score("Cámara", "cama") > 0)
        assertTrue(SearchText.score("Google Maps", "maps") > SearchText.score("Rompemaps", "maps"))
        assertEquals(0, SearchText.score("Reloj", "zz"))
        assertEquals(listOf("Música", "Mi música"), SearchText.filter(listOf("Mi música", "Reloj", "Música"), "MUSICA") { it })
    }

    @Test fun settingsClampAndTolerateGarbage() {
        val s = Settings.fromJson(Json.parseObject("""{"gridColumns":40,"gridIconSize":2,"drawerView":"GRID","iconStyle":"NOPE","hiddenApps":["a",3]}"""))
        assertEquals(12, s.gridColumns)
        assertEquals(24, s.gridIconSize)
        assertEquals(DrawerView.GRID, s.drawerView)
        assertEquals(IconStyle.ORIGINAL, s.iconStyle)
        assertEquals(setOf("a"), s.hiddenApps)
        assertEquals(s, Settings.fromJson(Json.parseObject(Json.write(s.toJson()))))
    }

    @Test fun appKeyParse() {
        val k = AppKey("com.a", "com.a.Main", 11)
        assertEquals(k, AppKey.parse(k.id))
        assertNull(AppKey.parse("broken"))
    }

    @Test fun calendarAndDailyText() {
        val cells = CalendarOps.monthCells(2026, 11, DayOfWeek.MONDAY)
        assertEquals(42, cells.size)
        // 1 Nov 2026 is a Sunday: six empty cells before it when weeks start on Monday.
        assertEquals(6, cells.indexOfFirst { it != null })
        assertEquals(30, cells.count { it != null })
        assertEquals(-1, DailyText.indexFor(100, 0))
        assertEquals(DailyText.indexFor(7, 3), DailyText.indexFor(10, 3))
        assertEquals(listOf("a", "b"), DailyText.parseList(" a \n\n b\n"))
    }

    @Test fun jsonEscapes() {
        val v = mapOf("t" to "línea\n\"comillas\" \\ \u0001", "n" to listOf(1L, 2.5, true, null))
        assertEquals(v, Json.parse(Json.write(v)))
    }
}

class FileWalkTest {
    private class Dir(override val key: String, val kids: List<FileWalk.Node>?) : FileWalk.Node {
        override val name = key
        override val isDirectory = true
        var extra: List<FileWalk.Node> = emptyList()
        override fun children() = kids?.plus(extra)
    }
    private class File(override val key: String) : FileWalk.Node {
        override val name = key
        override val isDirectory = false
        override fun children(): List<FileWalk.Node>? = null
    }

    @Test fun walksLevelsSkipsUnreadableAndCycles() {
        val deep = Dir("sub", listOf(File("Receta_pan_mooncat.txt")))
        val unreadable = Dir("locked", null)
        val root = Dir("root", listOf(File("a.pdf"), deep, unreadable))
        deep.extra = listOf(root) // cycle
        val hits = FileWalk.collect(root).map { it.name }
        assertEquals(listOf("a.pdf", "Receta_pan_mooncat.txt"), hits)
    }

    @Test fun respectsLimits() {
        val root = Dir("r", List(20) { File("f$it") } + Dir("d", listOf(File("deep"))))
        assertEquals(5, FileWalk.collect(root, maxFiles = 5).size)
        assertFalse(FileWalk.collect(root, maxDepth = 1).any { it.name == "deep" })
    }
}

class FeaturesTest {
    private fun app(id: String) = AppItem(id, AppKey("pkg.$id", "pkg.$id.Main", 0))

    @Test fun dockAddLimitsAndKeepsAcrossPageChanges() {
        var l = HomeLayout(pages = listOf(HomePage("p1"), HomePage("p2")))
        for (i in 1..HomeLayout.MAX_DOCK) l = LayoutOps.dockAdd(l, app("d$i"))!!
        assertNull(LayoutOps.dockAdd(l, app("extra")))
        assertNull(LayoutOps.dockAdd(LayoutOps.dockRemove(l, "d1")!!, app("d2").copy(id = "dup")))
        val removed = LayoutOps.removePage(l, 1)!!
        assertEquals(HomeLayout.MAX_DOCK, removed.dock.size)
        assertEquals(HomeLayout.MAX_DOCK, LayoutOps.movePage(l, 0, 1)!!.dock.size)
        val shifted = LayoutOps.dockShift(l, "d1", 1)!!
        assertEquals(listOf("d2", "d1"), shifted.dock.take(2).map { it.id })
    }

    @Test fun dockSetKeepsIdsAndOrder() {
        val l = HomeLayout(dock = listOf(app("a"), app("b")))
        var n = 0
        val set = LayoutOps.dockSet(l, listOf(AppKey("pkg.c", "pkg.c.Main", 0), AppKey("pkg.a", "pkg.a.Main", 0)) ) { "new${n++}" }!!
        assertEquals(listOf("new0", "a"), set.dock.map { it.id })
    }

    @Test fun dockSurvivesCodecAndRejectsDuplicates() {
        val l = HomeLayout(pages = listOf(HomePage("p1", items = listOf(app("x")))), dock = listOf(app("y")))
        assertEquals(l, LayoutCodec.decode(Json.parseObject(Json.write(LayoutCodec.encode(l)))))
        assertFalse(LayoutOps.isValid(l.copy(dock = listOf(app("x")))))
    }

    @Test fun newSettingsRoundTripAndClamp() {
        val s = Settings(
            gestureTwoUp = GestureAction.OPEN_APP,
            shortcutApps = mapOf(ShortcutSlot.TWO_UP to "a/b#0", "bogus" to "a/b#0"),
            homeFont = FontChoice.LORA, wallpaperDim = 500, dockIconSize = 1, iconPack = "pack.x",
            wallpaperZoom = 50, wallpaperX = 300, wallpaperY = -300, drawerSeeThrough = true, drawerDim = 99, widgetsThemeBackground = true, homeTextColor = 0xFFFFEE00.toInt(), homeTextBold = true,
        ).clamped()
        assertEquals(100, s.wallpaperZoom)
        assertEquals(100, s.wallpaperX)
        assertEquals(-100, s.wallpaperY)
        assertEquals(80, s.drawerDim)
        assertEquals(80, s.wallpaperDim)
        assertEquals(28, s.dockIconSize)
        assertEquals(setOf(ShortcutSlot.TWO_UP), s.shortcutApps.keys)
        assertEquals(s, Settings.fromJson(Json.parseObject(Json.write(s.toJson()))))
        val bad = Settings.fromJson(Json.parseObject("""{"shortcutApps":{"up":"not-an-app"},"homeFont":"COMIC"}"""))
        assertTrue(bad.shortcutApps.isEmpty())
        assertEquals(FontChoice.SYSTEM, bad.homeFont)
    }

    @Test fun recentsAndIconPack() {
        assertEquals(listOf("b", "a", "c"), Recents.push(listOf("a", "b", "c"), "b"))
        assertEquals(3, Recents.push(listOf("a", "b", "c"), "d", max = 3).size)
        assertEquals("com.x/com.x.Main", IconPackFilter.component("ComponentInfo{com.x/com.x.Main}"))
        assertEquals("com.x/com.x.Main", IconPackFilter.component("ComponentInfo{com.x/.Main}"))
        assertNull(IconPackFilter.component("com.x/com.x.Main"))
        assertNull(IconPackFilter.component("ComponentInfo{/x}"))
        val map = IconPackFilter.build(sequenceOf("ComponentInfo{a/a.M}" to "ic_a", "ComponentInfo{a/a.M}" to "other", "bad" to "x", "ComponentInfo{b/b.M}" to " "))
        assertEquals(mapOf("a/a.M" to "ic_a"), map)
    }

    @Test fun presetThemesAreUniqueAndTransparentIsDetected() {
        assertEquals(Themes.PRESETS.size, Themes.PRESETS.map { it.id }.toSet().size)
        assertEquals(Themes.PRESETS.size, Themes.PRESETS.map { it.name.lowercase() }.toSet().size)
        assertTrue(Themes.TRANSPARENT.isTransparent)
        assertFalse(Themes.PRESETS.filter { it.id != "transparent" }.any { it.isTransparent })
        // Custom themes cannot reuse a preset id.
        assertTrue(Themes.listFromJson(listOf(Themes.toJson(Themes.OCEAN))).isEmpty())
    }
}
