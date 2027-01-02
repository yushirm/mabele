package com.danilkinkin.buckwheat.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.widget.WidgetReceiver.StateBudget
import com.danilkinkin.buckwheat.widget.square.squareFont
import com.danilkinkin.buckwheat.widget.square.squareLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA")
class SquareWidgetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun lines(state: StateBudget, isHidden: Boolean = false) =
        squareLines(context, state, BigDecimal(185), "ZAR", isHidden)

    @Test
    fun saysWhatIsLeft() {
        assertEquals("For today" to "R185", lines(StateBudget.NORMAL))
        assertEquals("Spent today" to "R185", lines(StateBudget.TRACKING))
        assertTrue(lines(StateBudget.NORMAL, isHidden = true).second!!.none { it.isDigit() })
    }

    @Test
    fun withoutAnAmountThereIsOnlyALine() {
        for (state in listOf(StateBudget.NOT_SET, StateBudget.NEW_DAY, StateBudget.END_PERIOD, StateBudget.IS_OVER)) {
            assertNull(lines(state).second)
            assertTrue(lines(state).first.isNotEmpty())
        }
    }

    @Test
    fun longAmountsAreSmaller() {
        val sizes = listOf("R185", "R1,850", "R18,500", "R1,850,000").map { squareFont(it, isWide = false).value }

        assertEquals(sizes.sortedDescending(), sizes)
        assertEquals(4, sizes.toSet().size)
        assertTrue(squareFont("R185", isWide = true).value > sizes.first())
    }
}
