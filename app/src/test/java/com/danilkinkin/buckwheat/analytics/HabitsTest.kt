package com.danilkinkin.buckwheat.analytics

import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HabitsTest {
    private val rand = ExtendCurrency.getInstance("ZAR")

    // A Monday
    private val start = LocalDate.of(2026, 6, 1)

    private fun spend(amount: Int, day: LocalDate) =
        Transaction(TransactionType.SPENT, amount.toBigDecimal().setScale(2), day.toDate())

    private fun past(first: LocalDate, days: Long, vararg spends: Transaction, currency: String = "ZAR") = PastBudget(
        BudgetPeriod(1000.toBigDecimal(), currency, first.toDate(), first.plusDays(days - 1).toDate(), null),
        spends.toList(),
    )

    private fun habits(spends: List<Transaction>, days: Long, vararg past: PastBudget) =
        habitsOf(spends, rand, start, start.plusDays(days), past.toList())

    @Test
    fun comparesTheSameNumberOfDaysWithLastTime() {
        val before = start.minusDays(10)
        val last = past(before, 10, spend(100, before), spend(50, before.plusDays(2)), spend(500, before.plusDays(3)))
        // The 900 is today, which isn't over
        val now = listOf(spend(70, start), spend(900, start.plusDays(3)))

        // 70 after three days, and 100 + 50 last time
        assertEquals((-80).toBigDecimal().setScale(2), habits(now, 3, last).moreThanLastTime)
    }

    @Test
    fun nothingToCompareWith() {
        val before = start.minusDays(10)
        val now = listOf(spend(70, start))

        assertEquals(null, habits(now, 3).moreThanLastTime)
        // Too short, another currency, and nothing logged
        assertEquals(null, habits(now, 3, past(before, 2, spend(10, before))).moreThanLastTime)
        assertEquals(null, habits(now, 3, past(before, 10, spend(10, before), currency = "EUR")).moreThanLastTime)
        assertEquals(null, habits(now, 3, past(before, 10)).moreThanLastTime)
        // The first day isn't over yet
        assertEquals(true, habits(now, 0, past(before, 10, spend(10, before))).isEmpty)
    }

    @Test
    fun countsDaysWithoutSpending() {
        val spends = listOf(spend(10, start), spend(20, start), spend(30, start.plusDays(3)))

        // Three days are over: the first had two spends, the next two had none
        assertEquals(2, habits(spends, 3).daysWithoutSpending)
        assertEquals(null, habits(spends, 1).daysWithoutSpending)
        // Nothing logged at all isn't something to celebrate
        assertEquals(null, habits(emptyList(), 3).daysWithoutSpending)
    }

    @Test
    fun findsTheExpensiveDay() {
        val before = start.minusDays(14)
        // 10 a day, and 80 on both Fridays
        val last = past(before, 14, *(0L until 14).map {
            val day = before.plusDays(it)
            spend(if (day.dayOfWeek == DayOfWeek.FRIDAY) 80 else 10, day)
        }.toTypedArray())
        // And 110 this Friday
        val now = listOf(spend(110, start.plusDays(4)))

        // (80 + 80 + 110) / 3
        assertEquals(
            ExpensiveDay(DayOfWeek.FRIDAY, 90.toBigDecimal().setScale(2)),
            habits(now, 7, last).expensiveDay,
        )
        // 14 + 6 days are too few
        assertEquals(null, habits(now, 6, last).expensiveDay)
    }

    @Test
    fun noExpensiveDayWhenTheyAreAlike() {
        val spends = (0L until 21).map { spend(if (it % 7 == 0L) 11 else 10, start.plusDays(it)) }

        assertEquals(null, habits(spends, 21).expensiveDay)
    }
}
