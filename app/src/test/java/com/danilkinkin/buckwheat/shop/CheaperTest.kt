package com.danilkinkin.buckwheat.shop

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class CheaperTest {
    private fun pack(price: String, size: String) = Pack(BigDecimal(price), BigDecimal(size))

    @Test
    fun comparesGrams() {
        // 45 / 500 g is 9 per 100, and 60 / 750 g is 8
        val result = compare(pack("45", "500"), pack("60", "750"))

        assertEquals(1, result.cheapest)
        assertEquals(listOf(BigDecimal("9.00"), BigDecimal("8.00")), result.prices)
        assertEquals(100, result.per)
        // 1 - 8 / 9 is 11.1 %
        assertEquals(11, result.percentLess)
    }

    @Test
    fun comparesPieces() {
        // 30 for 6 is 5 each, and 48 for 12 is 4
        val result = compare(pack("48", "12"), pack("30", "6"))

        assertEquals(0, result.cheapest)
        assertEquals(listOf(BigDecimal("4.00"), BigDecimal("5.00")), result.prices)
        assertEquals(1, result.per)
        assertEquals(20, result.percentLess)
    }

    @Test
    fun sayWhenItIsTheSame() {
        // A third doesn't come out evenly, so dividing could say one is cheaper
        val result = compare(pack("10", "300"), pack("20", "600"))

        assertEquals(null, result.cheapest)
        assertEquals(0, result.percentLess)
        assertEquals(result.prices[0], result.prices[1])
    }

    @Test
    fun aTinyDifferenceStillCounts() = assertEquals(0, compare(pack("99.99", "1000"), pack("100", "1000")).cheapest)
}
