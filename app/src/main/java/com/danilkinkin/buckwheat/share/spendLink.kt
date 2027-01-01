package com.danilkinkin.buckwheat.share

import android.content.Intent
import android.net.Uri
import com.danilkinkin.buckwheat.ai.readMoney
import java.math.BigDecimal

const val LINK_SCHEME = "mabele"

data class SpendLink(val amount: BigDecimal, val tag: String, val isMoneyIn: Boolean)

/**
 * mabele://spend?amount=45.50&tag=Lunch, or mabele://moneyin?amount=500. For a shortcut, a sticker or another app.
 * Any web page can open one too, so it only fills in the keypad.
 */
fun readSpendLink(uri: Uri): SpendLink? {
    if (uri.scheme != LINK_SCHEME || uri.isOpaque) return null

    val isMoneyIn = when (uri.host) {
        "spend" -> false
        "moneyin" -> true
        else -> return null
    }

    return SpendLink(
        amount = uri.getQueryParameter("amount")?.let { readMoney(it) }?.takeIf { it.signum() > 0 } ?: return null,
        tag = uri.getQueryParameter("tag").orEmpty().replace(Regex("""\s+"""), " ").trim().take(60),
        isMoneyIn = isMoneyIn,
    )
}

fun Intent.spendLink(): SpendLink? = if (action == Intent.ACTION_VIEW) data?.let { readSpendLink(it) } else null
