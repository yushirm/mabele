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
class TopUpsTest {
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

    private suspend fun topUps() = repository.getTopUps().await().map { it.value.toInt() }

    @Test
    fun topUpIsSpreadOverTheDaysLeft() = runTest {
        // 5000 for 10 days = 500 a day
        setBudget(5000, days = 10)
        spend(500)
        skipDays(5)
        // 4500 left for 5 days = 900 a day
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
        assertEquals(money(900), repository.getDailyBudget().first())

        changeTo(6000, daysLeft = 5)

        // 1000 more over 5 days = 200 a day more
        assertEquals(money(1100), repository.getDailyBudget().first())
        assertEquals(money(5500), repository.howMuchBudgetRest())
        assertEquals(listOf(1000), topUps())
        assertTrue(isSameDay(clock.value, repository.getTopUps().await().single().date))
    }

    @Test
    fun startingAmountIsKept() = runTest {
        setBudget(5000, days = 10)
        spend(500)
        changeTo(6000, daysLeft = 10)

        val stored = repository.getAllTransactions().await().associate { it.type to it.value }
        assertEquals(5000.toBigDecimal(), stored[TransactionType.INCOME])
        // 6000 / 10 days
        assertEquals(money(600), stored[TransactionType.SET_DAILY_BUDGET])
    }

    @Test
    fun changesOnTheSameDayCountAsOne() = runTest {
        setBudget(5000, days = 10)
        spend(500)
        changeTo(6000, daysLeft = 10)
        changeTo(6500, daysLeft = 10)
        assertEquals(listOf(1500), topUps())

        // Back to where it was: nothing to show
        changeTo(5000, daysLeft = 10)
        assertEquals(emptyList<Int>(), topUps())
    }

    @Test
    fun changesOnDifferentDaysAreListedSeparately() = runTest {
        setBudget(5000, days = 10)
        spend(500)
        changeTo(6000, daysLeft = 10)
        skipDays(2)
        changeTo(5700, daysLeft = 8)

        assertEquals(listOf(1000, -300), topUps())
        assertEquals(money(5700), repository.getBudget().first())
    }

    @Test
    fun changingOnlyTheDateIsNotATopUp() = runTest {
        setBudget(5000, days = 10)
        spend(500)
        changeTo(5000, daysLeft = 20)

        assertEquals(emptyList<Int>(), topUps())
        // 5000 / 20 days
        assertEquals(money(250), repository.getDailyBudget().first())
    }

    @Test
    fun topUpsStayWithTheirBudget() = runTest {
        setBudget(5000, days = 10)
        spend(500)
        changeTo(6000, daysLeft = 10)
        skipDays(10)
        setBudget(3000, days = 10)

        val past = repository.getPastBudgets().await().single()
        assertEquals(money(6000), past.period.amount)
        assertEquals(1000.toBigDecimal(), past.topUps.single().value.setScale(0))
        assertEquals(500.toBigDecimal(), past.spent)
        assertEquals(emptyList<Int>(), topUps())
    }
}
