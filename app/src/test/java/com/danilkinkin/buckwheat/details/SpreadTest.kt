package com.danilkinkin.buckwheat.details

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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class SpreadTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    private val today = LocalDate.of(2027, 1, 1)

    // 1000 for 10 days, with 30 spent today
    @Before
    fun setUp() {
        clock.value = today.atTime(12, 0).toDate()
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.setBudget(BigDecimal(1000), today.plusDays(9).toDate())
            repository.addSpent(spend(30))
        }
    }

    private fun spend(amount: Int, isSpread: Boolean = false) =
        Transaction(TransactionType.SPENT, BigDecimal(amount), clock.value, "Car", isSpread = isSpread)

    /** Today's amount, what's spent of it, and what's left of everything. */
    private suspend fun assertAmounts(today: String, spentToday: String, left: String) {
        assertEquals(BigDecimal(today), repository.getDailyBudget().first())
        assertEquals(BigDecimal(spentToday), repository.getSpentFromDailyBudget().first())
        assertEquals(BigDecimal(left), repository.howMuchBudgetRest())
        assertEquals(0, dao.getLast(TransactionType.SET_DAILY_BUDGET)!!.value.compareTo(BigDecimal(today)))
    }

    private suspend fun car() = repository.getAllSpends().await().single { it.isSpread }

    @Test
    fun comesOffEveryDayLeft() = runTest {
        repository.addSpent(spend(400, isSpread = true))
        // 100 - 400 / 10, and 1000 - 400 - 30
        assertAmounts(today = "60.00", spentToday = "30.00", left = "570.00")

        // 570 / 9 days
        clock.value = today.plusDays(1).atTime(12, 0).toDate()
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
        assertAmounts(today = "63.33", spentToday = "0.00", left = "570.00")
    }

    @Test
    fun removingItGivesEveryDayItsShareBack() = runTest {
        repository.addSpent(spend(400, isSpread = true))
        repository.removeSpent(car())

        assertAmounts(today = "100.00", spentToday = "30.00", left = "970.00")
    }

    @Test
    fun aRefundIsSpreadToo() = runTest {
        repository.addSpent(spend(400, isSpread = true))
        repository.refundSpent(car().uid, BigDecimal(100))
        // 100 - 300 / 10
        assertAmounts(today = "70.00", spentToday = "30.00", left = "670.00")

        repository.undoRefund(car().uid, BigDecimal(100))
        assertAmounts(today = "60.00", spentToday = "30.00", left = "570.00")
    }

    @Test
    fun aListCanHaveBoth() = runTest {
        val added = repository.addAll(listOf(spend(20), spend(400, isSpread = true)))
        assertAmounts(today = "60.00", spentToday = "50.00", left = "550.00")

        repository.removeAll(added)
        assertAmounts(today = "100.00", spentToday = "30.00", left = "970.00")
    }

    @Test
    fun changingItsMindInTheEditor() = runTest {
        // The editor takes the old one away and adds the new one
        val first = spend(50).also { repository.addSpent(it) }
        val saved = repository.getAllSpends().await().single { it.value.compareTo(first.value) == 0 }
        repository.removeSpent(saved)
        repository.addSpent(saved.copy(isSpread = true))

        // 100 - 50 / 10
        assertAmounts(today = "95.00", spentToday = "30.00", left = "920.00")
    }
}
