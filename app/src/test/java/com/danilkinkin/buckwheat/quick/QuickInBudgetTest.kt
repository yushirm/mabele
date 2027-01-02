package com.danilkinkin.buckwheat.quick

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.UsualSpend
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
class QuickInBudgetTest {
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

    private fun spend(amount: Int, tag: String, minute: Int = 0) = Transaction(
        TransactionType.SPENT, BigDecimal(amount), today.atTime(12, minute).toDate(), tag,
    )

    @Test
    fun findsTheSameSpendMinutesAgo() = runTest {
        assertNull(repository.findTwin(spend(45, "Lunch")))
        repository.addSpent(spend(45, "Lunch"))

        assertEquals("Lunch", repository.findTwin(spend(45, "lunch ", minute = 4))?.comment)
        // Too long ago, another amount, and another tag
        assertNull(repository.findTwin(spend(45, "Lunch", minute = 6)))
        assertNull(repository.findTwin(spend(46, "Lunch")))
        assertNull(repository.findTwin(spend(45, "")))
    }

    @Test
    fun takingBackTheSecondOneLeavesTheFirst() = runTest {
        repository.addSpent(spend(45, "Lunch"))
        repository.addSpent(spend(45, "Lunch", minute = 2))
        repository.removeSpent(repository.findTwin(spend(45, "Lunch", minute = 2))!!)

        val left = repository.getAllSpends().await().single()
        assertEquals(today.atTime(12, 0).toDate(), left.date)
        // 1000 - 45
        assertEquals(BigDecimal("955.00"), repository.howMuchBudgetRest())
    }

    @Test
    fun renamingATagTakesEverythingAlong() = runTest {
        repository.addSpent(spend(45, "Lunch"))
        repository.changeShopTags { listOf(ShopTag("KAUAI", "lunch"), ShopTag("ENGEN", "Fuel")) }
        repository.changeFavourites { listOf(UsualSpend(BigDecimal("45.00"), "Lunch")) }
        val shops = repository.getShopTags().first()
        val favourites = repository.getFavourites().first()

        val renamed = repository.renameTag("Lunch", "Food")
        assertEquals(listOf("Food", "Fuel"), repository.getShopTags().first().map { it.tag })
        assertEquals(listOf("Food"), repository.getFavourites().first().map { it.comment })

        repository.undoRename(renamed)
        assertEquals(shops, repository.getShopTags().first())
        assertEquals(favourites, repository.getFavourites().first())
        assertEquals(listOf("Lunch"), repository.getAllSpends().await().map { it.comment })
    }
}
