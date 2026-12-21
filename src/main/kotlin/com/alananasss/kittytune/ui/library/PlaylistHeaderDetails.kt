@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.alananasss.kittytune.ui.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str

/** SoundCloud's tag_list, "rap \"lo fi\" chill", as its tags: quoted ones keep their spaces. */
internal fun parseTagList(raw: String?): List<String> =
    Regex("\"([^\"]+)\"|(\\S+)").findAll(raw.orEmpty()).map { (it.groupValues[1].ifBlank { it.groupValues[2] }).trim() }
        .filter { it.isNotBlank() && !it.contains('=') }.distinct().toList()

private fun parseReleaseTime(raw: String?): Long? = raw?.let {
    runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull()
        ?: runCatching { java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(it)?.time }.getOrNull()
        ?: runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(it)?.time }.getOrNull()
}?.takeIf { it != 0L }

private fun compact(n: Int): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale.ROOT, "%.1fM", n / 1_000_000.0).replace(".0M", "M")
    n >= 1_000 -> String.format(java.util.Locale.ROOT, "%.1fK", n / 1_000.0).replace(".0K", "K")
    else -> n.toString()
}

@Composable
private fun Fact(icon: ImageVector, text: String, onClick: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val baseBg = scheme.surfaceContainerHighest.copy(alpha = 0.85f)
    val bg by animateColorAsState(
        targetValue = if (onClick != null && hovered) androidx.compose.ui.graphics.lerp(baseBg, scheme.primary, 0.16f) else baseBg,
        animationSpec = tween(140),
        label = "factBg",
    )
    Row(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .then(
                if (onClick != null) {
                    Modifier
                        .hoverable(interaction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(start = 10.dp, end = if (onClick != null) 8.dp else 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = scheme.primary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (onClick != null) {
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/**
 * What a playlist header had room for and did not say: how many like and repost it, when it last changed (or,
 * for an album, when it came out), what its maker wrote about it (selectable to copy, with an explicit expand
 * toggle only when truncated), and its genre and tags as chips that open the tag's page.
 */
@Composable
internal fun PlaylistHeaderDetails(
    likes: Int?,
    reposts: Int?,
    updated: String?,
    releaseDate: String?,
    description: String?,
    genre: String?,
    tagList: String?,
    onTag: (String) -> Unit,
    onLikesClick: (() -> Unit)? = null,
    onRepostsClick: (() -> Unit)? = null,
) {
    val locale = com.alananasss.kittytune.core.Strings.locale()
    val updatedMs = remember(updated) { com.alananasss.kittytune.data.network.parseSoundCloudTimestampMs(updated).takeIf { it > 0L } }
    val releaseMs = remember(releaseDate) { parseReleaseTime(releaseDate) }
    val tags = remember(genre, tagList) { (listOfNotNull(genre?.takeIf { it.isNotBlank() }) + parseTagList(tagList)).distinctBy { it.lowercase() }.take(6) }
    val hasFacts = (likes ?: 0) > 0 || (reposts ?: 0) > 0 || updatedMs != null || releaseMs != null
    val about = description?.trim()?.takeIf { it.isNotEmpty() }?.let { com.alananasss.kittytune.ui.profile.decodeHtmlEntities(it) }
    if (!hasFacts && about == null && tags.isEmpty()) return

    // Recessed tonal shelf across the hero width so long facts/descriptions never push the cover down.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.80f))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (hasFacts) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                likes?.takeIf { it > 0 }?.let { Fact(Icons.Rounded.Favorite, com.alananasss.kittytune.core.pluralStr("playlist_likes_count", it, compact(it)), onClick = onLikesClick) }
                reposts?.takeIf { it > 0 }?.let { Fact(Icons.Rounded.Repeat, com.alananasss.kittytune.core.pluralStr("playlist_reposts_count", it, compact(it)), onClick = onRepostsClick) }
                if (releaseMs != null) {
                    Fact(Icons.Rounded.CalendarMonth, java.text.SimpleDateFormat("d MMM yyyy", locale).format(java.util.Date(releaseMs)))
                } else if (updatedMs != null) {
                    com.alananasss.kittytune.ui.profile.agoLabel(updatedMs)?.let { ago ->
                        Fact(Icons.Rounded.Update, str("playlist_updated", ago))
                    }
                }
            }
        }
        if (about != null) {
            var expanded by remember(about) { mutableStateOf(false) }
            var hasOverflow by remember(about) { mutableStateOf(false) }
            Column(
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SelectionContainer {
                    Text(
                        about,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                        maxLines = if (expanded) 12 else 3,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { layout ->
                            if (!expanded) hasOverflow = layout.hasVisualOverflow
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (hasOverflow || expanded) {
                    DisableSelection {
                        Text(
                            text = str(if (expanded) "detail_show_less" else "detail_show_more"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { expanded = !expanded }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
                        )
                    }
                }
            }
        }
        if (tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { tag ->
                    Text(
                        "#$tag",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable { onTag(tag) }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}
