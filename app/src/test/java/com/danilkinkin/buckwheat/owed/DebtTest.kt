package com.danilkinkin.buckwheat.owed

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class DebtTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    private val today = LocalDate.of(2027, 1, 1)
    private val pizza = Debt("Thabo", BigDecimal("150.00"), false, "Pizza", today)
    private val fuel = Debt("Zanele", BigDecimal("80.00"), true, "", today)

    // 1000 for 10 days
    @Before
    fun setUp() {
        clock.value = today.atTime(12, 0).toDate()
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.setBudget(BigDecimal(1000), today.plusDays(9).toDate())
            repository.changeDebts { listOf(pizza, fuel) }
        }
    }

    private suspend fun debts() = repository.getDebts().first()

    private suspend fun left() = repository.howMuchBudgetRest()

    private suspend fun assertNothingChanged() {
        assertEquals(BigDecimal("1000.00"), left())
        assertEquals(BigDecimal("100.00"), repository.getDailyBudget().first())
        assertTrue(repository.getHistory().await().isEmpty())
    }

    @Test
    fun beingPaidBackIsMoneyIn() = runTest {
        val paid = repository.payBack(pizza, BigDecimal("150.00"), log = true)!!

        assertEquals(listOf(fuel), debts())
        // 1000 + 150, and 150 / 10 more a day
        assertEquals(BigDecimal("1150.00"), left())
        assertEquals(BigDecimal("115.00"), repository.getDailyBudget().first())
        val row = repository.getHistory().await().single()
        assertEquals(TransactionType.MONEY_IN to "Thabo paid me back", row.type to row.comment)

        repository.undoPayBack(paid)
        assertEquals(setOf(fuel, pizza), debts().toSet())
        assertNothingChanged()
    }

    @Test
    fun payingBackIsASpend() = runTest {
        // A part of it
        val paid = repository.payBack(fuel, BigDecimal("30.00"), log = true)!!

        assertEquals(listOf(pizza, fuel.copy(amount = BigDecimal("50.00"))), debts())
        // It's spent today, so the amount for today stays and what's left of it doesn't
        assertEquals(BigDecimal("970.00"), left())
        assertEquals(BigDecimal("70.00"), repository.leftToday())
        assertEquals("Paid Zanele back", repository.getAllSpends().await().single().comment)

        repository.undoPayBack(paid)
        assertEquals(setOf(pizza, fuel), debts().toSet())
        assertNothingChanged()
    }

    @Test
    fun withoutLoggingTheBudgetStaysTheSame() = runTest {
        repository.payBack(pizza, BigDecimal("150.00"), log = false)

        assertEquals(listOf(fuel), debts())
        assertNothingChanged()
    }

    @Test
    fun tappingTwicePaysOnce() = runTest {
        repository.payBack(pizza, BigDecimal("150.00"), log = true)
        assertNull(repository.payBack(pizza, BigDecimal("150.00"), log = true))

        assertEquals(BigDecimal("1150.00"), left())
    }

    @Test
    fun twoOfTheSameAreTwo() = runTest {
        repository.changeDebts { listOf(pizza, pizza) }
        repository.payBack(pizza, BigDecimal("150.00"), log = false)

        assertEquals(listOf(pizza), debts())
    }

    @Test
    fun isStoredAsText() {
        val debts = listOf(pizza, fuel)

        assertEquals(debts, readDebts(writeDebts(debts)))
        assertNull(writeDebts(emptyList()))
        assertThrows(Exception::class.java) {
            readDebts(writeDebts(listOf(pizza.copy(amount = BigDecimal("-5")))))
        }
    }
}
