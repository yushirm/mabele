package com.danilkinkin.buckwheat.calendar

import com.danilkinkin.buckwheat.analytics.daysOfTheSameLength
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class CalendarOfTest {
    private val june = YearMonth.of(2026, 6)

    private fun row(amount: Int, day: LocalDate, type: TransactionType = TransactionType.SPENT) =
        Transaction(type, BigDecimal(amount), day.atTime(12, 0).toDate(), "Something")

    @Test
    fun everyDayOfTheMonthIsThere() {
        val lunch = row(50, june.atDay(3))
        val coffee = row(20, june.atDay(3))
        val rent = row(900, june.atDay(30), TransactionType.BILL)
        val gift = row(100, june.atDay(1), TransactionType.MONEY_IN)

        val days = calendarOf(june, listOf(lunch, coffee, row(5, june.atDay(1).minusDays(1))), listOf(rent), listOf(gift))

        assertEquals(30, days.size)
        assertEquals(CalendarDay(june.atDay(3), spends = listOf(lunch, coffee)), days[2])
        // 50 + 20
        assertEquals(BigDecimal(70), days[2].spent)
        assertEquals(CalendarDay(june.atDay(30), bills = listOf(rent)), days[29])
        // A bill isn't spent that day
        assertEquals(BigDecimal.ZERO, days[29].spent)
        assertEquals(listOf(gift), days[0].moneyIn)
        assertEquals(27, days.count { it.isEmpty })
    }

    @Test
    fun comparesAMonthThatIsOver() {
        val lastYear = june.minusYears(1)
        val spends = listOf(
            row(100, june.atDay(1)), row(200, june.atDay(30)), row(50, lastYear.atDay(1)), row(75, lastYear.atDay(30)),
            row(999, june.minusMonths(1).atDay(1)),
        )

        // 100 + 200 next to 50 + 75
        assertEquals(
            MonthNextTo(BigDecimal(300), BigDecimal(125), upTo = null),
            sameMonthLastYear(june, spends, june.plusMonths(1).atDay(4)),
        )
        assertNull(sameMonthLastYear(june.minusMonths(1), spends, june.atDay(30)))
    }

    @Test
    fun halfAMonthIsComparedWithHalfAMonth() {
        val lastYear = june.minusYears(1)
        val spends = listOf(row(100, june.atDay(1)), row(50, lastYear.atDay(10)), row(75, lastYear.atDay(11)))

        assertEquals(
            MonthNextTo(BigDecimal(100), BigDecimal(50), upTo = 10), sameMonthLastYear(june, spends, june.atDay(10)),
        )
        // The last day is the whole month
        assertEquals(
            MonthNextTo(BigDecimal(100), BigDecimal(125), upTo = null), sameMonthLastYear(june, spends, june.atDay(30)),
        )
        // Nothing yet by then, and that's worth knowing too
        assertEquals(
            MonthNextTo(BigDecimal(100), BigDecimal.ZERO, upTo = 2), sameMonthLastYear(june, spends, june.atDay(2)),
        )
    }

    @Test
    fun startingAgainTakesAsLong() {
        val today = LocalDate.of(2026, 2, 1)

        assertEquals(10, daysOfTheSameLength(today.minusDays(10), today.minusDays(1), today))
        // January had 31 days and February has 28
        assertEquals(28, daysOfTheSameLength(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), today))
        assertEquals(1, daysOfTheSameLength(today.minusDays(1), today.minusDays(1), today))
    }
}
