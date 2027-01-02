package com.danilkinkin.buckwheat.quick

import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.writeList

/** When a message or a statement says [text], it was for [tag]. */
data class ShopTag(val text: String, val tag: String)

/** The longest text wins, so Woolworths Cafe isn't Groceries because Woolworths is. Null when nothing matches. */
fun List<ShopTag>.tagFor(text: String): String? = filter { text.contains(it.text, ignoreCase = true) }
    .maxByOrNull { it.text.length }
    ?.tag

/** A text has one tag, so a new one takes the place of the old one. */
fun List<ShopTag>.with(shop: ShopTag): List<ShopTag> =
    filter { !it.text.equals(shop.text, ignoreCase = true) } + shop

fun writeShopTags(shops: List<ShopTag>): String? = writeList(shops) { put("text", it.text).put("tag", it.tag) }

fun readShopTags(text: String?): List<ShopTag> = readList(text) {
    // An empty text would match everything
    ShopTag(getString("text").also { require(it.isNotBlank()) }, getString("tag"))
}

fun writeFavourites(favourites: List<UsualSpend>): String? = writeList(favourites) {
    put("value", it.value.toPlainString()).put("tag", it.comment)
}

fun readFavourites(text: String?): List<UsualSpend> = readList(text) {
    UsualSpend(getString("value").toBigDecimal().also { require(it.signum() > 0) }, getString("tag"))
}

/** 45 and 45.00 are the same amount. */
fun UsualSpend.isSameAs(other: UsualSpend) =
    value.compareTo(other.value) == 0 && comment.trim().equals(other.comment.trim(), ignoreCase = true)
