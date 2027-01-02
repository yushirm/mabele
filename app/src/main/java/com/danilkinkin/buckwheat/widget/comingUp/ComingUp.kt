package com.danilkinkin.buckwheat.widget.comingUp

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.goals.GoalProgress
import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.util.writeList
import java.math.BigDecimal
import java.time.LocalDate

private const val MOST_BILLS = 4
private const val MOST_GOALS = 3

/** One line of the widget, written the way it's shown. It can't look anything up when it's drawn. */
data class ComingUpLine(val name: String, val detail: String, val amount: String)

/** The next bills, and then the goals that are closest. [day] and [money] write things the way the app does. */
fun comingUp(
    bills: List<Transaction>,
    goals: List<GoalProgress>,
    day: (LocalDate) -> String,
    money: (BigDecimal) -> String,
): List<ComingUpLine> = bills
    // What was put in a goal by hand has a time, and is over already
    .filter { it.date == it.date.toLocalDate().toDate() }
    .sortedBy { it.date }
    .take(MOST_BILLS)
    .map { ComingUpLine(it.comment, day(it.date.toLocalDate()), money(it.value)) } +
        goals
            .filter { !it.isReached }
            .sortedByDescending { it.share }
            .take(MOST_GOALS)
            .map { ComingUpLine(it.goal.name, "${(it.share * 100).toInt()}%", money(it.left)) }

fun writeLines(lines: List<ComingUpLine>): String? = writeList(lines) {
    put("name", it.name).put("detail", it.detail).put("amount", it.amount)
}

fun readLines(text: String?): List<ComingUpLine> = readList(text) {
    ComingUpLine(getString("name"), getString("detail"), getString("amount"))
}
