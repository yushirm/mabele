package com.danilkinkin.buckwheat.swap

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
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
import java.util.Date

@RunWith(RobolectricTestRunner::class)
class SwapTest {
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

    private val first = LocalDate.of(2026, 6, 1)

    private fun spend(amount: Int, tag: String, day: Long = 1, minute: Long = 0) = Transaction(
        TransactionType.SPENT, BigDecimal(amount), first.plusDays(day).atTime(12, 0).plusMinutes(minute).toDate(), tag,
    )

    private fun compare(theirs: List<Transaction>, mine: List<Transaction>, seen: List<Transaction> = emptyList()) =
        compare(theirs, mine, seen.map { keyOf(it) }.toSet(), first, first.plusDays(9))

    @Test
    fun addsOnlyWhatIsNew() {
        val lunch = spend(50, "Lunch")
        val taxi = spend(80, "Taxi", minute = 5)

        val swap = compare(theirs = listOf(lunch, taxi), mine = listOf(lunch))

        assertEquals(listOf(taxi), swap.new)
        assertEquals(BigDecimal(80), swap.difference)
        // And a second time there's nothing left to do
        assertTrue(compare(listOf(lunch, taxi), listOf(lunch, taxi)).isEmpty)
    }

    @Test
    fun theSameSpendOnTwoPhonesIsTwoSpends() {
        // Both bought a coffee, a minute apart
        val mine = spend(30, "Coffee")
        val theirs = spend(30, "Coffee", minute = 1)

        assertEquals(listOf(theirs), compare(listOf(theirs), listOf(mine)).new)
    }

    @Test
    fun whatWasDeletedHereStaysAway() {
        val lunch = spend(50, "Lunch")

        assertTrue(compare(theirs = listOf(lunch), mine = emptyList(), seen = listOf(lunch)).isEmpty)
    }

    @Test
    fun theNewestChangeWins() {
        val old = spend(50, "Lunch")
        val new = spend(65, "Lunch")

        // Changed there
        val there = compare(theirs = listOf(new), mine = listOf(old), seen = listOf(old))
        assertEquals(listOf(old to new), there.changed)
        // 65 - 50
        assertEquals(BigDecimal(15), there.difference)
        // Changed here, and they still have the old one
        assertTrue(compare(theirs = listOf(old), mine = listOf(new), seen = listOf(old)).isEmpty)
        // On both, and nobody can say which is right
        val both = compare(theirs = listOf(new), mine = listOf(spend(70, "Lunch")), seen = listOf(old))
        assertTrue(both.isEmpty)
        assertEquals(1, both.differs.size)
    }

    @Test
    fun severalAtTheSameMoment() {
        // From a list that was added at once
        val list = listOf(spend(10, "Bread"), spend(20, "Milk"), spend(20, "Milk"))

        assertEquals(listOf(spend(20, "Milk")), compare(theirs = list, mine = list.dropLast(1)).new)
    }

    @Test
    fun onlyThisBudget() {
        val swap = compare(listOf(spend(10, "Before", day = -1), spend(20, "Later", day = 10), spend(5, "In it")), emptyList())

        assertEquals(listOf("In it"), swap.new.map { it.comment })
        assertEquals(2, swap.outside)
    }

    @Test
    fun theFileCanBeReadBack() {
        val spends = listOf(
            spend(50, "Lunch").copy(note = "With \"Thabo\"", refunded = BigDecimal("5.50"), isSpread = true, photo = "a.jpg"),
        )

        // The photo stays on the phone
        assertEquals(SwapFile("ZAR", spends.map { it.copy(photo = null) }), readSwap(writeSwap(SwapFile("ZAR", spends))))
        assertNull(readSwap(writeSwap(SwapFile(null, emptyList()))).currency)
        for (text in listOf("", "hello", "{}", """{"app":"mabele","format":5,"budget":{}}""")) {
            assertThrows(NotASwapFileException::class.java) { readSwap(text) }
        }
    }

    @Test
    fun addingIsCountedAndCanBeUndone() = runTest {
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        repository.setBudget(BigDecimal(1000), today.plusDays(9).toDate())
        val mine = Transaction(TransactionType.SPENT, BigDecimal(20), clock.value, "Lunch")
        repository.addSpent(mine)
        // Now the other phone has it, and makes it 25
        repository.writeSwap()
        val taxi = Transaction(TransactionType.SPENT, BigDecimal(30), Date(clock.value.time + 1000), "Taxi")
        val theirs = SwapFile("ZAR", listOf(mine.copy(value = BigDecimal(25)), taxi))

        val swap = repository.compareSwap(theirs)!!
        assertEquals(listOf(taxi), swap.new)
        assertEquals(1, swap.changed.size)
        // (1000 / 10) - 20
        assertEquals(0, BigDecimal(80).compareTo(repository.leftToday()))

        val added = repository.addSwap(swap)

        // 100 - 25 - 30
        assertEquals(0, BigDecimal(45).compareTo(repository.leftToday()))
        assertEquals(listOf("Lunch", "Taxi"), dao.getAllNow(TransactionType.SPENT).map { it.comment }.sorted())
        assertTrue(repository.compareSwap(theirs)!!.isEmpty)

        repository.undoSwap(swap, added)

        assertEquals(0, BigDecimal(80).compareTo(repository.leftToday()))
        assertEquals(listOf(0), dao.getAllNow(TransactionType.SPENT).map { it.value.compareTo(BigDecimal(20)) })
        // It can be added again
        assertEquals(listOf(taxi), repository.compareSwap(theirs)!!.new)
    }

    @Test
    fun anotherCurrencyIsRefused() = runTest {
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        repository.setBudget(BigDecimal(1000), today.plusDays(9).toDate())

        assertNull(repository.compareSwap(SwapFile("EUR", listOf(spend(10, "Lunch")))))
    }

    @Test
    fun forgetsWhatIsFromBefore() {
        val before = keyOf(spend(10, "Old", day = -5))
        val now = keyOf(spend(10, "New"))

        assertEquals(listOf(now), listOf(before, now).since(first.toDate()))
    }
}
