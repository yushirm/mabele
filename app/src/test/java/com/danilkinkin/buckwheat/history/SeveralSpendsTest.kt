package com.danilkinkin.buckwheat.history

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.NearLimit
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
class SeveralSpendsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    private val today = LocalDate.of(2027, 1, 1)

    // 1000 for 10 days
    @Before
    fun setUp() {
        clock.value = today.atTime(12, 0).toDate()
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.setBudget(BigDecimal(1000), today.plusDays(9).toDate())
        }
    }

    private fun spend(amount: Int, tag: String) =
        Transaction(TransactionType.SPENT, BigDecimal(amount), clock.value, tag)

    private suspend fun tags() = repository.getAllSpends().await().map { it.comment }

    @Test
    fun givesSeveralAnotherTag() = runTest {
        val uids = repository.addAll(listOf(spend(10, "Shop"), spend(20, "shop"), spend(30, "Fuel")))
        // The one from a past budget as well
        repository.setBudget(BigDecimal(500), today.plusDays(9).toDate())
        repository.addAll(listOf(spend(40, "Shop")))

        val old = repository.setTags(uids.take(2).toSet() + repository.getAllSpends().await().single().uid, " Groceries ")

        assertEquals(listOf("Groceries"), tags())
        val past = { repository.getPastBudgets().await().single().spends.map { it.comment }.sorted() }
        assertEquals(listOf("Fuel", "Groceries", "Groceries"), past())

        repository.putBackTags(old)
        assertEquals(listOf("Shop"), tags())
        assertEquals(listOf("Fuel", "Shop", "shop"), past())
    }

    @Test
    fun deletesSeveralAndPutsThemBack() = runTest {
        repository.addAll(listOf(spend(10, "Shop")))
        clock.value = today.plusDays(1).atTime(12, 0).toDate()
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
        // 990 over 9 days
        assertEquals(BigDecimal("110.00"), repository.getDailyBudget().first())
        repository.addAll(listOf(spend(20, "Shop"), spend(30, "Fuel"), spend(7, "")))

        val picked = repository.getAllSpends().await().filter { it.comment == "Shop" }.map { it.uid }.toSet()
        val removed = repository.removeMany(picked)

        assertEquals(listOf("", "Fuel"), tags().sorted())
        // 1000 - 30 - 7
        assertEquals(BigDecimal("963.00"), repository.howMuchBudgetRest())
        // Yesterday's 10 goes to the 9 days left
        assertEquals(BigDecimal("111.11"), repository.getDailyBudget().first())

        repository.addAll(removed)
        assertEquals(listOf("", "Fuel", "Shop", "Shop"), tags().sorted())
        assertEquals(BigDecimal("933.00"), repository.howMuchBudgetRest())
        assertEquals(BigDecimal("110.00"), repository.getDailyBudget().first())
    }

    @Test
    fun aPastBudgetKeepsItsSpends() = runTest {
        val uids = repository.addAll(listOf(spend(10, "Shop")))
        repository.setBudget(BigDecimal(500), today.plusDays(9).toDate())

        assertEquals(emptyList<Transaction>(), repository.removeMany(uids.toSet()))
        assertEquals(1, repository.getPastBudgets().await().single().spends.size)
        assertEquals(BigDecimal("500.00"), repository.howMuchBudgetRest())
    }

    @Test
    fun saysWhenATagIsNearItsLimit() = runTest {
        repository.setTagLimit("Lunch", BigDecimal(100))
        suspend fun log(amount: Int, tag: String) = spend(amount, tag).let {
            repository.addSpent(it)
            repository.nearLimit(it)
        }

        assertNull(log(79, "lunch"))
        assertNull(log(500, "Fuel"))
        assertEquals(NearLimit(BigDecimal(99), BigDecimal("100.00")), log(20, "Lunch"))
        assertNull(log(1, "Lunch"))
        assertEquals(BigDecimal("-5.00"), log(5, "Lunch")?.left)
    }
}
