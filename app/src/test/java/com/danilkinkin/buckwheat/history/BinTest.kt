package com.danilkinkin.buckwheat.history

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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class BinTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)
    private val today = LocalDate.of(2027, 1, 1)

    // 1000 for 10 days, with lunch of 45 deleted
    @Before
    fun setUp() {
        clock.value = today.atTime(12, 0).toDate()
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.setBudget(BigDecimal(1000), today.plusDays(9).toDate())
            repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(45), clock.value, "Lunch", note = "Two", photo = "a.jpg"))
            repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(10), clock.value, "Fuel"))
            val lunch = repository.getAllSpends().await().first { it.comment == "Lunch" }
            repository.removeSpent(lunch)
            repository.putInBin(listOf(lunch))
        }
    }

    private suspend fun bin() = repository.getBin().first()

    @Test
    fun comesBackJustAsItWas() = runTest {
        assertEquals(BigDecimal("990.00"), repository.howMuchBudgetRest())
        assertEquals(true, repository.putBack(bin().single()))

        val lunch = repository.getAllSpends().await().first { it.comment == "Lunch" }
        assertEquals(listOf("Two", "a.jpg"), listOf(lunch.note, lunch.photo))
        assertEquals(BigDecimal("945.00"), repository.howMuchBudgetRest())
        assertEquals(emptyList<Binned>(), bin())
        assertNull(context.budgetDataStore.data.first()[com.danilkinkin.buckwheat.di.binStoreKey])
    }

    @Test
    fun comesBackInTheBudgetItWasIn() = runTest {
        repository.setBudget(BigDecimal(500), today.plusDays(9).toDate())
        // Both started today, and then it isn't clear. So this one starts tomorrow.
        clock.value = today.plusDays(1).atTime(12, 0).toDate()
        repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(1), clock.value))
        repository.setBudget(BigDecimal(300), today.plusDays(9).toDate())

        assertEquals(true, repository.putBack(bin().single()))
        assertEquals(BigDecimal("300.00"), repository.howMuchBudgetRest())
        assertEquals(true, repository.getPastBudgets().await().any { past -> past.spends.any { it.comment == "Lunch" } })
    }

    @Test
    fun isGoneAfterThirtyDays() = runTest {
        clock.value = today.plusDays(29).atTime(12, 0).toDate()
        assertEquals(1, bin().single().daysLeft(clock.value))
        clock.value = today.plusDays(30).atTime(12, 0).toDate()
        assertEquals(emptyList<Binned>(), bin())
    }

    @Test
    fun undoTakesItOut() = runTest {
        repository.takeOutOfBin(setOf(bin().single().transaction.uid))
        assertEquals(emptyList<Binned>(), bin())
    }

    @Test
    fun isStoredAsText() = runTest {
        assertEquals(bin(), readBin(writeBin(bin())))
        assertEquals(bin().single().transaction.uid, readBin(writeBin(bin())).single().transaction.uid)
        assertNull(writeBin(emptyList()))
    }
}
