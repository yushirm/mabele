package com.danilkinkin.buckwheat.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.data.ExtendCurrency
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class NumberFormatTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun format(value: String, trim: Boolean = false, currency: String? = null) = numberFormat(
        context,
        value.toBigDecimal(),
        ExtendCurrency.getInstance(currency),
        trimDecimalPlaces = trim,
    ).trim()

    @Test
    fun centsHaveTwoDigits() {
        assertEquals("15.50", format("15.5"))
        assertEquals("15.05", format("15.05"))
        assertEquals("15.50", format("15.5", trim = true))
        assertEquals("15.50 points", format("15.5", currency = "points"))
    }

    @Test
    fun wholeAmountsHaveNone() {
        assertEquals("15", format("15"))
        assertEquals("15", format("15.00"))
        // Rounded, there are no cents left
        assertEquals("15", format("15.001"))
        assertEquals("1,000", format("1000.00"))
    }

    @Test
    fun shortenedAmountsStayShort() = assertEquals("150.5K", format("150500", trim = true).replace(" ", ""))

    @Test
    fun withoutCentsIfAskedFor() = assertEquals(
        "16",
        numberFormat(context, "15.6".toBigDecimal(), ExtendCurrency.none(), maximumFractionDigits = 0).trim(),
    )
}
