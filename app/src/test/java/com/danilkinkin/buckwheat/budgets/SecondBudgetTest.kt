package com.danilkinkin.buckwheat.budgets

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.asLiveData
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.backup.BackupRepository
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.goals.Goal
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class SecondBudgetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    private val today = LocalDate.of(2027, 1, 1)

    // 1000 for 10 days, with 300 of it for the rent and 40 spent
    @Before
    fun setUp() {
        clock.value = today.atTime(12, 0).toDate()
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
            repository.addBill(Bill("Rent", BigDecimal(300), today.plusDays(4), HowOften.MONTH))
            repository.setBudget(BigDecimal(1000), today.plusDays(9).toDate())
            repository.setRepeat(Repeat.Days(10))
            spend(40, "Lunch")
        }
    }

    private suspend fun spend(amount: Int, tag: String = "") =
        repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(amount), clock.value, tag))

    private suspend fun assertAmounts(today: String, left: String) {
        assertEquals(BigDecimal(today), repository.leftToday())
        assertEquals(BigDecimal(left), repository.howMuchBudgetRest())
    }

    private suspend fun spends() = repository.getAllSpends().await().map { it.value.toInt() }

    @Test
    fun theyDontTouchEachOther() = runTest {
        // (1000 - 300) / 10 - 40
        assertAmounts(today = "30.00", left = "660.00")

        repository.addBudget("Holiday", BigDecimal(2000), today.plusDays(3).toDate())
        // 2000 / 4. Without the rent, and without starting again.
        assertAmounts(today = "500.00", left = "2000.00")
        assertEquals("Holiday", repository.getBudgetName().first())
        assertEquals(ExtendCurrency.getInstance("ZAR"), repository.getCurrency().first())
        assertEquals(emptyList<Bill>(), repository.getBills().first())
        assertNull(repository.getRepeat().first())
        assertEquals(emptyList<Int>(), spends())
        spend(150)
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("EUR"))

        val everyday = repository.getParked().first().single()
        assertEquals(listOf(1, ""), listOf(everyday.id, everyday.name))
        assertEquals(BigDecimal("660.00"), everyday.left.setScale(2))

        repository.goToBudget(1)
        assertAmounts(today = "30.00", left = "660.00")
        assertEquals(listOf(40), spends())
        assertEquals("Rent", repository.getBills().first().single().name)
        assertEquals(Repeat.Days(10), repository.getRepeat().first())
        assertEquals(ExtendCurrency.getInstance("ZAR"), repository.getCurrency().first())
        spend(5)

        repository.goToBudget(2)
        assertAmounts(today = "350.00", left = "1850.00")
        assertEquals(listOf(150), spends())
        assertEquals(ExtendCurrency.getInstance("EUR"), repository.getCurrency().first())
    }

    @Test
    fun aThirdOneHasItsOwnPlace() = runTest {
        repository.addBudget("Holiday", BigDecimal(2000), today.plusDays(3).toDate())
        spend(1)
        repository.addBudget("Party", BigDecimal(500), today.toDate())
        spend(2)

        assertEquals(listOf("", "Holiday"), repository.getParked().first().map { it.name })
        repository.goToBudget(2)
        assertEquals(listOf(1), spends())
        repository.goToBudget(3)
        assertEquals(listOf(2), spends())
        repository.goToBudget(1)
        assertEquals(listOf(40), spends())
        assertEquals(listOf("Holiday", "Party"), repository.getParked().first().map { it.name })
    }

    @Test
    fun closingTheHoliday() = runTest {
        repository.addBudget("Holiday", BigDecimal(2000), today.plusDays(3).toDate())
        spend(150)
        repository.finishBudget(clock.value)
        repository.closeAndGoTo(1)

        assertAmounts(today = "30.00", left = "660.00")
        assertEquals(emptyList<ParkedBudget>(), repository.getParked().first())
        val holiday = repository.getPastBudgets().await().single()
        assertEquals(0, holiday.spent.compareTo(BigDecimal(150)))
        assertEquals(0, holiday.period.amount.compareTo(BigDecimal(2000)))
    }

    @Test
    fun finishesWhatWasInterrupted() = runTest {
        repository.addBudget("Holiday", BigDecimal(2000), today.plusDays(3).toDate())
        spend(150)
        val switching = stringPreferencesKey("switching")

        // Stopped after the rows had changed places: doing it again changes nothing
        context.budgetDataStore.edit { it[switching] = "-1:-2" }
        repository.finishSwitch()
        assertEquals(listOf(150), spends())
        assertEquals(1, dao.getAllFromAllBudgets().count { it.periodId == -1 && it.type == TransactionType.SPENT })

        // Stopped before: it's done now
        dao.swapBudgets(-2, -1)
        assertEquals(listOf(40), spends())
        context.budgetDataStore.edit { it[switching] = "-1:-2" }
        repository.finishSwitch()
        assertEquals(listOf(150), spends())
        assertNull(context.budgetDataStore.data.first()[switching])
    }

    @Test
    fun theOthersAreStillFound() = runTest {
        repository.changeGoals { listOf(Goal("Laptop", BigDecimal(1000))) }
        repository.putInGoal(repository.getGoals().first().single(), BigDecimal(100))
        repository.addBudget("Holiday", BigDecimal(2000), today.plusDays(3).toDate())
        spend(150, "Lunch")

        val everyday = repository.getParkedBudgets().asLiveData().await().single()
        assertEquals(listOf("Lunch"), everyday.spends.map { it.comment })
        assertEquals(0, everyday.period.amount.compareTo(BigDecimal(1000)))
        // What was put in a goal counts, whichever budget it came from
        assertEquals(0, repository.goalsNow().single().saved.compareTo(BigDecimal(100)))
        assertEquals(2, repository.spendsInThisCurrency().size)

        // But not in another currency
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("EUR"))
        assertEquals(0, repository.goalsNow().single().saved.signum())
        assertEquals(1, repository.spendsInThisCurrency().size)
    }

    @Test
    fun areInTheBackup() = runTest {
        repository.addBudget("Holiday", BigDecimal(2000), today.plusDays(3).toDate())
        spend(150)
        val backups = BackupRepository(context, dao)
        val file = backups.write(backups.current())

        context.budgetDataStore.edit { it.clear() }
        backups.restore(backups.read(file))
        assertAmounts(today = "350.00", left = "1850.00")
        repository.goToBudget(1)
        assertAmounts(today = "30.00", left = "660.00")

        // Rows of a budget that isn't there would never be seen again
        val broken = file.replace("\"pastBudget\": -1", "\"pastBudget\": -7")
        assertThrows(Exception::class.java) { backups.read(broken) }
    }

    @Test
    fun renaming() = runTest {
        repository.setBudgetName(" Home ")
        assertEquals("Home", repository.getBudgetName().first())
        repository.addBudget("Holiday", BigDecimal(2000), today.plusDays(3).toDate())
        assertEquals("Home", repository.getParked().first().single().name)
    }
}
