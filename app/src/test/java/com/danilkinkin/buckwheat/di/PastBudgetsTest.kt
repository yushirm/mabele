package com.danilkinkin.buckwheat.di

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.errorForReport
import com.danilkinkin.buckwheat.util.isSameDay
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.util.toLocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal

/** Uses a real database, so the queries are tested too. */
@RunWith(RobolectricTestRunner::class)
class PastBudgetsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private lateinit var database: DatabaseModule
    private lateinit var repository: SpendsRepository

    @Before
    fun setUp() {
        runBlocking { context.budgetDataStore.edit { it.clear() } }

        // Never closed: closing it while a LiveData is still reading fails the next test
        database = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
            .allowMainThreadQueries()
            .build()
        repository = SpendsRepository(context, database.transactionDao(), clock)
    }

    private fun money(value: Int): BigDecimal = value.toBigDecimal().setScale(2)

    private suspend fun setBudget(amount: Int, days: Long) = repository.setBudget(
        amount.toBigDecimal(),
        clock.value.toLocalDate().plusDays(days - 1).toDate(),
    )

    private suspend fun spend(amount: Int, tag: String = "") = repository.addSpent(
        Transaction(TransactionType.SPENT, amount.toBigDecimal(), clock.value, tag)
    )

    private fun skipDays(days: Long) {
        clock.value = clock.value.toLocalDateTime().plusDays(days).toDate()
    }

    @Test
    fun newBudgetKeepsTheOldOne() = runTest {
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        setBudget(1000, days = 10)
        val firstDay = clock.value
        spend(10)
        spend(20)
        skipDays(10)

        setBudget(500, days = 5)

        val past = repository.getPastBudgets().await().single()
        assertEquals(money(1000), past.period.amount)
        assertEquals("ZAR", past.currency.value)
        assertEquals(30.toBigDecimal(), past.spent)
        assertEquals(2, past.spends.size)
        assertTrue(isSameDay(firstDay, past.period.startDate))
        assertEquals(firstDay.toLocalDate().plusDays(9), past.period.finishDate.toLocalDate())
        assertNull(past.period.actualFinishDate)
    }

    @Test
    fun newBudgetStartsClean() = runTest {
        setBudget(1000, days = 10)
        spend(300)
        skipDays(10)

        setBudget(500, days = 5)

        // 500 / 5 days = 100, whatever happened before
        assertEquals(money(500), repository.getBudget().first())
        assertEquals(money(100), repository.getDailyBudget().first())
        assertEquals(money(500), repository.howMuchBudgetRest())
        assertTrue(repository.getAllSpends().await().isEmpty())
        assertEquals(
            listOf(TransactionType.INCOME, TransactionType.SET_DAILY_BUDGET),
            repository.getAllTransactions().await().map { it.type }.sortedBy { it.name },
        )
    }

    @Test
    fun pastBudgetsDoNotMix() = runTest {
        setBudget(1000, days = 10)
        spend(10)
        skipDays(10)
        setBudget(500, days = 5)
        spend(20)
        skipDays(5)
        setBudget(700, days = 7)
        spend(40)

        val past = repository.getPastBudgets().await()

        // Newest first
        assertEquals(listOf(money(500), money(1000)), past.map { it.period.amount })
        assertEquals(listOf(20.toBigDecimal(), 10.toBigDecimal()), past.map { it.spent })
        assertEquals(40.toBigDecimal(), repository.getAllSpends().await().single().value)
    }

    @Test
    fun finishingEarlyKeepsTheRealEndDate() = runTest {
        setBudget(1000, days = 10)
        spend(10)
        skipDays(3)
        val endedOn = clock.value
        repository.finishBudget(endedOn)
        skipDays(2)

        setBudget(500, days = 5)

        val past = repository.getPastBudgets().await().single()
        assertEquals(endedOn, past.period.actualFinishDate)
        assertEquals(endedOn, past.endDate)
    }

    @Test
    fun correctingABudgetBeforeSpendingLeavesNoHistory() = runTest {
        setBudget(1000, days = 10)
        setBudget(900, days = 10)

        assertTrue(repository.getPastBudgets().await().isEmpty())
        assertEquals(money(900), repository.getBudget().first())
        assertEquals(2, repository.getAllTransactions().await().size)
    }

    @Test
    fun finishedBudgetWithoutSpendsIsKept() = runTest {
        setBudget(1000, days = 10)
        skipDays(10)

        setBudget(500, days = 5)

        assertEquals(BigDecimal.ZERO, repository.getPastBudgets().await().single().spent)
    }

    @Test
    fun tagsFromPastBudgetsAreStillSuggested() = runTest {
        setBudget(1000, days = 10)
        spend(10, tag = "Transport")
        spend(10, tag = "Groceries")
        skipDays(10)
        setBudget(500, days = 5)
        spend(10, tag = "Groceries")

        assertEquals(listOf("Groceries", "Transport"), repository.getAllTags().await())
    }

    @Test
    fun renamingATagChangesItEverywhereAndCanBeUndone() = runTest {
        setBudget(1000, days = 10)
        spend(10, "Lunch")
        spend(20, "lunch ")
        spend(30, "Lunch bar")
        skipDays(10)
        setBudget(500, days = 5)
        spend(40, "Lunch")
        spend(50, "Food")
        repository.addSpent(Transaction(TransactionType.MONEY_IN, money(60), clock.value, "Lunch"))
        fun tags() = database.transactionDao().getAllFromAllBudgets()
            .filter { it.type == TransactionType.SPENT || it.type == TransactionType.MONEY_IN }
            .map { it.value.toInt() to it.comment }
        val before = tags()

        val old = repository.renameTag("Lunch", " Food")

        // A note on money in isn't a tag
        assertEquals(
            listOf(10 to "Food", 20 to "Food", 30 to "Lunch bar", 40 to "Food", 50 to "Food", 60 to "Lunch"),
            tags(),
        )

        repository.undoRename(old)

        assertEquals(before, tags())
    }

    @Test
    fun deletingAPastBudgetLeavesTheOthersAndCanBeUndone() = runTest {
        setBudget(1000, days = 10)
        spend(10, "Lunch")
        skipDays(10)
        setBudget(500, days = 5)
        spend(20, "Food")
        skipDays(5)
        setBudget(300, days = 3)
        spend(30)
        fun everything() = database.transactionDao().getAllFromAllBudgets()
            .map { listOf(it.uid, it.type, it.value, it.date, it.comment, it.periodId, it.refunded) }
        val before = everything()
        val (second, first) = repository.getPastBudgets().await()

        val deleted = repository.deletePastBudget(first.period.uid)!!

        assertEquals(listOf(second.period), repository.getPastBudgets().await().map { it.period })
        assertEquals(before.filter { it[5] != first.period.uid }, everything())
        assertEquals(money(270), repository.howMuchBudgetRest())

        repository.putBackPastBudget(deleted)

        assertEquals(before, everything())
        assertEquals(listOf(second.period, first.period), repository.getPastBudgets().await().map { it.period })
        assertNull(repository.deletePastBudget(999))
    }

    /** Before 0.59.1 a spend could be logged without a budget. It was in the list, and counted nowhere. */
    @Test
    fun aSpendFromBeforeTheFirstBudgetIsKept() = runTest {
        spend(45)
        // This is what came in by email
        assertTrue(context.errorForReport!!.contains("NullPointerException"))
        context.errorForReport = null
        setBudget(1000, days = 10)

        // The new budget starts whole
        assertEquals(money(1000), repository.getBudget().first())
        assertEquals(money(100), repository.getDailyBudget().first())
        assertEquals(money(0), repository.getSpentFromDailyBudget().first())
        // And the spend isn't lost
        val past = repository.getPastBudgets().await().single()
        assertEquals(listOf(money(45)), past.transactions.filter { it.type == TransactionType.SPENT }.map { it.value.setScale(2) })
    }
}
