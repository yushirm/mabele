package com.danilkinkin.buckwheat.di

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.util.toLocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal

/** 1000 for 10 days, and today is the fourth with nothing spent: 1000 / 7 days left = 142.86. */
@RunWith(RobolectricTestRunner::class)
class AddListTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    @Before
    fun setUp() = runBlocking<Unit> {
        context.budgetDataStore.edit { it.clear() }
        repository.setBudget(BigDecimal(1000), clock.value.toLocalDate().plusDays(9).toDate())
        clock.value = clock.value.toLocalDateTime().plusDays(3).toDate()
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
    }

    private fun entry(amount: String, daysAgo: Long, type: TransactionType = TransactionType.SPENT) =
        Transaction(type, amount.toBigDecimal(), clock.value.toLocalDateTime().minusDays(daysAgo).toDate(), "Lunch")

    private suspend fun check(budget: String, spent: String, today: String, spentToday: String, left: String) {
        fun expect(amount: String, actual: BigDecimal) = assertEquals(amount.toBigDecimal(), actual.setScale(2))

        expect(budget, repository.getBudget().first())
        expect(spent, repository.getSpent().first())
        expect(today, repository.getDailyBudget().first())
        expect(spentToday, repository.getSpentFromDailyBudget().first())
        expect(left, repository.howMuchBudgetRest())
        // Day by day shows this one
        expect(today, dao.getLast(TransactionType.SET_DAILY_BUDGET)!!.value)
    }

    @Test
    fun earlierAndToday() = runTest {
        check("1000.00", "0.00", "142.86", "0.00", "1000.00")

        val added = repository.addAll(listOf(entry("70.00", 2), entry("35.00", 1), entry("20.00", 0)))

        // 105 over 7 days is 15 a day, and the 20 comes off today
        check("1000.00", "105.00", "127.86", "20.00", "875.00")
        assertEquals(3, repository.getAllSpends().await().size)

        repository.removeAll(added)
        check("1000.00", "0.00", "142.86", "0.00", "1000.00")
        assertEquals(0, repository.getAllSpends().await().size)
    }

    @Test
    fun roundingDoesNotAddUp() = runTest {
        // 0.10 / 7 rounds to 0.01, and 70 of those would be 0.70. Together it's 7.00 / 7 = 1.00.
        repository.addAll(List(70) { entry("0.10", 1) })

        check("1000.00", "7.00", "141.86", "0.00", "993.00")
    }

    @Test
    fun moneyInRaisesTheBudget() = runTest {
        val added = repository.addAll(listOf(entry("140.00", 1, TransactionType.MONEY_IN), entry("70.00", 1)))

        // 140 / 7 = 20 more, and 70 / 7 = 10 less
        check("1140.00", "70.00", "152.86", "0.00", "1070.00")

        repository.removeAll(added)
        check("1000.00", "0.00", "142.86", "0.00", "1000.00")
    }

    @Test
    fun undoAfterARefund() = runTest {
        val added = repository.addAll(listOf(entry("70.00", 1)))
        repository.refundSpent(added.single(), BigDecimal("35.00"))
        check("1000.00", "35.00", "137.86", "0.00", "965.00")

        repository.removeAll(added)
        check("1000.00", "0.00", "142.86", "0.00", "1000.00")
    }
}
