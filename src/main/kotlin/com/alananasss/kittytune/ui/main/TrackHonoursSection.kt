@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.UserAvatar
import com.alananasss.kittytune.ui.player.FanPeriod
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.TopFan
import com.alananasss.kittytune.ui.player.TrackBadge
import com.alananasss.kittytune.ui.player.hasSoundCloudComments
import com.alananasss.kittytune.ui.player.wording
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Who plays the track the most and what it has earned, as two more pills in the row of its numbers. Each shows the
 * pictures of what it opens, and is there only when its setting is on and SoundCloud has something for the track.
 */
@Composable
internal fun TrackHonoursPills(vm: PlayerViewModel, track: Track) {
    val prefs = remember { PlayerPreferences() }
    val fansShown by remember { prefs.panelTopFansShownFlow() }.collectAsState(prefs.getPanelTopFansShown())
    val badgesShown by remember { prefs.panelBadgesShownFlow() }.collectAsState(prefs.getPanelBadgesShown())
    val honours = vm.trackHonours
    val id = if (track.hasSoundCloudComments()) track.id else 0L
    LaunchedEffect(id, fansShown, badgesShown) { honours.load(id, fansShown, badgesShown) }
    if (honours.trackId != id) return

    var fansOpen by remember(id) { mutableStateOf(false) }
    var badgesOpen by remember(id) { mutableStateOf(false) }
    if (fansShown && honours.hasFans) {
        val top = honours.fans[FanPeriod.ALL_TIME].orEmpty().ifEmpty { honours.fans[FanPeriod.FIRST_WEEK].orEmpty() }
        HonoursPill(str("top_fans_title"), tip = str("top_fans_first", top.first().name), onClick = { fansOpen = true }) { picture ->
            top.take(3).forEach { UserAvatar(it.avatarUrl, picture) }
        }
    }
    if (badgesShown && honours.hasBadges) {
        val earned = honours.badges.filter { it.earnedAt != null }
        HonoursPill(str("badges_title"), tip = pluralStr("badges_earned", earned.size, earned.size), onClick = { badgesOpen = true }) { picture ->
            earned.take(3).forEach { AsyncImage(it.icon, contentDescription = null, modifier = picture) }
        }
    }
    if (fansOpen) TopFansDialog(
        fans = honours.fans,
        onFan = { fansOpen = false; vm.navigateToArtist(it.userId) },
        onHide = honours::hide,
        onClose = { fansOpen = false },
        steps = { TopFanStepsRow(vm, track) },
    )
    if (badgesOpen) BadgesDialog(honours.badges) { badgesOpen = false }
}

/** Sized like the pills of numbers it sits with. */
@Composable
internal fun HonoursPill(label: String, tip: String, onClick: () -> Unit, pictures: @Composable (Modifier) -> Unit) {
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    Tip(tip) {
        Surface(shape = CircleShape, color = container, modifier = Modifier.clip(CircleShape).clickable(onClick = onClick)) {
            Row(
                Modifier.padding(start = 5.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    pictures(Modifier.size(20.dp).background(container, CircleShape).padding(1.dp).clip(CircleShape))
                }
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun HonoursDialog(title: String, onClose: () -> Unit, size: Modifier = Modifier.height(540.dp), content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.width(440.dp).then(size),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    FilledTonalIconButton(shapes = IconButtonDefaults.shapes(), onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }
                content()
            }
        }
    }
}

internal fun rowShape(index: Int, last: Int): Shape {
    val top = if (index == 0) 20.dp else 4.dp
    val bottom = if (index == last) 20.dp else 4.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
internal fun TopFansDialog(
    fans: Map<FanPeriod, List<TopFan>>,
    onFan: (TopFan) -> Unit,
    onHide: (FanPeriod, TopFan) -> Unit,
    onClose: () -> Unit,
    steps: @Composable () -> Unit = {},
) {
    var period by remember { mutableStateOf(if (fans[FanPeriod.ALL_TIME].isNullOrEmpty()) FanPeriod.FIRST_WEEK else FanPeriod.ALL_TIME) }
    var hiding by remember { mutableStateOf<TopFan?>(null) }
    HonoursDialog(str("top_fans_title"), onClose) {
        ExpressiveConnectedButtonGroup(
            options = FanPeriod.entries,
            selectedOption = period,
            onOptionSelected = { period = it },
            fillMaxWidth = true,
            uncheckedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            labelProvider = { Text(str(if (it == FanPeriod.ALL_TIME) "top_fans_all_time" else "top_fans_first_week"), maxLines = 1) },
        )
        Text(
            str(if (period == FanPeriod.ALL_TIME) "top_fans_all_time_sub" else "top_fans_first_week_sub"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        steps()
        val shown = fans[period].orEmpty()
        if (shown.isEmpty()) Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.size(96.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(44.dp))
            }
            Text(str("top_fans_none"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        } else LazyColumn(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(shown, key = { _, fan -> "$period${fan.userId}" }) { index, fan ->
                FanRow(index, fan, rowShape(index, shown.lastIndex), onClick = { onFan(fan) }, onHide = { hiding = fan })
            }
        }
    }
    hiding?.let { fan ->
        EscapableAlertDialog(
            onDismissRequest = { hiding = null },
            icon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null) },
            title = { Text(str("top_fans_hide_title", fan.name), textAlign = TextAlign.Center) },
            text = { Text(str("top_fans_hide_text")) },
            confirmButton = {
                Button(
                    onClick = { hiding = null; onHide(period, fan) },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError),
                ) { Text(str("top_fans_hide")) }
            },
            dismissButton = { TextButton(onClick = { hiding = null }, shapes = ButtonDefaults.shapes()) { Text(str("btn_cancel")) } },
        )
    }
}

@Composable
private fun FanRow(index: Int, fan: TopFan, shape: Shape, onClick: () -> Unit, onHide: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = shape, color = scheme.surfaceContainerHighest) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val first = index == 0
            Box(
                Modifier.size(32.dp).background(
                    if (first) scheme.primary else scheme.surfaceContainerHigh,
                    if (first) MaterialShapes.Cookie9Sided.toShape() else CircleShape,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text("${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (first) scheme.onPrimary else scheme.onSurfaceVariant)
            }
            UserAvatar(fan.avatarUrl, Modifier.size(40.dp).clip(CircleShape))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(fan.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (fan.verified) Icon(Icons.Rounded.Verified, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                }
                Text(pluralStr("top_fans_plays", fan.plays, fan.plays), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            if (fan.canHide) Tip(str("top_fans_hide")) {
                FilledTonalIconButton(onClick = onHide, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = str("top_fans_hide"), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
internal fun BadgesDialog(badges: List<TrackBadge>, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    HonoursDialog(str("badges_title"), onClose) {
        LazyColumn(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(badges) { index, badge ->
                val earned = badge.earnedAt != null
                val (text, count) = badge.wording() ?: (null to null)
                fun written(part: String) = if (count != null) str("badge_${text}_$part", count) else str("badge_${text}_$part")
                Surface(shape = rowShape(index, badges.lastIndex), color = if (earned) scheme.surfaceContainerHighest else scheme.surfaceContainer) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AsyncImage(badge.icon, contentDescription = null, modifier = Modifier.size(52.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (text != null) written("name") else badge.kind.lowercase().replace('_', ' ').replaceFirstChar(Char::uppercase),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (earned) scheme.onSurface else scheme.onSurfaceVariant,
                            )
                            if (text != null) Text(written(if (earned) "earned" else "locked"), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                            badge.earnedAt?.let { Text(str("badge_earned_on", dayOf(it)), style = MaterialTheme.typography.labelSmall, color = scheme.primary) }
                        }
                    }
                }
            }
        }
    }
}

private fun dayOf(epochSeconds: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Strings.locale()).format(Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()))
