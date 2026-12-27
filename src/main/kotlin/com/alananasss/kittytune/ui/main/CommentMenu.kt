@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.openUrl
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.Comment
import com.alananasss.kittytune.ui.common.EmojiImage
import com.alananasss.kittytune.ui.common.EmojiText
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.UserAvatar
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.TrackReaction
import com.alananasss.kittytune.ui.player.TrackReactions
import com.alananasss.kittytune.ui.player.commentReportUrl
import com.alananasss.kittytune.ui.player.repliesLeft
import com.alananasss.kittytune.utils.makeTimeString

/** What asks to be confirmed before it is sent to SoundCloud. */
private enum class CommentQuestion { DELETE, REPORT, BLOCK }

/** The bin on one's own comments, and everything else that can be done with a comment behind the three dots. */
@Composable
internal fun CommentMenu(comment: Comment, vm: PlayerViewModel) {
    val rights = vm.rightsOver(comment)
    var open by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf<CommentQuestion?>(null) }
    val clipboard = LocalClipboardManager.current

    if (rights.delete && !rights.report) {
        SmallAction(Icons.Rounded.DeleteOutline, str("btn_delete"), MaterialTheme.colorScheme.error) { question = CommentQuestion.DELETE }
    }
    Box {
        SmallAction(Icons.Rounded.MoreHoriz, str("comment_menu"), MaterialTheme.colorScheme.onSurfaceVariant) { open = true }
        DropdownMenuPopup(expanded = open, onDismissRequest = { open = false }) {
            val read = listOfNotNull(
                comment.trackTimestamp?.takeIf { it > 0 }?.let { at ->
                    CommentAction(str("comment_play_from", makeTimeString(at)), Icons.AutoMirrored.Rounded.PlaylistPlay) { vm.playFromComment(at) }
                },
                comment.user?.id?.takeIf { it > 0 }?.let { author ->
                    CommentAction(str("messages_view_profile"), Icons.Rounded.Person) { vm.showCommentsSheet = false; vm.navigateToArtist(author) }
                },
                CommentAction(str("comment_copy"), Icons.Rounded.ContentCopy) {
                    clipboard.setText(AnnotatedString(comment.body))
                    Toaster.confirm(str("comment_copied"))
                },
            )
            val moderate = buildList {
                if (rights.report) {
                    add(CommentAction(str("comment_report"), Icons.Rounded.Flag) {
                        openUrl(commentReportUrl(vm.currentUserId, comment.id, vm.commentPageTrack?.secretToken))
                    })
                    add(CommentAction(str(if (rights.reportDeletes) "comment_report_delete" else "comment_report_spam"), Icons.Rounded.Report) {
                        question = CommentQuestion.REPORT
                    })
                }
                if (rights.block) add(CommentAction(str("comment_block_user"), Icons.Rounded.Block) { question = CommentQuestion.BLOCK })
            }
            val delete = if (!rights.delete) emptyList()
            else listOf(CommentAction(str("btn_delete"), Icons.Rounded.DeleteOutline, danger = true) { question = CommentQuestion.DELETE })
            CommentActionGroups(listOf(read, moderate, delete).filter { it.isNotEmpty() }) { open = false }
        }
    }

    val close = { question = null }
    when (question) {
        CommentQuestion.DELETE -> ConfirmCommentAction(
            Icons.Rounded.DeleteOutline, str("dialog_delete_comment_title"), str("dialog_delete_comment_msg"), str("btn_delete"),
            onConfirm = { vm.deleteComment(comment) }, onClose = close,
        )
        CommentQuestion.REPORT -> {
            val label = str(if (rights.reportDeletes) "comment_report_delete" else "comment_report_spam")
            ConfirmCommentAction(
                Icons.Rounded.Report, label, str(if (rights.reportDeletes) "comment_report_delete_msg" else "comment_report_spam_msg"), label,
                onConfirm = { vm.reportComment(comment) }, onClose = close,
            )
        }
        CommentQuestion.BLOCK -> ConfirmCommentAction(
            Icons.Rounded.Block, str("comment_block_title", comment.user?.username ?: str("comment_anonymous")), str("comment_block_msg"),
            str("comment_block_user"), onConfirm = { vm.setCommentAuthorBlocked(comment, true) }, onClose = close,
        )
        null -> Unit
    }
}

/** One line of the menu; the ones that belong together share a rounded group. */
internal class CommentAction(val text: String, val icon: ImageVector, val danger: Boolean = false, val onClick: () -> Unit)

@Composable
internal fun CommentActionGroups(groups: List<List<CommentAction>>, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    groups.forEachIndexed { index, actions ->
        if (index > 0) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(index, groups.size), containerColor = colors.surfaceContainerHigh) {
            actions.forEachIndexed { row, action ->
                DropdownMenuItem(
                    onClick = { onClose(); action.onClick() },
                    text = { Text(action.text, style = MaterialTheme.typography.labelLarge) },
                    shape = MenuDefaults.itemShape(row, actions.size).shape,
                    leadingIcon = { Icon(action.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    colors = MenuDefaults.itemColors(
                        textColor = if (action.danger) colors.error else colors.onSurface,
                        leadingIconColor = if (action.danger) colors.error else colors.primary,
                    ),
                )
            }
        }
    }
}

/** Asks before something that others will notice or that cannot be undone. */
@Composable
internal fun ConfirmCommentAction(icon: ImageVector, title: String, text: String, action: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    EscapableAlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.widthIn(max = 380.dp),
        icon = {
            Box(Modifier.size(72.dp).background(colors.errorContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = colors.onErrorContainer, modifier = Modifier.size(32.dp))
            }
        },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) },
        text = {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = {
            // One above the other: "Report and delete" is long in most languages.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onClose(); onConfirm() },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(action, style = MaterialTheme.typography.titleMedium) }
                FilledTonalButton(
                    onClick = onClose,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(str("btn_cancel"), style = MaterialTheme.typography.titleMedium) }
            }
        },
        shape = RoundedCornerShape(32.dp),
        containerColor = colors.surfaceContainerHigh,
    )
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Tip(label) {
        Box(Modifier.clip(CircleShape).clickable(onClick = onClick).padding(5.dp)) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        }
    }
}

/** Why a comment is folded away, or null when it is shown. */
@Composable
internal fun foldedComment(comment: Comment, vm: PlayerViewModel): String? = when {
    comment.isDeleted -> str("comment_deleted")
    comment.id.toString() in vm.reportedComments -> str("comment_reported")
    comment.user?.id in vm.blockedUsers -> str("comment_user_blocked")
    else -> null
}

@Composable
internal fun FoldedComment(reason: String, comment: Comment, vm: PlayerViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            reason,
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (!comment.isDeleted && comment.user?.id in vm.blockedUsers) {
            TextLink(str("comment_unblock_user")) { vm.setCommentAuthorBlocked(comment, false) }
        }
    }
}

/** The rest of a thread, a page at a time. */
@Composable
internal fun MoreReplies(comment: Comment, vm: PlayerViewModel) {
    if (comment.repliesCursor == null) return
    if (comment.id in vm.loadingReplies) {
        CircularWavyProgressIndicator(Modifier.size(20.dp))
    } else {
        TextLink(str("comment_more_replies", comment.repliesLeft.coerceAtLeast(1))) { vm.loadMoreReplies(comment) }
    }
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** The artist's picture with a heart, on a comment they liked. */
@Composable
internal fun CreatorLikedBadge(comment: Comment) {
    val name = comment.creatorUsername?.ifBlank { null } ?: str("comment_artist_fallback")
    Tip(str("comment_creator_liked_this", name)) {
        Box(Modifier.size(22.dp)) {
            UserAvatar(url = comment.creatorArtworkUrl, modifier = Modifier.size(18.dp).clip(CircleShape))
            Icon(
                Icons.Rounded.Favorite,
                contentDescription = str("comment_creator_liked_this", name),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(1.dp),
            )
        }
    }
}

/** The four emoji SoundCloud offers for a moment of the track, with how many people left each, and who. */
@Composable
internal fun TrackReactionsRow(vm: PlayerViewModel, modifier: Modifier = Modifier) {
    val reactions = vm.reactions
    var showPeople by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TrackReactions.EMOJIS.forEach { emoji ->
            TrackReactionButton(emoji, reactions.counts[emoji] ?: 0) { vm.reactToTrack(emoji) }
        }
        if (reactions.counts.isNotEmpty()) {
            Tip(str("comment_reactions_who")) {
                FilledTonalIconButton(onClick = { showPeople = true }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Groups, contentDescription = str("comment_reactions_who"), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    if (showPeople) {
        var emoji by remember { mutableStateOf(TrackReactions.EMOJIS.maxBy { reactions.counts[it] ?: 0 }) }
        LaunchedEffect(emoji, reactions.trackId) { reactions.loadPeople(emoji) }
        ReactionPeople(
            emoji = emoji,
            onEmoji = { emoji = it },
            counts = reactions.counts,
            people = reactions.people[emoji],
            myId = vm.currentUserId,
            onPlay = { vm.playFromComment(it) },
            onRemove = { vm.removeTrackReaction(emoji, it) },
            onClose = { showPeople = false },
        )
    }
}

/**
 * The emoji flies off at every click that [onReact] takes, sent or not: a click made too soon after the last one
 * changes nothing else, and the button would look broken.
 */
@Composable
internal fun TrackReactionButton(emoji: String, count: Int, onReact: () -> Boolean) {
    val flying = remember { mutableStateListOf<Int>() }
    var clicks by remember { mutableIntStateOf(0) }
    Box(contentAlignment = Alignment.Center) {
        Tip(str("comment_react_with", emoji)) {
            FilledTonalButton(
                onClick = { if (onReact() && flying.size < MAX_FLYING_EMOJI) flying += clicks++ },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(36.dp),
            ) {
                EmojiImage(emoji, Modifier.size(20.dp))
                if (count > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text(count.toString(), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        flying.forEach { id -> key(id) { FlyingEmoji(emoji, id) { flying -= id } } }
    }
}

private const val MAX_FLYING_EMOJI = 8
private const val FLIGHT_MS = 900

@Composable
private fun FlyingEmoji(emoji: String, id: Int, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(FLIGHT_MS, easing = LinearOutSlowInEasing))
        onDone()
    }
    // Fast clicks spread out instead of stacking up.
    val sideways = listOf(0f, -12f, 12f, -6f, 6f)[id % 5]
    EmojiImage(
        emoji,
        Modifier.size(26.dp).clearAndSetSemantics {}.graphicsLayer {
            val done = progress.value
            translationX = sideways.dp.toPx() * done
            translationY = -52.dp.toPx() * done
            scaleX = 0.7f + 0.5f * (done * 3f).coerceAtMost(1f)
            scaleY = scaleX
            rotationZ = sideways * done
            alpha = ((1f - done) * 2.5f).coerceAtMost(1f)
        },
        contentDescription = null,
    )
}

@Composable
internal fun ReactionPeople(
    emoji: String,
    onEmoji: (String) -> Unit,
    counts: Map<String, Int>,
    people: List<TrackReaction>?,
    myId: Long,
    onPlay: (Long) -> Unit,
    onRemove: (TrackReaction) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.width(440.dp).height(540.dp),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        str("player_reactions_title"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalIconButton(shapes = IconButtonDefaults.shapes(), onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }
                ExpressiveConnectedButtonGroup(
                    options = TrackReactions.EMOJIS,
                    selectedOption = emoji,
                    onOptionSelected = onEmoji,
                    fillMaxWidth = true,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    uncheckedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    iconSpacing = 0.dp,
                    iconProvider = { option -> EmojiImage(option, Modifier.size(20.dp)) },
                    labelProvider = { option -> counts[option]?.let { Text(it.toString(), maxLines = 1, modifier = Modifier.padding(start = 6.dp)) } },
                )
                when {
                    people == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                    people.isEmpty() -> Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        Box(
                            Modifier.size(96.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                            contentAlignment = Alignment.Center,
                        ) { EmojiImage(emoji, Modifier.size(48.dp)) }
                        EmojiText(
                            str("player_no_reactions_for_emoji", emoji),
                            emoji,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    else -> LazyColumn(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(people) { index, person ->
                            val top = if (index == 0) 20.dp else 4.dp
                            val bottom = if (index == people.lastIndex) 20.dp else 4.dp
                            ReactionPerson(person, isMine = person.userId != 0L && person.userId == myId, RoundedCornerShape(top, top, bottom, bottom), onPlay, onRemove)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactionPerson(person: TrackReaction, isMine: Boolean, shape: Shape, onPlay: (Long) -> Unit, onRemove: (TrackReaction) -> Unit) {
    val at = person.second * 1000L
    Surface(onClick = { onPlay(at) }, shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UserAvatar(url = person.avatarUrl, modifier = Modifier.size(40.dp).clip(CircleShape))
            Text(
                person.username,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isMine) {
                SmallAction(Icons.Rounded.DeleteOutline, str("player_delete_my_reaction"), MaterialTheme.colorScheme.error) { onRemove(person) }
            }
            Text(
                makeTimeString(at),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}
