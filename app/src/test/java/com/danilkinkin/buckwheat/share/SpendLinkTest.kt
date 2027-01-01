package com.danilkinkin.buckwheat.share

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpendLinkTest {
    private fun read(link: String) = readSpendLink(Uri.parse(link))

    @Test
    fun fillsInASpend() {
        assertEquals(
            SpendLink("45.50".toBigDecimal(), "Bread & milk", false),
            read("mabele://spend?amount=45.5&tag=Bread%20%26%20milk"),
        )
        assertEquals(SpendLink("500.00".toBigDecimal(), "", true), read("mabele://moneyin?amount=500"))
    }

    @Test
    fun nothingElse() = listOf(
        "mabele://spend",
        "mabele://spend?amount=0",
        "mabele://spend?amount=-5",
        "mabele://spend?amount=lots",
        "mabele://delete?amount=5",
        "mabele:spend?amount=5",
        "https://spend?amount=5",
    ).forEach { assertEquals(it, null, read(it)) }

    @Test
    fun onlyWhenOpened() {
        val link = Uri.parse("mabele://spend?amount=5")

        assertEquals("5.00".toBigDecimal(), Intent(Intent.ACTION_VIEW, link).spendLink()?.amount)
        assertEquals(null, Intent(Intent.ACTION_MAIN, link).spendLink())
    }
}
