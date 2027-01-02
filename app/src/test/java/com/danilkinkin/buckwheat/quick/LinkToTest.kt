package com.danilkinkin.buckwheat.quick

import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.share.SpendLink
import com.danilkinkin.buckwheat.share.readSpendLink
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
class LinkToTest {
    @Test
    fun theIconFillsInItsSpend() {
        for (tag in listOf("Coffee", "Bread & milk", "", "50% off?", "caf\u00E9")) {
            val spend = UsualSpend(BigDecimal("25.50"), tag)

            assertEquals(SpendLink(BigDecimal("25.50"), tag, isMoneyIn = false), readSpendLink(linkTo(spend)))
        }
    }
}
