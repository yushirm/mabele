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
class MoneyInTest {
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

    private suspend fun changeTo(amount: Int, daysLeft: Long) = repository.changeBudget(
        amount.toBigDecimal(),
        clock.value.toLocalDate().plusDays(daysLeft - 1).toDate(),
    )

    private suspend fun moneyIn(amount: Int, note: String = "") = repository.addSpent(
        Transaction(TransactionType.MONEY_IN, amount.toBigDecimal(), clock.value, note)
    )

    private suspend fun daily() = repository.getDailyBudget().first()

    private suspend fun left() = repository.howMuchBudgetRest()

    private suspend fun topUps() = repository.getTopUps().await().map { it.type to it.value.toInt() }

    @Test
    fun moneyInIsSpreadOverTheDaysLeft() = runTest {
        // 1000 for 10 days = 100 a day
        setBudget(1000, days = 10)
        spend(40)
        moneyIn(500, "Sold a monitor")

        // 500 / 10 days = 50 a day more
        assertEquals(money(150), daily())
        assertEquals(money(1500), repository.getBudget().first())
        // 1500 - 40
        assertEquals(money(1460), left())
        // It isn't a negative spend
        assertEquals(money(40), repository.getSpentFromDailyBudget().first())
        assertEquals(listOf(40), repository.getAllSpends().await().map { it.value.toInt() })
        assertEquals("Sold a monitor", repository.getTopUps().await().single().comment)
        // The chart compares spending with this
        assertEquals(
            money(150),
            repository.getAllTransactions().await().single { it.type == TransactionType.SET_DAILY_BUDGET }.value,
        )
    }

    @Test
    fun moneyCarriedOverToTodayStays() = runTest {
        setBudget(1000, days = 10)
        skipDays(1)
        // 100 not spent yesterday, all added to today
        repository.setDailyBudget(200.toBigDecimal())
        moneyIn(900)

        // 200 + 900 / 9 days
        assertEquals(money(300), daily())
        // 1900 - 300 for today, over the 8 days after it
        assertEquals(money(200), repository.whatBudgetForDay(excludeCurrentDay = true))
    }

    @Test
    fun theNextDaysGetTheirShare() = runTest {
        setBudget(1000, days = 10)
        moneyIn(500)
        spend(150)
        skipDays(1)
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))

        // 1500 - 150 over 9 days
        assertEquals(money(150), daily())
    }

    @Test
    fun removingItTakesItBack() = runTest {
        setBudget(1000, days = 10)
        moneyIn(500)
        repository.removeSpent(repository.getTopUps().await().single())

        assertEquals(money(100), daily())
        assertEquals(money(1000), left())
        assertTrue(repository.getHistory().await().isEmpty())
    }

    @Test
    fun removingItOnALaterDay() = runTest {
        setBudget(1000, days = 10)
        moneyIn(500)
        spend(150)
        skipDays(1)
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
        repository.removeSpent(repository.getTopUps().await().single())

        // 1000 - 150 = 850 left over 9 days = 94.44
        assertEquals(money(850), left())
        assertEquals("94.44".toBigDecimal(), daily())
    }

    @Test
    fun eachEntryStaysSeparate() = runTest {
        setBudget(1000, days = 10)
        spend(40)
        moneyIn(500)
        moneyIn(200)
        changeTo(2000, daysLeft = 10)

        assertEquals(
            listOf(
                TransactionType.MONEY_IN to 500,
                TransactionType.MONEY_IN to 200,
                // 2000 - 1000 - 500 - 200
                TransactionType.TOP_UP to 300,
            ),
            topUps(),
        )
        assertEquals(money(200), daily())
    }

    @Test
    fun beforeTheNewDayIsSetUp() = runTest {
        setBudget(1000, days = 10)
        skipDays(1)
        // The app is still asking what to do with yesterday's money
        moneyIn(500)
        assertEquals(money(100), daily())

        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
        // 1500 over 9 days, so the 500 is counted once
        assertEquals("166.67".toBigDecimal(), daily())
    }

    @Test
    fun onTheLastDayItIsAllForToday() = runTest {
        setBudget(1000, days = 1)
        moneyIn(500)

        assertEquals(money(1500), daily())
    }

    @Test
    fun startingANewBudgetKeepsItInHistory() = runTest {
        setBudget(1000, days = 10)
        moneyIn(500, "Gift")
        setBudget(3000, days = 10)

        val past = repository.getPastBudgets().await().single()
        assertEquals(money(1500), past.period.amount)
        assertEquals("Gift", past.history.single().comment)
        assertEquals(BigDecimal.ZERO, past.spent)
        assertTrue(topUps().isEmpty())
    }

    @Test
    fun notesAreNotTags() = runTest {
        setBudget(1000, days = 10)
        spend(40, "Groceries")
        moneyIn(500, "Gift")

        assertEquals(listOf("Groceries"), repository.getAllTags().await())
    }
}
