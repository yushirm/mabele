package com.danilkinkin.buckwheat.editor

import com.danilkinkin.buckwheat.editor.workOut.readRate
import com.danilkinkin.buckwheat.editor.workOut.workOut
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class WorkOutTest {
    private val hundred = BigDecimal(100)

    @Test
    fun splits() {
        assertEquals(BigDecimal("33.33"), workOut(hundred, people = 3))
        assertEquals(BigDecimal("100.00"), workOut(hundred))
    }

    @Test
    fun addsATip() = assertEquals(BigDecimal("28.75"), workOut(hundred, tipPercent = 15, people = 4))

    @Test
    fun changesCurrency() {
        // 12.50 dollars at 18.4567
        assertEquals(BigDecimal("230.71"), workOut(BigDecimal("12.50"), rate = BigDecimal("18.4567")))
    }

    @Test
    fun roundsOnce() {
        // 10 * 0.333 = 3.33, and 10% on top is 3.663, for two 1.8315
        assertEquals(BigDecimal("1.83"), workOut(BigDecimal.TEN, BigDecimal("0.333"), tipPercent = 10, people = 2))
    }

    @Test
    fun readsARate() {
        assertEquals(BigDecimal("18.5"), readRate("18,5"))
        listOf("", "0", ".").forEach { assertEquals(it, null, readRate(it)) }
    }
}
