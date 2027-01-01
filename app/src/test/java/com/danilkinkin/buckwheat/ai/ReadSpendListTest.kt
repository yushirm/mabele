package com.danilkinkin.buckwheat.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ReadSpendListTest {
    private fun spend(day: Int, amount: String, tag: String = "", isMoneyIn: Boolean = false) =
        ListedSpend(LocalDate.of(2027, 1, day), amount.toBigDecimal(), tag, isMoneyIn)

    @Test
    fun whatAnAIAnswers() {
        val list = readSpendList(
            """
            Here's your list, with the transfer left out:

            ```csv
            date,amount,tag,type
            2027-01-02,45.50,Lunch,spend
            2027-01-03,1200,"Bread, milk",spend
            2027-01-04,500.00,Gift,money in
            ```

            I wasn't sure about one, from the 3rd.
            """
        )!!

        assertEquals(
            listOf(spend(2, "45.50", "Lunch"), spend(3, "1200.00", "Bread, milk"), spend(4, "500.00", "Gift", true)),
            list.spends,
        )
        assertEquals(emptyList<String>(), list.notUnderstood)
    }

    @Test
    fun aTable() {
        val list = readSpendList(
            """
            | Date | Tag | Amount |
            |------|:---:|-------:|
            | 2027-01-02 | Lunch | R45.50 |
            | 2027-01-03 |  | R1 200.00 |
            """
        )!!

        assertEquals(listOf(spend(2, "45.50", "Lunch"), spend(3, "1200.00")), list.spends)
        assertEquals(emptyList<String>(), list.notUnderstood)
    }

    @Test
    fun blankLinesDoNotEndIt() {
        val list = readSpendList("date,amount\n2027-01-02,1\n\n2027-01-03,2\n\nThat's all of them, I think.")!!

        assertEquals(listOf(spend(2, "1.00"), spend(3, "2.00")), list.spends)
        assertEquals(emptyList<String>(), list.notUnderstood)
    }

    @Test
    fun saysWhatItCannotRead() {
        val list = readSpendList(
            """
            date,amount,tag,type
            05/01/2027,45,Lunch,spend
            2027-01-05,1.234,Lunch,spend
            2027-01-05,45,Bread, milk,spend
            2027-01-05,45,Savings,transfer
            2027-02-30,45,Lunch,spend

            2027-13-01,45,Lunch,spend
            """.trimIndent()
        )!!

        assertEquals(emptyList<ListedSpend>(), list.spends)
        assertEquals(6, list.notUnderstood.size)
        assertEquals("05/01/2027,45,Lunch,spend", list.notUnderstood[0])
    }

    @Test
    fun aMinusSaysWhatWasSpent() {
        val bank = readSpendList("Date;Amount;Description\n2027/01/02;-45,50;SHOP\n2027/01/03;500,00;SALARY")!!
        assertEquals(listOf(spend(2, "45.50", "SHOP"), spend(3, "500.00", "SALARY", true)), bank.spends)

        // With a type, the minus says nothing new
        val typed = readSpendList("date,amount,type\n2027-01-02,-45.50,spend\n2027-01-03,10,spend")!!
        assertEquals(listOf(spend(2, "45.50"), spend(3, "10.00")), typed.spends)
    }

    @Test
    fun readsItsOwnExport() {
        val list = readSpendList(
            "amount,comment,commit_time,type,refunded\r\n25,Lunch,2027-01-02 14:30,spend,15\r\n0,Shoes,2027-01-02 15:00,spend,80\r\n"
        )!!

        // Shoes were refunded completely
        assertEquals(listOf(spend(2, "25.00", "Lunch")), list.spends)
    }

    @Test
    fun anEmptyLastColumn() {
        val list = readSpendList("date\tamount\ttag\n2027-01-02\t45\t\n")!!

        assertEquals(listOf(spend(2, "45.00")), list.spends)
        assertEquals(emptyList<String>(), list.notUnderstood)
    }

    @Test
    fun otherTextIsNoList() {
        assertNull(readSpendList("R25.00 paid at Lunch Place, card *1234. Avail R1 234.56"))
        assertNull(readSpendList("I need the date, amount and tag."))
        assertNull(readSpendList(""))
    }

    @Test
    fun amounts() {
        listOf(
            "45" to "45.00",
            "45.5" to "45.50",
            "R 1,234.50" to "1234.50",
            "R1\u00a0234,50" to "1234.50",
            "1.234,50" to "1234.50",
            "1,234" to "1234.00",
            "1,234,567.89" to "1234567.89",
            "-R45.00" to "-45.00",
            "(45.00)" to "-45.00",
            "45.00 ZAR" to "45.00",
        ).forEach { (text, amount) -> assertEquals(text, amount.toBigDecimal(), readMoney(text)) }

        // Each of these could be something else
        listOf("1.234", "12,3456", "1,23,456", "45.00 or 50.00", "", "R").forEach { assertNull(it, readMoney(it)) }
    }
}
