package app.mooncat.launcher.core

/** A theme is a named set of ARGB colors. */
data class ThemeSpec(
    val id: String,
    val name: String,
    val background: Int,
    val surface: Int,
    val text: Int,
    val textMuted: Int,
    val accent: Int,
    val onAccent: Int,
    val divider: Int,
    val isDark: Boolean,
) {
    fun colors(): Map<String, Int> = linkedMapOf(
        "background" to background,
        "surface" to surface,
        "text" to text,
        "textMuted" to textMuted,
        "accent" to accent,
        "onAccent" to onAccent,
        "divider" to divider,
    )

    fun withColor(key: String, value: Int): ThemeSpec = when (key) {
        "background" -> copy(background = value)
        "surface" -> copy(surface = value)
        "text" -> copy(text = value)
        "textMuted" -> copy(textMuted = value)
        "accent" -> copy(accent = value)
        "onAccent" -> copy(onAccent = value)
        "divider" -> copy(divider = value)
        else -> this
    }
}

object Themes {
    const val LUNAR_ID = "lunar"
    const val LIGHT_ID = "light"
    const val AMOLED_ID = "amoled"
    const val MAX_CUSTOM = 50
    const val MAX_FILE_BYTES = 64 * 1024

    private val HEX = Regex("^#[0-9A-Fa-f]{8}$")

    val KEYS = listOf("background", "surface", "text", "textMuted", "accent", "onAccent", "divider")

    // Colors taken from the Moon Cat logo: night navy, violet and moon lilac.
    val LUNAR = ThemeSpec(
        id = LUNAR_ID, name = "Lunar",
        background = argb("#FF15182E"), surface = argb("#FF1F2342"),
        text = argb("#FFEDEBFF"), textMuted = argb("#FFA7A3D1"),
        accent = argb("#FFC4B5FD"), onAccent = argb("#FF15182E"),
        divider = argb("#FF2E3360"), isDark = true,
    )
    val LIGHT = ThemeSpec(
        id = LIGHT_ID, name = "Claro",
        background = argb("#FFF6F4FF"), surface = argb("#FFFFFFFF"),
        text = argb("#FF1B1D33"), textMuted = argb("#FF5D5F80"),
        accent = argb("#FF5B3FD6"), onAccent = argb("#FFFFFFFF"),
        divider = argb("#FFDAD6F2"), isDark = false,
    )
    val AMOLED = ThemeSpec(
        id = AMOLED_ID, name = "AMOLED",
        background = argb("#FF000000"), surface = argb("#FF0D0D14"),
        text = argb("#FFF2F0FF"), textMuted = argb("#FF9894B8"),
        accent = argb("#FFC4B5FD"), onAccent = argb("#FF000000"),
        divider = argb("#FF1C1B29"), isDark = true,
    )
    val PRESETS = listOf(LUNAR, LIGHT, AMOLED)

    fun resolve(id: String, custom: List<ThemeSpec>): ThemeSpec =
        PRESETS.firstOrNull { it.id == id } ?: custom.firstOrNull { it.id == id } ?: LUNAR

    // ------------------------------------------------------------ colors

    fun argb(hex: String): Int = parseColor(hex) ?: throw IllegalArgumentException(hex)

    /** Accepts only #AARRGGBB. */
    fun parseColor(hex: String): Int? =
        if (HEX.matches(hex)) hex.substring(1).toLong(16).toInt() else null

    fun formatColor(color: Int): String =
        "#" + (color.toLong() and 0xFFFFFFFFL).toString(16).uppercase().padStart(8, '0')

    /** Relative luminance (0..1) to decide light/dark status bars. */
    fun luminance(color: Int): Double {
        fun ch(shift: Int): Double {
            val c = ((color shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }

    // ------------------------------------------------------------ names

    sealed class NameCheck {
        object Ok : NameCheck()
        object Empty : NameCheck()
        object Duplicate : NameCheck()
        object TooMany : NameCheck()
    }

    /** Names are unique ignoring case, across presets and custom themes. */
    fun checkName(name: String, custom: List<ThemeSpec>, exceptId: String? = null, adding: Boolean = true): NameCheck {
        val n = name.trim()
        if (n.isEmpty()) return NameCheck.Empty
        val taken = (PRESETS + custom).any { it.id != exceptId && it.name.equals(n, ignoreCase = true) }
        if (taken) return NameCheck.Duplicate
        if (adding && custom.size >= MAX_CUSTOM) return NameCheck.TooMany
        return NameCheck.Ok
    }

    /** Proposes "Name 2", "Name 3"... for duplicates and imports. */
    fun uniqueName(base: String, custom: List<ThemeSpec>): String {
        val clean = base.trim().ifEmpty { "Tema" }.take(MAX_NAME - 4)
        if (checkName(clean, custom, adding = false) == NameCheck.Ok) return clean
        var i = 2
        while (true) {
            val candidate = "$clean $i"
            if (checkName(candidate, custom, adding = false) == NameCheck.Ok) return candidate
            i++
        }
    }

    // ------------------------------------------------------------ codec

    fun toJson(t: ThemeSpec): Map<String, Any?> = linkedMapOf(
        "format" to "mooncat-theme",
        "version" to 1,
        "id" to t.id,
        "name" to t.name,
        "dark" to t.isDark,
        "colors" to t.colors().mapValues { formatColor(it.value) },
    )

    fun listToJson(list: List<ThemeSpec>) = list.map { toJson(it) }

    fun listFromJson(l: List<Any?>): List<ThemeSpec> = l.mapNotNull { v ->
        @Suppress("UNCHECKED_CAST")
        val m = v as? Map<String, Any?> ?: return@mapNotNull null
        val id = m.str("id") ?: return@mapNotNull null
        if (PRESETS.any { it.id == id }) return@mapNotNull null
        runCatching { fromMap(m, id) }.getOrNull()
    }.distinctBy { it.id }.take(MAX_CUSTOM)

    class ImportException(message: String) : Exception(message)

    /**
     * Validates a whole theme file before anything is written. Only known color keys
     * in #AARRGGBB are read; unknown keys are ignored; one bad known value rejects the file.
     * Missing colors come from Lunar.
     */
    fun importFile(bytes: ByteArray, newId: String, custom: List<ThemeSpec>): ThemeSpec {
        if (bytes.size > MAX_FILE_BYTES) throw ImportException("too_large")
        if (custom.size >= MAX_CUSTOM) throw ImportException("too_many")
        val text = String(bytes, Charsets.UTF_8)
        val m = try { Json.parseObject(text) } catch (e: Exception) { throw ImportException("not_json") }
        val theme = fromMap(m, newId)
        return theme.copy(name = uniqueName(theme.name, custom))
    }

    fun exportFile(t: ThemeSpec): ByteArray = Json.write(toJson(t)).toByteArray(Charsets.UTF_8)

    private fun fromMap(m: Map<String, Any?>, id: String): ThemeSpec {
        val colors = m.obj("colors") ?: throw ImportException("no_colors")
        var theme = LUNAR.copy(id = id, name = (m.str("name") ?: "").trim().take(MAX_NAME).ifEmpty { "Tema" })
        var known = 0
        for (key in KEYS) {
            val raw = colors[key] ?: continue
            val value = (raw as? String)?.let { parseColor(it) } ?: throw ImportException("bad_color:$key")
            theme = theme.withColor(key, value)
            known++
        }
        if (known == 0) throw ImportException("no_colors")
        val dark = m.bool("dark") ?: (luminance(theme.background) < 0.5)
        return theme.copy(isDark = dark)
    }
}
