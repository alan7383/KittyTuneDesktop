package com.alananasss.kittytune.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.data.together.TogetherReaction

/** Twemoji artwork by emoji: the reactions of Together, and the two more SoundCloud offers on a track. */
private val emojiBitmaps: Map<String, ImageBitmap> by lazy {
    (TogetherReaction.entries.associate { it.emoji to it.wireId } + mapOf("👏" to "clap", "🥹" to "holding_tears")).mapValues { (_, name) ->
        val path = "/together/reactions/$name.png"
        val stream = checkNotNull(TogetherReaction::class.java.getResourceAsStream(path)) { "Missing $path" }
        stream.use { checkNotNull(SkiaImages.decode(it.readBytes())) { "Bad $path" }.toComposeImageBitmap() }
    }
}

/** A reaction, drawn the same on every system instead of with the system's own emoji font. */
@Composable
internal fun EmojiImage(emoji: String, modifier: Modifier = Modifier, contentDescription: String? = emoji) {
    val bitmap = emojiBitmaps[emoji]
    if (bitmap != null) {
        Image(bitmap, contentDescription = contentDescription, modifier = modifier)
        return
    }
    // SoundCloud can pick any emoji for a track: one we have no artwork for is written instead.
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val size = with(LocalDensity.current) { (minOf(maxWidth, maxHeight) * 0.8f).toSp() }
        Text(
            emoji,
            fontSize = size,
            lineHeight = size,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics { if (contentDescription != null) this.contentDescription = contentDescription },
        )
    }
}

/** [text] with [emoji] drawn as in [EmojiImage] wherever it is written. */
@Composable
internal fun EmojiText(text: String, emoji: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    val size = style.fontSize * 1.25f
    Text(
        text = buildAnnotatedString {
            text.split(emoji).forEachIndexed { index, part ->
                if (index > 0) appendInlineContent(emoji, emoji)
                append(part)
            }
        },
        inlineContent = mapOf(
            emoji to InlineTextContent(Placeholder(size, size, PlaceholderVerticalAlign.TextCenter)) { EmojiImage(emoji, Modifier.fillMaxSize()) },
        ),
        style = style,
        color = color,
        textAlign = textAlign,
        modifier = modifier,
    )
}
