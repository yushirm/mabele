package com.danilkinkin.buckwheat.share

import com.danilkinkin.buckwheat.quick.ShopTag
import com.danilkinkin.buckwheat.quick.tagFor

private val AMOUNT_WITH_CURRENCY = Regex("""(?:\b(?:R|[A-Z]{3}) ?|\p{Sc} ?)?\d[\d.,]*(?:[ \u00a0\u202f]\d{3}(?!\d))*(?:[.,]\d+)?""")
private val CURRENCY_WORDS = Regex("""\b(rands?|dollars?|euros?|pounds?|bucks|cents)\b""", RegexOption.IGNORE_CASE)
private val FIRST_WORDS = Regex("""^\W*(?:i\s+)?(?:spent|paid)\b""", RegexOption.IGNORE_CASE)
private val LINKING_WORDS = Regex("""^\W*(?:for|on|at)\s+""", RegexOption.IGNORE_CASE)

/**
 * Something a person said or typed in one go, like 45 rand for lunch. What's left without the amount is
 * the tag, and one that exists already wins. Not for messages from a bank: those are full of other words.
 */
fun readSaid(text: String, tags: List<String>, shops: List<ShopTag> = emptyList()): SpendLink? {
    val amount = readAmount(text) ?: return null
    val rest = text
        .replace(AMOUNT_WITH_CURRENCY, " ")
        .replace(CURRENCY_WORDS, " ")
        .replace(FIRST_WORDS, "")
        .replace(LINKING_WORDS, "")
        .replace(Regex("""\s+"""), " ")
        .trim(' ', '.', ',', '-', '!')

    return SpendLink(
        amount = amount,
        tag = shops.tagFor(text) ?: findTag(text, tags) ?: rest.take(40).trim().replaceFirstChar { it.uppercase() },
        isMoneyIn = false,
    )
}
