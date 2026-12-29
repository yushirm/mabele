package com.danilkinkin.buckwheat.wallet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CurrenciesTest {
    private val codes = getCurrencies().map { it.currencyCode }

    @Test
    fun listsCurrenciesInUse() {
        assertTrue(codes.containsAll(listOf("ZAR", "USD", "EUR", "GBP", "NAD", "BWP")))
        assertTrue("Only ${codes.size} currencies", codes.size > 140)
    }

    @Test
    fun leavesOutOldCurrencies() {
        // Financial rand, Deutsche Mark, French franc
        assertEquals(emptyList<String>(), codes.filter { it in listOf("ZAL", "DEM", "FRF") })
        assertFalse(codes.isEmpty())
    }
}
