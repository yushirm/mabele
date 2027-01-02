package com.danilkinkin.buckwheat.di

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.analytics.averageADay
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class JustTrackTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    private fun day(day: Int, month: Int = 1) = LocalDate.of(2027, month, day)

    private fun goTo(date: LocalDate) {
        clock.value = date.atTime(12, 0).toDate()
    }

    @Before
    fun setUp() {
        goTo(day(10))
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.startTracking()
        }
    }

    private suspend fun spend(amount: Int, on: LocalDate? = null, isSpread: Boolean = false) = repository.addSpent(
        Transaction(
            TransactionType.SPENT, BigDecimal(amount), on?.atTime(9, 0)?.toDate() ?: clock.value, isSpread = isSpread,
        )
    )

    private suspend fun newDay(date: LocalDate) {
        goTo(date)
        // What the app does when nothing is left over
        assertEquals(0, repository.getDailyBudget().first().signum())
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
    }

    private suspend fun spentInAll() = repository.howMuchBudgetRest().negate()

    @Test
    fun onlyAddsUp() = runTest {
        spend(45)
        spend(20)
        assertEquals(BigDecimal("65.00"), repository.trackedToday())
        // Nothing to say about what's left
        assertNull(repository.leftToday())

        // One of another day, and one that's spread, aren't from today
        spend(100, on = day(10).minusDays(2))
        spend(300, isSpread = true)
        assertEquals(BigDecimal("65.00"), repository.trackedToday())
        // 45 + 20 + 100 + 300
        assertEquals(BigDecimal("465.00"), spentInAll())

        newDay(day(11))
        assertEquals(BigDecimal("0.00"), repository.trackedToday())
        spend(5)
        assertEquals(BigDecimal("470.00"), spentInAll())
    }

    @Test
    fun takingAwayAnOldOne() = runTest {
        spend(100, on = day(9))
        repository.removeSpent(repository.getAllSpends().await().single())

        assertEquals(BigDecimal("0.00"), spentInAll())
        assertEquals(BigDecimal("0.00"), repository.getDailyBudget().first())
    }

    @Test
    fun aDayIsOnlyKnownOnceTheAppWasOpened() = runTest {
        assertEquals(true, repository.isTodayWorkedOut())
        goTo(day(11))
        assertEquals(false, repository.isTodayWorkedOut())
        assertNull(repository.trackedToday())
    }

    @Test
    fun startsAgainOnTheFirst() = runTest {
        assertEquals(day(31), repository.getFinishPeriodDate().first()!!.toLocalDate())
        // Neither of these has anything to do with tracking
        repository.setRepeatWithRest(true)
        repository.setBuffer(BigDecimal(50))
        spend(45)
        repository.addSpent(Transaction(TransactionType.MONEY_IN, BigDecimal(1000), clock.value, "Salary"))
        assertEquals(BigDecimal("0.00"), repository.getDailyBudget().first())

        goTo(day(3, month = 2))
        assertEquals(true, repository.startNextBudget())

        assertEquals(day(1, 2), repository.getStartPeriodDate().first().toLocalDate())
        assertEquals(day(28, 2), repository.getFinishPeriodDate().first()!!.toLocalDate())
        assertEquals(BigDecimal("0.00"), repository.getBudget().first())
        assertEquals(BigDecimal("0.00"), spentInAll())
        assertEquals(true, repository.isJustTracking().first())

        val january = repository.getPastBudgets().await().single()
        assertEquals(true, january.isJustTracked)
        assertEquals(0, BigDecimal(45).compareTo(january.spent))
    }

    @Test
    fun makingItABudget() = runTest {
        spend(200)
        // 22 days from the 10th to the 31st
        repository.changeBudget(BigDecimal(2200), day(31).toDate())

        assertEquals(false, repository.isJustTracking().first())
        assertNull(repository.getRepeat().first())
        // 2200 over 22 days. What was spent today still comes off.
        assertEquals(BigDecimal("100.00"), repository.getDailyBudget().first())
        assertEquals(BigDecimal("-100.00"), repository.leftToday())
        assertEquals(BigDecimal("2000.00"), repository.howMuchBudgetRest())
    }

    @Test
    fun aNewBudgetIsARealOne() = runTest {
        repository.setBudget(BigDecimal(1000), day(19).toDate())

        assertEquals(false, repository.isJustTracking().first())
        assertEquals(BigDecimal("100.00"), repository.leftToday())
        // And a repeat that was picked stays
        repository.setRepeat(Repeat.Days(10))
        repository.setBudget(BigDecimal(2000), day(19).toDate())
        assertEquals(Repeat.Days(10), repository.getRepeat().first())
    }

    @Test
    fun whatItCostsADay() {
        // 1000 over 10 days, and the first day
        assertEquals(BigDecimal(100), averageADay(BigDecimal(1000), day(1), day(10)))
        assertEquals(BigDecimal(45), averageADay(BigDecimal(45), day(1), day(1)))
    }
}
