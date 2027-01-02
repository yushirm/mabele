package com.danilkinkin.buckwheat.taglook

import android.icu.text.BreakIterator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.writeList

/** An emoji in front of a tag, and its own colour in the chart. The name stays as it is, so nothing else changes. */
data class TagLook(
    val tag: String,
    /** Empty without one. */
    val emoji: String = "",
    /** Which of the chart's colours. Null when it takes the next free one. */
    val color: Int? = null,
) {
    val isPlain get() = emoji.isEmpty() && color == null
}

/** Lunch and lunch are the same tag. */
fun List<TagLook>.of(tag: String): TagLook? = find { it.tag.trim().equals(tag.trim(), ignoreCase = true) }

fun List<TagLook>.with(look: TagLook): List<TagLook> =
    filter { of(look.tag) != it } + listOfNotNull(look.takeIf { !it.isPlain })

/** When two tags become one, the one that stays keeps its own look. */
fun List<TagLook>.renamed(from: String, to: String): List<TagLook> {
    val look = of(from) ?: return this
    val others = this - look

    return if (others.of(to) != null) others else others + look.copy(tag = to.trim())
}

/** The last one that was typed. An emoji can be several characters, like a family or a flag. */
fun lastEmoji(text: String): String {
    val characters = BreakIterator.getCharacterInstance().apply { setText(text.trim()) }
    val end = characters.last()
    val start = characters.previous()

    return if (start == BreakIterator.DONE) "" else text.trim().substring(start, end)
}

fun writeTagLooks(looks: List<TagLook>): String? = writeList(looks) {
    put("tag", it.tag).put("emoji", it.emoji).putOpt("color", it.color)
}

fun readTagLooks(text: String?): List<TagLook> = readList(text) {
    TagLook(getString("tag"), getString("emoji"), if (has("color")) getInt("color").also { require(it >= 0) } else null)
}

/** Tags are shown everywhere, so this saves handing them to every list. */
val LocalTagLooks = compositionLocalOf<List<TagLook>> { emptyList() }

/** This tag with its emoji. */
@Composable
fun withEmoji(tag: String): String =
    LocalTagLooks.current.of(tag)?.emoji?.takeIf { it.isNotEmpty() }?.let { "$it $tag" } ?: tag
