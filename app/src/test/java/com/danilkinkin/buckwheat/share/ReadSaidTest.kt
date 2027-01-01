package com.danilkinkin.buckwheat.share

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadSaidTest {
    private fun read(text: String) = readSaid(text, listOf("Groceries", "Dog food"))
        ?.let { "${it.amount.toPlainString()} ${it.tag}".trim() }

    @Test
    fun amountAndTag() = listOf(
        "45 rand for lunch" to "45 Lunch",
        "R45.50 Coffee" to "45.50 Coffee",
        "coffee 30" to "30 Coffee",
        "I spent 20 on parking" to "20 Parking",
        "paid R1 200 for new tyres." to "1200 New tyres",
        "45" to "45",
        // The spelling that's there already
        "180 on dog food and a lead" to "180 Dog food",
        "12 groceries" to "12 Groceries",
    ).forEach { (said, expected) -> assertEquals(said, expected, read(said)) }

    @Test
    fun noAmount() = listOf("lunch", "", "12 for lunch and 30 for coffee").forEach { assertEquals(it, null, read(it)) }
}
