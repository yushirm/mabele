package com.danilkinkin.buckwheat.bank

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.util.Date

@RunWith(RobolectricTestRunner::class)
class BankCheckTest {
    private val today = LocalDate.of(2027, 1, 5)

    private fun money(amount: String) = amount.toBigDecimal()

    private fun row(amount: String, date: Date) = Transaction(TransactionType.BILL, money(amount), date, "Rent")

    private val check = BankCheck(
        left = money("700.50"),
        billsToCome = money("300"),
        keptBack = money("50"),
        goals = money("100"),
        notCounted = money("-20"),
    )

    @Test
    fun addsUpWhatShouldBeThere() {
        // 700.50 + 300 + 50 + 100 - 20
        assertEquals(money("1130.50"), check.expected)
        assertEquals(money("-30.50"), check.difference(money("1100")))
        assertEquals(money("69.50"), check.difference(money("1200")))
    }

    @Test
    fun centsDontMatter() {
        assertEquals(true, check.matches(money("1130")))
        assertEquals(true, check.matches(money("1131.49")))
        assertEquals(false, check.matches(money("1129.50")))
        assertEquals(false, check.matches(money("1131.50")))
    }

    @Test
    fun onlyBillsThatTheBankDoesntKnowYet() {
        val rows = listOf(
            row("1", today.minusDays(1).toDate()),
            row("20", today.toDate()),
            row("300", today.plusDays(9).toDate()),
            // Put in a goal by hand, so it isn't a bill
            row("4000", today.atTime(1, 0).toDate()),
        )

        assertEquals(money("320"), billsToCome(rows, today))
    }

    @Test
    fun isStoredAsText() {
        val account = BankAccount(money("-20.50"), withGoals = true)

        assertEquals(account, BankAccount.read(account.write()))
        assertNull(BankAccount().write())
        assertEquals(BankAccount(), BankAccount.read(null))
    }
}
