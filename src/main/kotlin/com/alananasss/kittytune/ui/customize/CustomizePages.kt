@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.alananasss.kittytune.ui.customize

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.NativeFileDialog
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.theme.KittyTheme
import com.alananasss.kittytune.data.theme.SavedTheme
import com.alananasss.kittytune.data.theme.ThemeStore
import com.alananasss.kittytune.data.theme.Wallpapers
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.settingHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- colours

private const val FEW_PALETTES = 12

// ---------------------------------------------------------------- wallpaper and panels

@Composable
fun WallpaperPage() {
    val prefs = remember { PlayerPreferences() }
    val theme by currentTheme()
    var draft by remember(theme) { mutableStateOf(theme) }
    val look = rememberCurrentLook(draft)
    val scope = rememberCoroutineScope()
    val s = MaterialTheme.colorScheme
    val wallpaper = theme.wallpaper

    fun choose() = NativeFileDialog.launch {
        val type = NativeFileDialog.FileType(str("wallpaper_title"), listOf("jpg", "jpeg", "png", "webp", "bmp"))
        val picked = openFile(str("wallpaper_choose"), type) ?: return@launch
        val stored = withContext(Dispatchers.IO) { Wallpapers.import(picked) }
        if (stored == null) Toaster.show(str("wallpaper_rejected")) else {
            prefs.setWallpaperFile(stored)
            withContext(Dispatchers.IO) { Wallpapers.prune(stored) }
        }
    }

    StudioPage {
        Box(
            Modifier.fillMaxWidth().settingHighlight("wallpaper_title", RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp)).background(s.secondaryContainer).padding(24.dp),
            Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                ThemePreview(look, Modifier.widthIn(max = 620.dp).fillMaxWidth().shadow(16.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(Icons.Rounded.Image, str(if (wallpaper != null) "wallpaper_change" else "wallpaper_choose")) { choose() }
                    if (wallpaper != null) {
                        val plain = ButtonDefaults.buttonColors(s.surfaceContainerLow, s.onSurface)
                        PillButton(Icons.Rounded.Colorize, str("wallpaper_match_colors"), colors = plain) {
                            scope.launch {
                                val seed = withContext(Dispatchers.IO) { Wallpapers.file(prefs.getWallpaperFile())?.let(Wallpapers::seedOf) }
                                if (seed != null) {
                                    prefs.setTrackDynamicTheme(false)
                                    prefs.setKeyColor(seed.toArgb())
                                    prefs.setColorStyle("TonalSpot")
                                }
                            }
                        }
                        PillButton(Icons.Rounded.Delete, str("wallpaper_remove"), colors = plain) {
                            prefs.setWallpaperFile(null)
                            scope.launch(Dispatchers.IO) { Wallpapers.prune(null) }
                        }
                    }
                }
            }
        }

        if (wallpaper != null) {
            SectionTitle(str("wallpaper_title"), str("wallpaper_panels_note"))
            ControlGroup {
                SliderRow(str("wallpaper_blur"), prefs.getWallpaperBlur(), 0..100, leading = { RowIcon(Icons.Rounded.BlurOn) }) { prefs.setWallpaperBlur(it) }
                SliderRow(
                    str("wallpaper_dim"), prefs.getWallpaperDim(), 0..90, leading = { RowIcon(Icons.Rounded.Brightness4) },
                    onDrag = { draft = theme.copy(wallpaper = wallpaper.copy(dim = it)) },
                ) { prefs.setWallpaperDim(it) }
                SliderRow(
                    str("wallpaper_panels"), prefs.getWallpaperPanels(), 20..100, leading = { RowIcon(Icons.Rounded.Opacity) },
                    onDrag = { draft = theme.copy(wallpaper = wallpaper.copy(panels = it)) },
                ) { prefs.setWallpaperPanels(it) }
            }
        }

        SectionTitle(str("panels_title"), str("panels_sub"), Modifier.settingHighlight("panels_title"))
        ControlGroup {
            SliderRow(
                str("panels_corners"), theme.corners, 0..KittyTheme.MAX_CORNERS, suffix = "",
                leading = { Box(Modifier.size(48.dp).clip(RoundedCornerShape((it * 0.75f).dp)).background(s.primary)) },
                onDrag = { draft = theme.copy(corners = it) },
            ) { prefs.setPanelCorners(it) }
            SliderRow(
                str("panels_gap"), theme.gap, KittyTheme.MIN_GAP..KittyTheme.MAX_GAP, suffix = "",
                leading = { gap ->
                    Row(Modifier.size(48.dp), Arrangement.spacedBy((gap * 0.7f).dp)) {
                        repeat(2) { Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(s.primary)) }
                    }
                },
                onDrag = { draft = theme.copy(gap = it) },
            ) { prefs.setPanelGap(it) }
        }
    }
}

@Composable
private fun RowIcon(icon: ImageVector) =
    ShapeIcon(icon, CircleShape, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)

// ---------------------------------------------------------------- my themes

private val themeFile get() = NativeFileDialog.FileType(str("my_themes_title"), listOf(KittyTheme.EXTENSION, "json"))

@Composable
fun MyThemesPage() {
    val saved by ThemeStore.themes.collectAsState()
    val current by currentTheme()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<SavedTheme?>(null) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { ThemeStore.reload() } }

    fun save() {
        val chosen = name
        if (chosen.isBlank()) return
        name = ""
        scope.launch(Dispatchers.IO) { if (!ThemeStore.save(chosen)) Toaster.show(str("theme_save_failed")) }
    }

    StudioPage {
        val s = MaterialTheme.colorScheme
        Column(Modifier.settingHighlight("my_themes_save_title")) {
            SectionTitle(str("my_themes_save_title"), str("my_themes_save_sub"))
            Row(
                Modifier.padding(top = 14.dp).fillMaxWidth().clip(CircleShape).background(s.surfaceContainerHigh).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = name,
                    onValueChange = { name = it.take(KittyTheme.MAX_NAME) },
                    placeholder = { Text(str("my_themes_name_hint")) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardActions = KeyboardActions { save() },
                    modifier = Modifier.weight(1f).trackTextInput(),
                )
                PillButton(Icons.Rounded.Save, str("btn_save"), enabled = name.isNotBlank()) { save() }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(str("my_themes_title"), modifier = Modifier.weight(1f))
            UndoButton()
            PillButton(Icons.Rounded.FileUpload, str("theme_import"), colors = tonalButton()) {
                NativeFileDialog.launch {
                    val picked = openFile(str("theme_import"), themeFile) ?: return@launch
                    val ok = withContext(Dispatchers.IO) { ThemeStore.import(picked) }
                    if (!ok) Toaster.show(str("theme_rejected"))
                }
            }
        }

        if (saved.isEmpty()) {
            EmptyState(Icons.Rounded.Palette, MaterialShapes.Cookie9Sided.toShape(), str("my_themes_empty"))
        }
        AdaptiveGrid(saved, minWidth = 270.dp, maxColumns = 3) { item ->
            val look = rememberThemeLook(item.theme, item.pack) { item.pack.wallpaper }
            ThemeCard(
                name = item.theme.name,
                isActive = item.theme.looksLike(current),
                onClick = { scope.launch(Dispatchers.IO) { ThemeStore.apply(item.pack) } },
                picture = { ThemePreview(look, Modifier.fillMaxWidth()) },
            ) {
                var open by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.MoreVert, str("btn_more")) }
                    DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp)) {
                        @Composable
                        fun entry(icon: ImageVector, label: String, color: Color = s.onSurface, action: () -> Unit) = DropdownMenuItem(
                            text = { Text(label) }, leadingIcon = { Icon(icon, null) }, onClick = { open = false; action() },
                            colors = MenuDefaults.itemColors(textColor = color, leadingIconColor = color),
                        )
                        entry(Icons.Rounded.Save, str("theme_update_saved")) { scope.launch(Dispatchers.IO) { ThemeStore.update(item) } }
                        entry(Icons.Rounded.FileDownload, str("theme_export")) {
                            NativeFileDialog.launch {
                                val target = saveFile(str("theme_export"), fileNameOf(item.theme.name), KittyTheme.EXTENSION) ?: return@launch
                                val ok = withContext(Dispatchers.IO) { runCatching { target.writeBytes(item.pack.encode()) }.isSuccess }
                                if (!ok) Toaster.show(str("theme_save_failed"))
                            }
                        }
                        entry(Icons.Rounded.Delete, str("btn_delete"), s.error) { deleting = item }
                    }
                }
            }
        }
    }

    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(str("theme_delete_title", item.theme.name)) },
            text = { Text(str("theme_delete_text")) },
            confirmButton = {
                Button(
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError),
                    onClick = { deleting = null; scope.launch(Dispatchers.IO) { ThemeStore.delete(item) } },
                ) { Text(str("btn_delete")) }
            },
            dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { deleting = null }) { Text(str("btn_cancel")) } },
        )
    }
}

/** Back to the look from before the last theme was applied. */
@Composable
private fun UndoButton() {
    val previous by ThemeStore.undo.collectAsState()
    val scope = rememberCoroutineScope()
    if (previous != null) {
        Tip(str("theme_undo")) {
            FilledTonalIconButton({ scope.launch(Dispatchers.IO) { ThemeStore.undo() } }, modifier = Modifier.size(48.dp), shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.AutoMirrored.Rounded.Undo, str("theme_undo"))
            }
        }
    }
}

private fun fileNameOf(name: String): String = name.map { if (it.isLetterOrDigit() || it in " -_") it else '_' }.joinToString("").trim().ifBlank { "theme" }
