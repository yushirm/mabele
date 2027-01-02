package com.danilkinkin.buckwheat.widget

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.goals.Goal
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.widget.comingUp.ComingUpLine
import com.danilkinkin.buckwheat.widget.comingUp.comingUp
import com.danilkinkin.buckwheat.widget.comingUp.readLines
import com.danilkinkin.buckwheat.widget.comingUp.writeLines
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class ComingUpTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)
    private val today = LocalDate.of(2027, 1, 1)

    private suspend fun lines() = comingUp(
        bills = repository.billsBetween(today, today.plusDays(31)),
        goals = repository.goalsNow(),
        day = { it.toString().drop(5) },
        money = { it.stripTrailingZeros().toPlainString() },
    )

    @Test
    fun theNextBillsAndThenTheGoals() = runTest {
        clock.value = today.atTime(12, 0).toDate()
        context.budgetDataStore.edit { it.clear() }
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        repository.setBudget(BigDecimal(1000), today.plusDays(9).toDate())
        repository.addBill(Bill("Rent", BigDecimal(300), LocalDate.of(2027, 1, 25), HowOften.MONTH))
        repository.addBill(Bill("Netflix", BigDecimal(100), today.plusDays(1), HowOften.MONTH))
        val laptop = Goal("Laptop", BigDecimal(1000))
        repository.changeGoals {
            listOf(Goal("Trip", BigDecimal(5000), already = BigDecimal(50)), laptop, Goal("Shoes", BigDecimal(50), BigDecimal(50)))
        }
        repository.putInGoal(laptop, BigDecimal(250))

        assertEquals(
            listOf(
                // One in this budget, and one after it
                ComingUpLine("Netflix", "01-02", "100"),
                ComingUpLine("Rent", "01-25", "300"),
                // What's still to save. The shoes are paid for.
                ComingUpLine("Laptop", "25%", "750"),
                ComingUpLine("Trip", "1%", "4950"),
            ),
            lines(),
        )
    }

    @Test
    fun isStoredAsText() {
        val lines = listOf(ComingUpLine("Mom's \"gift\"", "Today", "R100"))

        assertEquals(lines, readLines(writeLines(lines)))
        assertNull(writeLines(emptyList()))
        assertEquals(emptyList<ComingUpLine>(), readLines(null))
    }
}
