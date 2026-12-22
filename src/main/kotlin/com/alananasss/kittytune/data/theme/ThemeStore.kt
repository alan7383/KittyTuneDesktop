package com.alananasss.kittytune.data.theme

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.AtomicFiles
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.theme.AppFont
import com.alananasss.kittytune.ui.theme.AppFonts
import com.alananasss.kittytune.utils.Logger
import com.alananasss.kittytune.ui.theme.normalizedMaterialKolorColorSpecName
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A theme in the user's list: one `.kittytheme` file in the app's folder. */
class SavedTheme(val file: File, val pack: ThemePackage) {
    val id: String get() = file.nameWithoutExtension
    val theme: KittyTheme get() = pack.theme
}

/** The user's saved themes, and the way from the current settings to a theme and back. */
object ThemeStore {
    private val dir: File get() = File(AppDirs.dataDir, "themes").apply { mkdirs() }
    private const val MAX_FILE = 30L * 1024 * 1024

    private val state = MutableStateFlow<List<SavedTheme>>(emptyList())
    val themes: StateFlow<List<SavedTheme>> get() = state

    /** What the app looked like before the last theme was applied, for the undo button. */
    private val before = MutableStateFlow<ThemePackage?>(null)
    val undo: StateFlow<ThemePackage?> get() = before

    fun reload() {
        state.value = dir.listFiles { f -> f.extension == KittyTheme.EXTENSION && f.length() <= MAX_FILE }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file -> runCatching { ThemePackage.decode(file.readBytes()) }.getOrNull()?.let { SavedTheme(file, it) } }
    }

    /** The current look with its image, under [name]. */
    fun capture(name: String): ThemePackage {
        val image = Wallpapers.file(PlayerPreferences().getWallpaperFile())?.readBytes()
        return ThemePackage(current(name), image)
    }

    /** The current look, under [name]. */
    fun current(name: String = ""): KittyTheme {
        val prefs = PlayerPreferences()
        val image = Wallpapers.file(prefs.getWallpaperFile())
        return KittyTheme(
            name = KittyTheme.cleanName(name),
            mode = prefs.getThemeMode(),
            pureBlack = prefs.getPureBlack(),
            seed = prefs.getKeyColor(),
            style = prefs.getColorStyle(),
            spec = normalizedMaterialKolorColorSpecName(prefs.getColorSpec()),
            palette = prefs.getThemePalette(),
            darkSlots = ThemeColors.decode(prefs.getThemeColors(isDark = true)),
            lightSlots = ThemeColors.decode(prefs.getThemeColors(isDark = false)),
            wallpaper = image?.let {
                KittyTheme.WallpaperLook(prefs.getWallpaperBlur(), prefs.getWallpaperDim(), prefs.getWallpaperPanels())
            },
            font = prefs.getAppFont(),
            corners = prefs.getPanelCorners(),
            gap = prefs.getPanelGap(),
            layout = KittyTheme.LAYOUT_KEYS.mapNotNull { key -> Prefs.getString(key, null)?.let { key to it } }.toMap(),
        )
    }

    fun save(name: String): Boolean = write(File(dir, "${UUID.randomUUID()}.${KittyTheme.EXTENSION}"), capture(name))

    /** Replaces [saved] with the current look, keeping its name. */
    fun update(saved: SavedTheme): Boolean = write(saved.file, capture(saved.theme.name))

    fun delete(saved: SavedTheme) {
        saved.file.delete()
        reload()
    }

    /** Adds the theme in [file] to the list without applying it. False when the file is not a theme. */
    fun import(file: File): Boolean {
        if (file.length() > MAX_FILE) return false
        val pack = runCatching { ThemePackage.decodeAny(file.readBytes(), file.name) }.getOrNull() ?: return false
        // Re-encoded through Skia, so what is kept is an image and nothing else the file might have carried.
        val wallpaper = pack.wallpaper?.let { Wallpapers.import(it) }?.let { Wallpapers.file(it)?.readBytes() }
        Wallpapers.prune(PlayerPreferences().getWallpaperFile())
        val theme = pack.theme.copy(
            name = pack.theme.name.ifBlank { KittyTheme.cleanName(file.nameWithoutExtension) },
            wallpaper = pack.theme.wallpaper.takeIf { wallpaper != null },
        )
        return write(File(dir, "${UUID.randomUUID()}.${KittyTheme.EXTENSION}"), ThemePackage(theme, wallpaper))
    }

    fun apply(pack: ThemePackage) {
        before.value = capture("")
        put(pack)
    }

    fun undo() {
        val previous = before.value ?: return
        before.value = null
        put(previous)
    }

    private fun put(pack: ThemePackage) {
        val prefs = PlayerPreferences()
        val theme = pack.theme
        prefs.setTrackDynamicTheme(false)
        prefs.setThemeMode(theme.mode)
        prefs.setPureBlack(theme.pureBlack)
        val palette = ThemePalettes.byId(theme.palette)
        if (palette != null) {
            prefs.setThemePalette(palette.id, theme.seed)
        } else {
            prefs.setKeyColor(theme.seed)
            prefs.setColorStyle(theme.style)
            prefs.setColorSpec(theme.spec)
        }
        prefs.setThemeColors(isDark = true, ThemeColors.encode(theme.darkSlots))
        prefs.setThemeColors(isDark = false, ThemeColors.encode(theme.lightSlots))

        val image = if (theme.wallpaper != null) pack.wallpaper?.let { Wallpapers.import(it) } else null
        theme.wallpaper?.let {
            prefs.setWallpaperBlur(it.blur)
            prefs.setWallpaperDim(it.dim)
            prefs.setWallpaperPanels(it.panels)
        }
        prefs.setWallpaperFile(image)
        prefs.setPanelCorners(theme.corners)
        prefs.setPanelGap(theme.gap)
        Wallpapers.prune(image)

        // A font this machine does not have would only fall back to something unrelated: keep the current one.
        theme.font?.let(AppFont::parse)?.takeIf { it in AppFonts.pickerOptions() }?.let { prefs.setAppFont(it.id) }
        theme.layout.forEach { (key, value) -> if (key in KittyTheme.LAYOUT_KEYS) Prefs.putString(key, value) }
    }

    private fun write(target: File, pack: ThemePackage): Boolean = runCatching {
        val temporary = File(target.parentFile, "${target.name}.tmp")
        temporary.writeBytes(pack.encode())
        AtomicFiles.replace(temporary, target)
        reload()
    }.onFailure { Logger.e("ThemeStore", "Could not save the theme: $it") }.isSuccess
}
