package com.danilkinkin.buckwheat.bills

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toLocalDate
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Two can be chance. */
private const val ENOUGH_MONTHS = 3

/** A debit order moves over a weekend, and February is short. */
private const val MOST_DAYS_APART = 4

/** A whole month, and some days late. */
private const val LONGEST_AGO = 38L

/**
 * What looks like a subscription: the same amount with the same tag, once a month, about the same day, for
 * the last three months. Leaves out what's a bill already. What comes back is ready to become one.
 */
fun findSubscriptions(spends: List<Transaction>, bills: List<Bill>, today: LocalDate): List<Bill> = spends
    .filter { it.type == TransactionType.SPENT && it.comment.isNotBlank() && it.value.signum() > 0 }
    .groupBy { it.comment.trim().lowercase() to it.value.stripTrailingZeros() }
    .values
    .mapNotNull { same ->
        val days = same.map { it.date.toLocalDate() }.sorted()
        val last = days.last()
        // Going back from the last one, for as long as there's exactly one a month
        val byMonth = days.groupBy { YearMonth.from(it) }
        val months = generateSequence(YearMonth.from(last)) { it.minusMonths(1) }
            .takeWhile { byMonth[it]?.size == 1 }
            .toList()
        val isRegular = months.size >= ENOUGH_MONTHS &&
                months.all { month ->
                    val expected = last.minusMonths(ChronoUnit.MONTHS.between(month, YearMonth.from(last)))
                    ChronoUnit.DAYS.between(expected, byMonth.getValue(month).single()) in -MOST_DAYS_APART..MOST_DAYS_APART
                }
        val name = same.last().comment.trim()

        if (!isRegular || last < today.minusDays(LONGEST_AGO) || bills.any { it.name.equals(name, ignoreCase = true) }) null
        else Bill(name, same.last().value, last.plusMonths(1), HowOften.MONTH)
    }
    .sortedByDescending { it.amount }
