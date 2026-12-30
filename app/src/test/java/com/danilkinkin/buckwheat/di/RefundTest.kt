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
class RefundTest {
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

    private suspend fun daily() = repository.getDailyBudget().first()

    private suspend fun left() = repository.howMuchBudgetRest()

    private suspend fun spends() = repository.getAllSpends().await()

    private suspend fun refund(amount: Int) =
        repository.refundSpent(spends().first().uid, amount.toBigDecimal())

    private suspend fun startNewDay() {
        skipDays(1)
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
    }

    @Test
    fun refundOnTheSameDayCancelsOut() = runTest {
        setBudget(1000, days = 10)
        spend(80)
        refund(80)

        assertEquals(money(100), daily())
        assertEquals(money(0), repository.getSpentFromDailyBudget().first())
        assertEquals(money(1000), left())
    }

    @Test
    fun laterRefundIsSpreadOverTheDaysLeft() = runTest {
        setBudget(1000, days = 10)
        spend(190, "Shirt")
        startNewDay()
        // 810 over 9 days
        assertEquals(money(90), daily())

        refund(90)

        // 90 / 9 days = 10 a day more
        assertEquals(money(100), daily())
        assertEquals(money(900), left())
        // 190 - 90. It's less spending, not more budget.
        assertEquals(money(100), repository.getSpent().first())
        assertEquals(money(1000), repository.getBudget().first())
        assertTrue(repository.getTopUps().await().isEmpty())

        val spend = spends().single()
        assertEquals(100.toBigDecimal(), spend.value)
        assertEquals(90.toBigDecimal(), spend.refunded)
        assertEquals("Shirt", spend.comment)
    }

    @Test
    fun refundsAddUp() = runTest {
        setBudget(1000, days = 10)
        spend(300)
        refund(100)
        refund(150)

        val spend = spends().single()
        assertEquals(50.toBigDecimal(), spend.value)
        assertEquals(250.toBigDecimal(), spend.refunded)
        assertEquals(money(950), left())
    }

    @Test
    fun cannotRefundMoreThanWasPaid() = runTest {
        setBudget(1000, days = 10)
        spend(300)
        refund(250)
        refund(100)

        assertEquals(50.toBigDecimal(), spends().single().value)
        assertEquals(money(950), left())
    }

    @Test
    fun undoingPutsItBack() = runTest {
        setBudget(1000, days = 10)
        spend(190)
        startNewDay()
        refund(90)
        repository.undoRefund(spends().single().uid, 90.toBigDecimal())

        assertEquals(money(90), daily())
        assertEquals(money(810), left())
        assertEquals(190.toBigDecimal(), spends().single().value)
        assertEquals(0, spends().single().refunded.signum())
    }

    @Test
    fun beforeTheNewDayIsSetUp() = runTest {
        setBudget(1000, days = 10)
        spend(190)
        skipDays(1)
        // The app is still asking what to do with yesterday's money
        refund(90)
        assertEquals(money(900), left())

        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
        // 900 over 9 days, so the 90 is counted once
        assertEquals(money(100), daily())
    }

    @Test
    fun removingARefundedSpendGivesBackOnlyWhatIsLeft() = runTest {
        setBudget(1000, days = 10)
        spend(300)
        refund(100)
        val spend = spends().single()
        repository.removeSpent(spend)
        assertEquals(money(1000), left())

        // Undo
        repository.addSpent(spend)
        assertEquals(money(800), left())
        assertEquals(100.toBigDecimal(), spends().single().refunded)
    }

    @Test
    fun pastBudgetsKeepTheRefund() = runTest {
        setBudget(1000, days = 10)
        spend(300)
        refund(100)
        val uid = spends().single().uid
        skipDays(10)
        setBudget(2000, days = 10)

        val past = repository.getPastBudgets().await().single()
        assertEquals(200.toBigDecimal(), past.spent)
        assertEquals(100.toBigDecimal(), past.spends.single().refunded)

        // It's closed, so a refund now must not touch the new budget
        repository.refundSpent(uid, 50.toBigDecimal())
        assertEquals(money(2000), left())
        assertEquals(200.toBigDecimal(), repository.getPastBudgets().await().single().spent)
    }
}
