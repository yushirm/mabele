package com.danilkinkin.buckwheat.ai

import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import java.math.BigDecimal
import java.time.LocalDate

data class ListedSpend(
    val date: LocalDate,
    /** Always above zero. */
    val amount: BigDecimal,
    val tag: String = "",
    val isMoneyIn: Boolean = false,
)

data class SpendList(
    val spends: List<ListedSpend>,
    /** Lines in the list that couldn't be read. Shown, because a spend that goes missing is worse than a mess. */
    val notUnderstood: List<String> = emptyList(),
)

private val DATE_NAMES = listOf("date", "commit_time")
private val TAG_NAMES = listOf("tag", "comment", "category", "description", "note")
private val MONEY_IN_NAMES = setOf("money in", "money_in", "in", "income", "credit", "deposit", "refund")
private val SPEND_NAMES = setOf("spend", "spent", "expense", "debit", "money out", "out", "payment", "purchase", "bill")
private val DATE = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?!\d)""")
private val LINE_IN_A_TABLE = Regex("""[|:\-\s]+""")

private class Columns(private val separator: Char, private val names: List<String>) {
    val date = names.indexOfFirst { it in DATE_NAMES }
    val amount = names.indexOf("amount")
    val tag = TAG_NAMES.firstNotNullOfOrNull { name -> names.indexOf(name).takeIf { it >= 0 } } ?: -1
    val type = names.indexOf("type")
    val isComplete = date >= 0 && amount >= 0

    /** Empty when the line has a different number of columns. */
    fun split(line: String) = split(line, separator).takeIf { it.size == names.size } ?: emptyList()
}

private fun split(line: String, separator: Char): List<String> {
    // A table has one on both ends too
    val row = if (separator == '|') line.trim().removePrefix("|").removeSuffix("|") else line
    val format = CSVFormat.Builder.create().setDelimiter(separator).setIgnoreSurroundingSpaces(true).build()

    // Fails on quotes that don't close
    return runCatching { CSVParser.parse(row, format).use { it.records.single().toList() } }
        .getOrDefault(emptyList())
}

private fun readColumns(line: String): Columns? = listOf(',', ';', '\t', '|').firstNotNullOfOrNull { separator ->
    Columns(separator, split(line, separator).map { it.trim().trim('*').lowercase() }).takeIf { it.isComplete }
}

/** Only dates that start with the year. 05/01/2027 is a day in January or in May, depending on who wrote it. */
private fun readDate(text: String): LocalDate? = DATE.find(text.trim())?.destructured?.let { (year, month, day) ->
    runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()
}

/** Null when it could be read in two ways, like 1.234. */
internal fun readMoney(text: String): BigDecimal? {
    val isNegative = text.contains('-') || text.contains('\u2212') || text.trim().let { it.startsWith("(") && it.endsWith(")") }
    val number = text.trim()
        .trim('(', ')')
        .replace(Regex("""^[\p{L}\p{Sc}\s+\-\u2212]+|[\p{L}\p{Sc}\s]+$"""), "")
        .replace(Regex("""[\s\u00a0\u202f']"""), "")
    val plain = when {
        Regex("""\d+([.,]\d{1,2})?""").matches(number) -> number.replace(',', '.')
        Regex("""\d{1,3}(,\d{3})+(\.\d{1,2})?""").matches(number) -> number.replace(",", "")
        Regex("""\d{1,3}(\.\d{3})+,\d{1,2}""").matches(number) -> number.replace(".", "").replace(',', '.')
        else -> return null
    }

    return plain.toBigDecimal().setScale(2).let { if (isNegative) it.negate() else it }
}

/**
 * Reads a list of spends, the way an AI writes one: it can have text around it, and it can be a table.
 * Needs a first line with the names of the columns. Null when there's no such line.
 */
fun readSpendList(text: String): SpendList? {
    class Row(val date: LocalDate, val amount: BigDecimal, val tag: String, val isMoneyIn: Boolean?)

    val rows = mutableListOf<Row>()
    val notUnderstood = mutableListOf<String>()
    var columns: Columns? = null
    var isList = false

    fun readRow(cells: List<String>, names: Columns): Row? {
        val type = cells.getOrElse(names.type) { "" }.trim().lowercase()
        val isMoneyIn = when (type) {
            "" -> null
            in MONEY_IN_NAMES -> true
            in SPEND_NAMES -> false
            else -> return null
        }
        val amount = readMoney(cells.getOrElse(names.amount) { "" }) ?: return null

        // What was overspent in the budget before this one. It isn't something to log.
        if (isMoneyIn == true && amount.signum() < 0) return null

        return Row(
            date = readDate(cells.getOrElse(names.date) { "" }) ?: return null,
            amount = amount,
            tag = cells.getOrElse(names.tag) { "" }.trim().replace(Regex("""\s+"""), " "),
            isMoneyIn = isMoneyIn,
        )
    }

    for (line in text.trim('\uFEFF').lineSequence().map { it.trim(' ', '\r') }) {
        // What comes after this can still be part of the list, or it's the AI talking
        if (line.isBlank() || line.startsWith("```")) {
            isList = false
            continue
        }

        val header = readColumns(line)
        if (header != null) {
            columns = header
            isList = true
            continue
        }

        val names = columns ?: continue
        if (LINE_IN_A_TABLE.matches(line)) continue

        val cells = names.split(line)
        val row = readRow(cells, names)

        when {
            row != null -> rows += row
            // Further down it's only a spend if something in it looks like one
            isList || cells.any { readDate(it) != null || readMoney(it) != null } -> notUnderstood += line
        }
    }

    if (columns == null) return null

    // Without a type, a minus is the only way to tell them apart
    val hasMinus = rows.any { it.isMoneyIn == null && it.amount.signum() < 0 }

    return SpendList(
        spends = rows.filter { it.amount.signum() != 0 }.map {
            ListedSpend(
                date = it.date,
                amount = it.amount.abs(),
                tag = it.tag,
                isMoneyIn = it.isMoneyIn ?: (hasMinus && it.amount.signum() > 0),
            )
        },
        notUnderstood = notUnderstood,
    )
}
