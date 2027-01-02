package com.danilkinkin.buckwheat.buy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate
import com.danilkinkin.buckwheat.data.DayShares

// Robolectric, because Android's JSON is only a stub without it
@RunWith(RobolectricTestRunner::class)
class CanIBuyTest {
    private val today = LocalDate.of(2027, 1, 5)

    private fun money(amount: String) = amount.toBigDecimal().setScale(2)

    /** 700 left. 100 of it for today, and the other 600 for the 6 days after. */
    private val now = MoneyNow(money("700"), money("100"), today, today.plusDays(6))

    private fun ask(price: String, now: MoneyNow = this.now) = now.canIBuy(money(price))

    @Test
    fun fitsToday() {
        assertEquals(CanIBuy.Today(money("40")), ask("60"))
        assertEquals(CanIBuy.Today(money("0")), ask("100"))
    }

    @Test
    fun comesOffTheDaysAfter() {
        // 700 - 250 = 450 over 6 days. Waiting one day gives 200, and two give 300.
        assertEquals(CanIBuy.Later(money("100"), money("75"), today.plusDays(2)), ask("250"))
        // 100 today and 100 tomorrow is exactly enough
        assertEquals(today.plusDays(1), (ask("200") as CanIBuy.Later).fitsFrom)
        // Everything there is, on the last day
        assertEquals(CanIBuy.Later(money("100"), money("0"), today.plusDays(6)), ask("700"))
    }

    @Test
    fun moreThanThereIs() = assertEquals(CanIBuy.No(money("0.01")), ask("700.01"))

    @Test
    fun afterOverspending() {
        // 20 over today, so the 600 left is all for the 6 days after
        val over = MoneyNow(money("600"), money("-20"), today, today.plusDays(6))

        // 600 - 30 = 570 over 6 days
        assertEquals(CanIBuy.Later(money("100"), money("95"), today.plusDays(1)), ask("30", over))
    }

    @Test
    fun onTheLastDay() {
        // What today didn't get is still there
        val last = MoneyNow(money("150"), money("100"), today, today)

        assertEquals(CanIBuy.Today(money("20")), ask("130", last))
        assertEquals(CanIBuy.No(money("10")), ask("160", last))
    }

    @Test
    fun nothingForTheDaysAfter() {
        // Kept everything for today
        val all = MoneyNow(money("100"), money("100"), today, today.plusDays(3))

        assertEquals(CanIBuy.Today(money("10")), ask("90", all))
        assertTrue(ask("101", all) is CanIBuy.No)
    }

    @Test
    fun wishesAreKept() {
        val wishes = listOf(Wish("Shoes, \"red\" 👟", money("899.50")), Wish("Book", money("120")))

        assertEquals(wishes, readWishes(writeWishes(wishes)))
        assertEquals(null, writeWishes(emptyList()))
        assertEquals(emptyList<Wish>(), readWishes(null))
        assertTrue(runCatching { readWishes("""[{"name":"Free","price":"0"}]""") }.isFailure)
    }

    @Test
    fun weekendsThatGetMore() {
        // Friday 8 January, with a double Saturday and Sunday after it
        val friday = LocalDate.of(2027, 1, 8)
        val now = MoneyNow(money("500"), money("100"), friday, friday.plusDays(2), DayShares(BigDecimal(2)))

        // 400 / 4 shares
        assertEquals(money("100.00"), now.perDay)
        // Today's 100 and Saturday's 200
        val answer = now.canIBuy(money("300")) as CanIBuy.Later
        assertEquals(friday.plusDays(1), answer.fitsFrom)
        // 200 / 4
        assertEquals(money("50.00"), answer.perDayAfter)
        assertEquals(friday.plusDays(2), (now.canIBuy(money("301")) as CanIBuy.Later).fitsFrom)
    }

    @Test
    fun asksAgainAfterAMonth() {
        val wish = Wish("Headphones", money("900"), since = LocalDate.of(2027, 1, 1))

        assertEquals(listOf(wish), readWishes(writeWishes(listOf(wish))))
        assertEquals(null, wish.daysWaiting(LocalDate.of(2027, 1, 30)))
        assertEquals(30, wish.daysWaiting(LocalDate.of(2027, 1, 31)))
        // Nobody knows for the ones from before
        assertEquals(null, wish.copy(since = null).daysWaiting(LocalDate.of(2030, 1, 1)))
    }
}
