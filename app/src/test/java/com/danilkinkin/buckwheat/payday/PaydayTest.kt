package com.danilkinkin.buckwheat.payday

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.goals.Goal
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class PaydayTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)
    private val today get() = clock.value.toLocalDate()

    @Before
    fun setUp() {
        runBlocking { context.budgetDataStore.edit { it.clear() } }
    }

    private fun plan(cameIn: Int, bills: Int, goals: Int, buffer: Int) =
        PaydayPlan(BigDecimal(cameIn), BigDecimal(bills), BigDecimal(goals), BigDecimal(buffer))

    @Test
    fun whatIsLeftIsForTheDays() {
        // A Monday
        val monday = LocalDate.of(2026, 6, 1)
        val plan = plan(10000, 3000, 1000, 500)

        // 10000 - 3000 - 1000 - 500
        assertEquals(BigDecimal(5500), plan.forDays)
        // 5500 / 30 = 183.333
        assertEquals(BigDecimal("183.33"), plan.aDay(monday, monday.plusDays(29), DayShares()))
        // A week of 5 days of 1 and 2 of 2: 5500 / 9 = 611.11
        assertEquals(BigDecimal("611.11"), plan.aDay(monday, monday.plusDays(6), DayShares(BigDecimal(2))))
        // 1000 - 900 - 200
        assertEquals(BigDecimal(-100), plan(1000, 900, 200, 0).forDays)
    }

    @Test
    fun startsTheBudgetAsPlanned() = runTest {
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        repository.addBill(Bill("Rent", BigDecimal("100.00"), today.plusDays(2), HowOften.MONTH))
        repository.setBudget(BigDecimal(500), today.plusDays(4).toDate())
        repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(20), clock.value, "Lunch"))

        repository.startPayday(
            BigDecimal("1000.00"), today.plusDays(9).toDate(), BigDecimal("50.00"),
            listOf(Goal("Laptop", BigDecimal(9000)) to BigDecimal("150.00")),
        )

        // 100 for the rent, 50 kept back and 150 for the laptop
        assertEquals(BigDecimal("300.00"), repository.getSpent().first())
        // (1000 - 300) / 10 days, and that's what the plan said
        assertEquals(BigDecimal("70.00"), repository.leftToday())
        assertEquals(
            BigDecimal("70.00"),
            PaydayPlan(BigDecimal("1000.00"), BigDecimal("100.00"), BigDecimal("150.00"), BigDecimal("50.00"))
                .aDay(today, today.plusDays(9), DayShares()),
        )
        assertEquals(BigDecimal("50.00"), repository.getBuffer().first())
        // The one before is kept
        assertEquals(BigDecimal(20), repository.getPastBudgets().await().single().spent)
    }

    @Test
    fun withoutABufferNothingIsKeptBack() = runTest {
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        repository.setBudget(BigDecimal(500), today.plusDays(4).toDate())
        repository.setBuffer(BigDecimal("50.00"))

        repository.startPayday(BigDecimal("1000.00"), today.plusDays(9).toDate(), null, emptyList())

        assertEquals(0, repository.getSpent().first().signum())
        assertEquals(BigDecimal("100.00"), repository.leftToday())
    }
}
