package com.danilkinkin.buckwheat.data

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.history.readLimit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.util.Date

@RunWith(RobolectricTestRunner::class)
class TagLimitsTest {
    private fun money(value: String) = value.toBigDecimal().setScale(2)

    private val limits = TagLimits().with("Lunch", money("500")).with("Fuel", money("800.50"))

    @Test
    fun survivesBeingSaved() {
        val again = TagLimits.read(limits.write())

        assertEquals(limits, again)
        assertEquals(money("500"), again["lunch "])
        assertEquals(null, again["Tea"])
        assertEquals(null, TagLimits().write())
        assertEquals(TagLimits(), TagLimits.read(null))
    }

    @Test
    fun takingALimitOff() {
        assertEquals(TagLimits().with("Fuel", money("800.50")), limits.with("LUNCH", null))
    }

    @Test
    fun theLimitFollowsItsTag() {
        assertEquals(money("500"), limits.renamed("Lunch", "Food")["Food"])
        assertEquals(null, limits.renamed("Lunch", "Food")["Lunch"])
        // Joined: Fuel stays, with its own limit
        assertEquals(money("800.50"), limits.renamed("Lunch", "Fuel")["Fuel"])
        // Only the spelling changed
        assertEquals(money("500"), limits.renamed("Lunch", "LUNCH")["Lunch"])
        assertEquals(TagLimits(), TagLimits().renamed("Lunch", "Food"))
    }

    @Test
    fun aBrokenBackupIsNoticed() {
        assertThrows(Exception::class.java) { TagLimits.read("nonsense") }
        assertThrows(Exception::class.java) { TagLimits.read("""{"lunch":"-5"}""") }
    }

    @Test
    fun addsUpOneTag() {
        fun spend(value: String, tag: String, type: TransactionType = TransactionType.SPENT) =
            Transaction(type, money(value), Date(), tag)

        val spends = listOf(
            spend("20", "Lunch"),
            spend("25.50", "lunch "),
            spend("99", "Lunch bar"),
            spend("500", "Lunch", TransactionType.MONEY_IN),
        )

        assertEquals(money("45.50"), spends.spentOn("Lunch"))
        assertEquals(BigDecimal.ZERO, spends.spentOn("Tea"))
    }

    @Test
    fun readsWhatIsTyped() {
        assertEquals(money("500"), readLimit("500"))
        assertEquals(money("49.50"), readLimit("49,5"))
        assertEquals(null, readLimit(""))
        assertEquals(null, readLimit("0"))
        assertEquals(null, readLimit("."))
    }

    @Test
    fun saysItOnceWhenItsNearlyThere() {
        fun isSaid(before: String, amount: String) =
            NearLimit(money(before) + money(amount), money("500")).isPassedBy(money(amount))

        // 80% of 500 is 400
        assertEquals(false, isSaid("300", "99"))
        assertEquals(true, isSaid("300", "100"))
        assertEquals(false, isSaid("400", "100"))
        assertEquals(true, isSaid("500", "0.01"))
        assertEquals(false, isSaid("501", "20"))
        // All at once
        assertEquals(true, isSaid("0", "600"))
        assertEquals(money("-100"), NearLimit(money("600"), money("500")).left)
    }
}
