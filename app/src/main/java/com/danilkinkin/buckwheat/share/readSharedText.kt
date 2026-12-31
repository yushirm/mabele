package com.danilkinkin.buckwheat.share

import android.content.Intent
import java.math.BigDecimal
import java.util.Currency

// Not part of a time, a date, a card number or a percentage
private val NUMBER = Regex(
    """(?<![\d.,:/*-])(?:\d{1,3}([ \u00a0\u202f.,'])\d{3}(?:\1\d{3})*|\d+)(?:[.,]\d{1,2})?(?![\d:/*%-]|[.,]\d)"""
)
private val CURRENCY_BEFORE = Regex("""(?<![\p{L}\d])(R|[A-Z]{0,3}\p{Sc}|[A-Z]{3})[ \u00a0\u202f]?-?$""")
private val CURRENCY_AFTER = Regex("""^[ \u00a0\u202f]?(\p{Sc}|[A-Z]{3}(?!\p{L}))""")
private val WHAT_IS_LEFT = Regex("""\b(avail\w*|bal|balance|limit|left|remaining)\b""", RegexOption.IGNORE_CASE)
private val CODES by lazy { Currency.getAvailableCurrencies().map { it.currencyCode }.toSet() }

private fun isCurrency(match: MatchResult?): Boolean {
    val mark = match?.groupValues?.get(1) ?: return false

    // Three capital letters can also be a shop, so only real codes count
    return mark.length != 3 || !mark.all { it.isLetter() } || mark in CODES
}

/** Only the last dot or comma can start the cents, and only when one or two digits follow it. */
private fun toAmount(number: String): BigDecimal {
    val cents = number.length - 1 - number.indexOfLast { it == '.' || it == ',' }
    val hasCents = number.any { it == '.' || it == ',' } && cents <= 2
    val digits = number.filter { it.isDigit() }

    return if (hasCents) digits.toBigDecimal().movePointLeft(cents) else digits.toBigDecimal()
}

/**
 * Finds what was paid in a message, like the one a bank sends. What's left in the account is skipped.
 * Null when it isn't clear. It only fills in the keypad, so a wrong guess is never saved by itself.
 */
fun readAmount(text: String): BigDecimal? {
    data class Found(val amount: BigDecimal, val hasCurrency: Boolean, val hasCents: Boolean, val isWhatIsLeft: Boolean)

    var end = 0
    val found = NUMBER.findAll(text.take(2000)).map {
        val between = text.substring(end, it.range.first)
        end = it.range.last + 1

        Found(
            amount = toAmount(it.value),
            hasCurrency = isCurrency(CURRENCY_BEFORE.find(between)) ||
                    isCurrency(CURRENCY_AFTER.find(text.substring(end).take(5))),
            hasCents = Regex("""[.,]\d{2}$""").containsMatchIn(it.value),
            isWhatIsLeft = WHAT_IS_LEFT.containsMatchIn(between),
        )
    }.filter { it.amount.signum() > 0 }.toList()
    val paid = found.filter { !it.isWhatIsLeft }

    return (paid.firstOrNull { it.hasCurrency }
        ?: paid.firstOrNull { it.hasCents }
        ?: found.singleOrNull()?.takeIf { !it.isWhatIsLeft })?.amount
}

/** A tag that's used already and is in the text as a whole word. The longest one, if there are more. */
fun findTag(text: String, tags: List<String>): String? = tags
    .filter { it.isNotBlank() }
    .sortedByDescending { it.length }
    .firstOrNull {
        Regex("""(?<![\p{L}\d])${Regex.escape(it.trim())}(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)
    }

/** The text someone shared with the app, or selected and sent here. */
fun Intent.sharedText(): String? = when (action) {
    Intent.ACTION_SEND -> getCharSequenceExtra(Intent.EXTRA_TEXT)
    Intent.ACTION_PROCESS_TEXT -> getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
    else -> null
}?.toString()
