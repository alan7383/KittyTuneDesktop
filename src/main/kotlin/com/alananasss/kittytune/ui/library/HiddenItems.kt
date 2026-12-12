package com.alananasss.kittytune.ui.library

import com.alananasss.kittytune.core.trackTextInput
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.LibraryHidden

/**
 * The way back to what was hidden from the library (tester's list, 68): a tonal button among the library's own tools,
 * with how many things are hidden on it, there only while something is. It opens [HiddenItemsDialog].
 */
@Composable
internal fun HiddenItemsButton(modifier: Modifier = Modifier) {
    val entries by LibraryHidden.entries.collectAsState()
    if (entries.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    if (open) HiddenItemsDialog(onDismiss = { open = false })
    com.alananasss.kittytune.ui.common.Tip(str("lib_hidden_row", entries.size)) {
        androidx.compose.material3.BadgedBox(
            badge = { androidx.compose.material3.Badge { Text(entries.size.coerceAtMost(99).toString()) } },
            modifier = modifier,
        ) {
            androidx.compose.material3.FilledTonalIconButton(
                onClick = { open = true },
                shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.Rounded.VisibilityOff, contentDescription = str("lib_hidden_title"), modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Everything hidden from the library, to bring back one at a time or all at once, findable by name when there are
 * many. Each item shows as it showed in the library, with what kind of thing it is and when it was hidden.
 */
@Composable
internal fun HiddenItemsDialog(onDismiss: () -> Unit) {
    val entries by LibraryHidden.entries.collectAsState()
    var query by remember { mutableStateOf("") }
    val shown = remember(entries, query) {
        if (query.isBlank()) entries
        else entries.filter { it.title.contains(query, ignoreCase = true) || it.subtitle?.contains(query, ignoreCase = true) == true }
    }
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.width(520.dp)) {
            Column(Modifier.padding(24.dp).animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = scheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(str("lib_hidden_title"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Text(str("lib_hidden_desc"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                if (entries.size > SEARCH_FROM) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = { Text(str("lib_hidden_search")) },
                        shape = CircleShape,
                        // Text input, or the one-key shortcuts (L likes, R reposts…) would fire while typing.
                        modifier = Modifier.fillMaxWidth().trackTextInput(),
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (entries.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Text(str("lib_hidden_empty"), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                        items(shown, key = { it.key }) { entry -> HiddenItemRow(entry) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = { LibraryHidden.showAll() }, shapes = ButtonDefaults.shapes()) { Text(str("lib_hidden_show_all")) }
                        Spacer(Modifier.width(8.dp))
                    }
                    FilledTonalButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(str("btn_close")) }
                }
            }
        }
    }
}

@Composable
private fun HiddenItemRow(entry: LibraryHidden.Entry) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (!entry.artworkUrl.isNullOrBlank()) {
                AsyncImage(model = entry.artworkUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp))
            } else {
                Icon(kindIcon(entry.kind), contentDescription = null, tint = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(kindLabel(entry.kind), entry.subtitle?.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        FilledTonalButton(onClick = { LibraryHidden.show(entry.key) }, shapes = ButtonDefaults.shapes()) {
            Text(str("lib_hidden_show"))
        }
    }
}

private fun kindIcon(kind: LibraryHidden.Kind) = when (kind) {
    LibraryHidden.Kind.UPLOAD -> Icons.Rounded.CloudUpload
    LibraryHidden.Kind.FOLDER -> Icons.Rounded.Folder
    else -> Icons.Rounded.MusicNote
}

@Composable
private fun kindLabel(kind: LibraryHidden.Kind): String = when (kind) {
    LibraryHidden.Kind.UPLOAD -> str("lib_your_uploads")
    LibraryHidden.Kind.ALBUM -> str("release_kind_album")
    LibraryHidden.Kind.PLAYLIST -> str("search_kind_playlist")
    LibraryHidden.Kind.FOLDER -> str("lib_folders")
}


/** From how many hidden items the manager offers a search. */
private const val SEARCH_FROM = 8

/** Hides [entry] from the library and says so. */
internal fun hideFromLibrary(entry: LibraryHidden.Entry) {
    LibraryHidden.hide(entry)
    com.alananasss.kittytune.core.Toaster.confirm(str("lib_hidden_toast"))
}
