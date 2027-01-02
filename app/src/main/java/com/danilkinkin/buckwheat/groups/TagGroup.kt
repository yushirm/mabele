package com.danilkinkin.buckwheat.groups

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.writeList
import org.json.JSONArray
import java.math.BigDecimal

/** A name for several tags, like Food for lunch and groceries. The tags stay as they are. */
data class TagGroup(val name: String, val tags: List<String>) {
    operator fun contains(tag: String) = tags.any { it.isSame(tag) }
}

private fun String.isSame(tag: String) = trim().equals(tag.trim(), ignoreCase = true)

/** When two tags become one, the one that stays keeps its own group, or takes over the other's. */
fun List<TagGroup>.renamed(from: String, to: String): List<TagGroup> {
    val isInOne = !from.isSame(to) && any { to in it }

    return map { group ->
        group.copy(tags = group.tags.mapNotNull { tag ->
            if (!tag.isSame(from)) tag else to.trim().takeIf { !isInOne }
        })
    }.filter { it.tags.isNotEmpty() }
}

/** What a group cost. Without a [name] it's everything that isn't in one. */
data class GroupTotal(val name: String?, val spent: BigDecimal)

/** From much to little, with the rest at the end. Empty without groups, or when nothing went to them. */
fun totalsOf(groups: List<TagGroup>, spends: List<Transaction>): List<GroupTotal> {
    fun List<Transaction>.total() = fold(BigDecimal.ZERO) { sum, it -> sum + it.value }

    val inGroups = groups
        .map { group -> GroupTotal(group.name, spends.filter { it.comment in group }.total()) }
        .filter { it.spent.signum() > 0 }
        .sortedByDescending { it.spent }
        .ifEmpty { return emptyList() }
    val rest = spends.filter { spend -> groups.none { spend.comment in it } }.total()

    return inGroups + listOfNotNull(GroupTotal(null, rest).takeIf { rest.signum() > 0 })
}

/** Puts [group] in the place of [old]. A tag is in one group only, or it would count twice. */
fun List<TagGroup>.with(group: TagGroup, old: TagGroup? = null): List<TagGroup> {
    val others = filter { it != old && it != group }
        .map { it.copy(tags = it.tags.filter { tag -> tag !in group }) }
        .filter { it.tags.isNotEmpty() }

    return others + group
}

fun writeGroups(groups: List<TagGroup>): String? =
    writeList(groups) { put("name", it.name).put("tags", JSONArray(it.tags)) }

fun readGroups(text: String?): List<TagGroup> = readList(text) {
    val tags = getJSONArray("tags")

    TagGroup(getString("name"), (0 until tags.length()).map { tags.getString(it) }.also { require(it.isNotEmpty()) })
}
