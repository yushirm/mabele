package com.danilkinkin.buckwheat.goals

import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.util.writeList
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Something to save for. What's saved isn't kept here: it's the money that was set aside under this
 * name, in every budget, on top of [already]. So a bill with the same name fills it up by itself.
 */
data class Goal(
    val name: String,
    val target: BigDecimal,
    /** What was saved before the goal was made. */
    val already: BigDecimal = BigDecimal.ZERO,
    val by: LocalDate? = null,
)

data class GoalProgress(val goal: Goal, val saved: BigDecimal, val perMonth: BigDecimal?) {
    val left get() = (goal.target - saved).max(BigDecimal.ZERO)
    val isReached get() = left.signum() == 0
    val share get() = saved.divide(goal.target, 4, RoundingMode.DOWN).toFloat().coerceIn(0f, 1f)
}

/** Money for a bill that still has to go off this budget isn't saved yet. */
fun progressOf(
    goal: Goal,
    setAside: List<Transaction>,
    currency: ExtendCurrency,
    pastBudgets: List<PastBudget>,
    today: LocalDate,
): GoalProgress {
    val rows = setAside + pastBudgets.filter { it.currency == currency }.flatMap { it.bills }
    val saved = goal.already + rows
        .filter { it.type == TransactionType.BILL && it.comment.equals(goal.name, ignoreCase = true) }
        .filter { it.date.toLocalDate() <= today }
        .total()

    return GoalProgress(goal, saved, perMonth(goal.target - saved, goal.by, today))
}

/** Null without a day, when that day is over, and when there's nothing left to save. Rounded up, or it would fall short. */
private fun perMonth(left: BigDecimal, by: LocalDate?, today: LocalDate): BigDecimal? {
    if (by == null || by <= today || left.signum() <= 0) return null

    val whole = ChronoUnit.MONTHS.between(today, by)
    // Half a month is one more time to put something in
    val times = if (today.plusMonths(whole) < by) whole + 1 else whole

    return left.divide(times.toBigDecimal(), 0, RoundingMode.CEILING)
}

fun writeGoals(goals: List<Goal>): String? = writeList(goals) {
    put("name", it.name).put("target", it.target.toPlainString()).put("already", it.already.toPlainString())
    putOpt("by", it.by?.toString())
}

fun readGoals(text: String?): List<Goal> = readList(text) {
    Goal(
        name = getString("name"),
        target = getString("target").toBigDecimal().also { require(it.signum() > 0) },
        already = getString("already").toBigDecimal().also { require(it.signum() >= 0) },
        by = if (has("by")) LocalDate.parse(getString("by")) else null,
    )
}
