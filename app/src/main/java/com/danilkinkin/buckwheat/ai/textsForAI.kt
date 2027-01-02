package com.danilkinkin.buckwheat.ai

import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.quick.ShopTag
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.wallet.nameInCSV
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVPrinter
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// These are for the AI to read, not for the screen, so they're always in English

data class BudgetForAI(
    val start: LocalDate,
    val finish: LocalDate,
    val currency: String?,
    /** Money in and top-ups included. */
    val total: BigDecimal,
    val left: BigDecimal,
    /** Null when today isn't worked out yet, or the budget is over. */
    val leftToday: BigDecimal?,
    val history: List<Transaction>,
    val limits: TagLimits = TagLimits(),
    /** One for every time a bill goes off in this budget, also later on. */
    val bills: List<Transaction> = emptyList(),
    val keptBack: BigDecimal = BigDecimal.ZERO,
    /** There's no budget, only what was spent. */
    val isJustTracking: Boolean = false,
)

private fun BigDecimal.plain() = setScale(2, RoundingMode.HALF_EVEN).toPlainString()

private fun List<BigDecimal>.total() = fold(BigDecimal.ZERO) { sum, it -> sum + it }

private fun csv(header: List<String>, rows: List<List<Any>>) = buildString {
    CSVPrinter(
        this,
        CSVFormat.Builder.create().setHeader(*header.toTypedArray()).setRecordSeparator("\n").build(),
    ).use { printer -> rows.forEach { printer.printRecord(it) } }
}.trim()

private fun spendsAsCSV(history: List<Transaction>) = csv(
    listOf("date", "amount", "tag", "type"),
    history.sortedBy { it.date }.map {
        listOf(
            it.date.toLocalDate(),
            it.value.plain(),
            it.comment,
            nameInCSV(it.type),
        )
    },
)

private fun tagsAsCSV(history: List<Transaction>, limits: TagLimits) = csv(
    listOf("tag", "spends", "total", "limit"),
    history.filter { it.type == TransactionType.SPENT }
        .groupBy { it.comment.trim().lowercase() }
        .values
        .sortedByDescending { spends -> spends.map { it.value }.total() }
        .map { spends ->
            val tag = spends.last().comment.trim()

            listOf(tag, spends.size, spends.map { it.value }.total().plain(), limits[tag]?.plain() ?: "")
        },
)

private fun billsAsCSV(bills: List<Transaction>, today: LocalDate) = csv(
    listOf("date", "amount", "bill", "went off"),
    bills.map { listOf(it.date.toLocalDate(), it.value.plain(), it.comment, if (it.date.toLocalDate() < today) "yes" else "not yet") },
)

private fun block(text: String) = "```csv\n$text\n```"

/** The budget with everything in it, for asking an AI about it. */
fun describeBudget(budget: BudgetForAI, earlier: List<PastBudget>, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(budget.start, budget.finish) + 1
    val daysLeft = (ChronoUnit.DAYS.between(today, budget.finish) + 1).coerceIn(0, days)
    val spent = budget.history.filter { it.type == TransactionType.SPENT }.map { it.value }.total()
    val currency = budget.currency ?: "no currency set"

    return buildList {
        add(
            """
            # My budget

            This comes from Mabele, a budgeting app. It spreads the money I have over the days it has to last, and tells me what I can spend today. What I don't spend stays available.

            - Today is $today.
            - Amounts are in $currency, with a dot for the cents.
            - A spend that was refunded is listed for what it cost in the end.
            - An empty tag means I didn't give it one.

            ## Now

            - From ${budget.start} to ${budget.finish}: $days days, and $daysLeft left with today.
            """.trimIndent() + "\n" + (if (budget.isJustTracking) {
                "- I don't have a budget. I only keep track of what I spend.\n- Spent: ${spent.plain()}"
            } else {
                "- Budget: ${budget.total.plain()}\n- Spent: ${spent.plain()}\n- Left: ${budget.left.plain()}"
            }) + (if (budget.bills.isEmpty()) "" else
                "\n- Set aside for bills: ${budget.bills.total().plain()}. That's not in what I spent, and not in what's left.") +
                (if (budget.keptBack.signum() == 0) "" else
                    "\n- Kept back for surprises: ${budget.keptBack.plain()}. That's not in what's left either.") + (budget.leftToday?.let { "\n- Left for today: ${it.plain()}" } ?: "")
        )
        if (budget.history.any { it.type == TransactionType.SPENT }) {
            add("### Per tag\n\n" + block(tagsAsCSV(budget.history, budget.limits)))
        }
        if (budget.history.isNotEmpty()) add("### Every spend\n\n" + block(spendsAsCSV(budget.history)))
        if (budget.bills.isNotEmpty()) add("### Bills\n\n" + block(billsAsCSV(budget.bills, today)))
        if (earlier.isNotEmpty()) add("## Earlier budgets")
        earlier.forEach {
            add(
                """
                ### ${it.period.startDate.toLocalDate()} to ${it.endDate.toLocalDate()}

                - Currency: ${it.currency.value ?: "none set"}
                - Budget: ${if (it.isJustTracked) "none" else it.period.amount.plain()}
                - Spent: ${it.spent.plain()}
                """.trimIndent() + if ((it.history + it.bills).isEmpty()) "" else "\n\n" + block(spendsAsCSV(it.history + it.bills))
            )
        }
    }.joinToString("\n\n")
}

/** Tells an AI how to turn a bank statement into a list that [readSpendList] can read. */
fun statementInstructions(
    currency: String?,
    tags: List<String>,
    start: LocalDate,
    today: LocalDate,
    shops: List<ShopTag> = emptyList(),
): String {
    val myTags = tags.filter { it.isNotBlank() }.take(40)
    val tagRule = if (myTags.isEmpty()) "one or two words that say what it was for, like Groceries" else
        "use one of my tags when it fits: ${myTags.joinToString("; ")}. Otherwise one or two words of your own"
    val shopRule = if (shops.isEmpty()) "" else
        " These always have the same tag: ${shops.joinToString("; ") { "${it.text} is ${it.tag}" }}."

    return """
        Turn my bank statement into a list of spends for my budgeting app. I'll attach or paste the statement.

        Answer with one CSV code block that starts with this line:

        date,amount,tag,type

        Like this:

        $start,45.50,Lunch,spend

        - date: year-month-day, the day I paid if the statement has it.
        - amount: always positive, with a dot for the cents. No currency and no thousands separator.${currency?.let { " It's in $it." } ?: ""}
        - tag: $tagRule.$shopRule Put quotes around it if it has a comma.
        - type: "spend", or "money in" for money I got, refunds included.
        - Only from $start up to and including $today.
        - One line for every transaction. Don't join, round, guess or make up any.
        - Leave out transfers between my own accounts.

        If you can't read something or aren't sure, say so below the code block.
    """.trimIndent()
}
