package com.danilkinkin.buckwheat.ai

import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class TextsForAITest {
    private fun day(day: Int) = LocalDate.of(2027, 1, day)

    private fun spend(day: Int, amount: Int, tag: String, type: TransactionType = TransactionType.SPENT) =
        Transaction(type, amount.toBigDecimal(), day(day).atTime(9, 0).toDate(), tag)

    private val budget = BudgetForAI(
        start = day(1),
        finish = day(10),
        currency = "ZAR",
        total = BigDecimal(1100),
        left = BigDecimal("930.00"),
        leftToday = BigDecimal("80.5"),
        history = listOf(
            spend(2, 50, "Lunch"),
            spend(1, 100, "Bread, milk"),
            spend(3, 20, "lunch"),
            spend(3, 100, "Gift", TransactionType.MONEY_IN),
        ),
        limits = TagLimits().with("Lunch", BigDecimal(200)),
    )

    @Test
    fun hasTheWholeBudget() {
        val text = describeBudget(budget, emptyList(), today = day(4))

        // 1 to 10 January is 10 days, and the 4th to the 10th is 7
        assertTrue(text, text.contains("- From 2027-01-01 to 2027-01-10: 10 days, and 7 left with today."))
        assertTrue(text, text.contains("- Amounts are in ZAR"))
        // 100 + 50 + 20
        assertTrue(text, text.contains("- Budget: 1100.00\n- Spent: 170.00\n- Left: 930.00\n- Left for today: 80.50"))
        assertTrue(
            text,
            text.contains("```csv\ntag,spends,total,limit\n\"Bread, milk\",1,100.00,\nlunch,2,70.00,200.00\n```"),
        )
        assertTrue(
            text,
            text.contains(
                """
                ```csv
                date,amount,tag,type
                2027-01-01,100.00,"Bread, milk",spend
                2027-01-02,50.00,Lunch,spend
                2027-01-03,20.00,lunch,spend
                2027-01-03,100.00,Gift,money in
                ```
                """.trimIndent()
            ),
        )
        assertFalse(text, text.contains("Earlier"))
    }

    @Test
    fun canBeReadBack() {
        val list = readSpendList(describeBudget(budget, emptyList(), today = day(4)))!!

        assertEquals(listOf("100.00", "50.00", "20.00", "100.00"), list.spends.map { it.amount.toPlainString() })
        assertEquals(listOf(false, false, false, true), list.spends.map { it.isMoneyIn })
        assertEquals(emptyList<String>(), list.notUnderstood)
    }

    @Test
    fun earlierBudgetsOnRequest() {
        val past = PastBudget(
            BudgetPeriod(BigDecimal(500), "ZAR", day(1).minusDays(10).toDate(), day(1).minusDays(1).toDate(), null, 1),
            listOf(spend(1, 500, "", TransactionType.INCOME), Transaction(TransactionType.SPENT, BigDecimal(30), day(1).minusDays(2).toDate())),
        )
        val text = describeBudget(budget, listOf(past), today = day(4))

        assertTrue(text, text.contains("### 2026-12-22 to 2026-12-31\n\n- Currency: ZAR\n- Budget: 500.00\n- Spent: 30.00"))
        assertTrue(text, text.contains("2026-12-30,30.00,,spend"))
    }

    @Test
    fun instructions() {
        val text = statementInstructions("ZAR", listOf("Lunch", "Bread, milk"), day(1), day(4))

        assertTrue(text, text.contains("use one of my tags when it fits: Lunch; Bread, milk."))
        assertTrue(text, text.contains("Only from 2027-01-01 up to and including 2027-01-04"))
        // An AI copies the example, so it has to be right
        assertEquals(listOf(ListedSpend(day(1), BigDecimal("45.50"), "Lunch")), readSpendList(text)!!.spends)
    }

    @Test
    fun saysWhatIsForBills() {
        val bills = listOf(
            spend(2, 300, "Rent", TransactionType.BILL),
            spend(9, 99, "Streaming", TransactionType.BILL),
        )
        val text = describeBudget(budget.copy(bills = bills), emptyList(), today = day(4))

        assertTrue(text, text.contains("- Set aside for bills: 399.00."))
        assertTrue(
            text,
            text.contains("date,amount,bill,went off\n2027-01-02,300.00,Rent,yes\n2027-01-09,99.00,Streaming,not yet"),
        )
        assertFalse(describeBudget(budget, emptyList(), today = day(4)).contains("ills"))
    }
}
