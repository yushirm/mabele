package com.danilkinkin.buckwheat.backup

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.bank.BankAccount
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.buy.Wish
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.RestedBudgetDistributionMethod
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.di.CaloriesRepository
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.goals.Goal
import com.danilkinkin.buckwheat.groups.TagGroup
import com.danilkinkin.buckwheat.owed.Debt
import com.danilkinkin.buckwheat.quick.ShopTag
import com.danilkinkin.buckwheat.shop.BasketItem
import com.danilkinkin.buckwheat.taglook.TagLook
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.util.toLocalDateTime
import java.math.BigDecimal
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
import org.json.JSONArray
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private lateinit var database: DatabaseModule
    private lateinit var repository: SpendsRepository

    @Before
    fun setUp() {
        runBlocking { context.budgetDataStore.edit { it.clear() } }

        // Never closed: closing it while a LiveData is still reading fails the next test
        database = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
            .allowMainThreadQueries()
            .build()
        repository = SpendsRepository(context, database.transactionDao(), clock)
    }

    private fun money(value: Int): BigDecimal = value.toBigDecimal().setScale(2)

    private suspend fun setBudget(amount: Int, days: Long) = repository.setBudget(
        amount.toBigDecimal(),
        clock.value.toLocalDate().plusDays(days - 1).toDate(),
    )

    private suspend fun spend(amount: Int, tag: String = "") = repository.addSpent(
        Transaction(TransactionType.SPENT, amount.toBigDecimal(), clock.value, tag)
    )

    private fun skipDays(days: Long) {
        clock.value = clock.value.toLocalDateTime().plusDays(days).toDate()
    }

    private val backups by lazy { BackupRepository(context, database.transactionDao()) }

    /** Everything the app can remember: a past budget, and a current one with a bit of everything. */
    private suspend fun useEverything() {
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        repository.changeRestedBudgetDistributionMethod(RestedBudgetDistributionMethod.REST)
        setBudget(800, days = 5)
        spend(40, "Airtime")
        repository.addBill(
            Bill("Rent", 30.toBigDecimal(), clock.value.toLocalDate().plusDays(1), HowOften.WEEK)
        )
        repository.finishBudget(clock.value)
        setBudget(1000, days = 10)
        spend(190, "Shirt, \"blue\" 👕")
        repository.addSpent(
            Transaction(TransactionType.MONEY_IN, 500.toBigDecimal(), clock.value, "Gift")
        )
        skipDays(1)
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
        spend(25)
        repository.addSpent(
            Transaction(
                TransactionType.SPENT, 5.toBigDecimal(), clock.value, "Parking",
                isSpread = true, note = "Near the beach", photo = "slip.jpg",
            )
        )
        repository.refundSpent(repository.getAllSpends().await().first().uid, 90.toBigDecimal())
        repository.changeBudget(1700.toBigDecimal(), repository.getFinishPeriodDate().first()!!)
        repository.hideOverspendingWarn(true)
    }

    /** What a backup holds, without the time it was made. */
    private suspend fun everything() = JSONObject(backups.write(backups.current()))
        .apply { remove("savedAt") }
        .toString(2)

    @Test
    fun bringsEverythingBack() = runTest {
        useEverything()
        val before = everything()
        val left = repository.howMuchBudgetRest()
        val file = backups.write(backups.current())

        // A new phone, already used a little
        database.clearAllTables()
        context.budgetDataStore.edit { it.clear() }
        setBudget(50, days = 3)
        spend(10)

        backups.restore(backups.read(file))

        assertEquals(before, everything())
        assertEquals(left, repository.howMuchBudgetRest())
        // 1700 - (190 - 90) - 25 - 5, and the rent twice
        assertEquals(money(1510), left)

        val past = repository.getPastBudgets().await().single()
        assertEquals(40.toBigDecimal(), past.spent)
        assertEquals("Airtime", past.spends.single().comment)
    }

    @Test
    fun theAppStillWorksAfterRestoring() = runTest {
        useEverything()
        val file = backups.write(backups.current())
        backups.restore(backups.read(file))
        val left = repository.howMuchBudgetRest()

        spend(100)
        assertEquals(left - money(100), repository.howMuchBudgetRest())

        skipDays(1)
        setBudget(3000, days = 10)
        assertEquals(2, repository.getPastBudgets().await().size)
    }

    @Test
    fun everySettingOfTheBudgetIsInTheBackup() = runTest {
        useEverything()
        repository.addBudget("Trip", 500.toBigDecimal(), clock.value)
        repository.startTracking()
        CaloriesRepository(context, database.transactionDao(), clock).setTarget(2000)
        repository.setRepeat(Repeat.Monthly(25))
        repository.setRepeatWithRest(true)
        repository.setTagLimit("Lunch", 500.toBigDecimal())
        repository.setWeekLimit("Lunch", 100.toBigDecimal())
        repository.changeShoppingList { it + "Milk" }
        repository.rememberPrices(listOf(BasketItem("Milk", 30.toBigDecimal())))
        repository.setWeekendShare("1.5".toBigDecimal())
        repository.setBuffer(50.toBigDecimal())
        repository.setNoSpendTarget(8)
        repository.setTagLook(TagLook("Lunch", "L", 1))
        repository.changeTagGroups { it + TagGroup("Food", listOf("Lunch")) }
        repository.putInBin(listOf(Transaction(TransactionType.SPENT, 5.toBigDecimal(), clock.value, "Gone")))
        repository.setBankAccount(BankAccount(200.toBigDecimal(), withGoals = true))
        repository.changeShopTags { it + ShopTag("CHECKERS", "Groceries") }
        repository.changeFavourites { it + UsualSpend(25.toBigDecimal(), "Coffee") }
        repository.changeGoals { it + Goal("Laptop", 9000.toBigDecimal(), by = clock.value.toLocalDate()) }
        repository.changeDebts { it + Debt("Thabo", 150.toBigDecimal(), false, "Pizza", clock.value.toLocalDate()) }
        repository.addWish(Wish("Headphones", 900.toBigDecimal()))
        // Of this budget. The one before it was parked with its own.
        spend(5)
        repository.writeSwap()
        repository.finishBudget(clock.value)

        val stored = context.budgetDataStore.data.first().asMap().mapKeys { it.key.name }
        val restored = backups.read(backups.write(backups.current())).budget.mapKeys { it.key.name }

        // All of them, so a new one can't be forgotten here
        // The bills are with the budget that waits
        assertEquals(35, stored.size)
        assertEquals(stored, restored)
    }

    @Test
    fun restoringCanBeUndone() = runTest {
        setBudget(50, days = 3)
        val file = backups.write(backups.current())
        useEverything()
        val before = everything()

        val undo = backups.restore(backups.read(file))
        assertEquals(money(50), repository.howMuchBudgetRest())
        backups.restore(undo)

        assertEquals(before, everything())
    }

    @Test
    fun anEmptyAppCanBeRestoredToo() = runTest {
        val file = backups.write(backups.current())
        useEverything()
        backups.restore(backups.read(file))

        assertEquals(null, repository.getFinishPeriodDate().first())
        assertTrue(repository.getAllTransactions().await().isEmpty())
    }

    @Test
    fun refusesDamagedFiles() = runTest {
        useEverything()
        val file = backups.write(backups.current())

        listOf(
            "",
            "amount,comment\n40,Airtime",
            "{}",
            file.replace("mabele", "other"),
            // Cut off halfway
            file.take(file.length / 2),
            // An amount that isn't one
            file.replace("\"1700\"", "\"lots\""),
            // A budget without its end date
            JSONObject(file).apply { getJSONObject("budget").remove("finishPeriodDate") }.toString(),
            // Transactions of a past budget that isn't there
            JSONObject(file).put("pastBudgets", JSONArray()).toString(),
        ).forEach { damaged ->
            assertThrows(damaged.take(60), NotABackupException::class.java) { backups.read(damaged) }
        }
    }

    @Test
    fun refusesBackupsFromANewerApp() = runTest {
        val file = JSONObject(backups.write(backups.current())).put("format", 6).toString()

        assertThrows(NewerBackupException::class.java) { backups.read(file) }
    }

    @Test
    fun aBackupFromBeforeNotesStillWorks() = runTest {
        useEverything()
        val old = JSONObject(backups.write(backups.current()))
        val rows = old.getJSONArray("transactions")
        (0 until rows.length()).forEach { index ->
            listOf("isSpread", "note", "photo").forEach { rows.getJSONObject(index).remove(it) }
        }

        val read = backups.read(old.toString()).transactions
        assertEquals(backups.current().transactions.size, read.size)
        assertTrue(read.all { !it.isSpread && it.note == "" && it.photo == null })
    }

    @Test
    fun caloriesAreInTheBackup() = runTest {
        useEverything()
        val calories = CaloriesRepository(context, database.transactionDao(), clock)
        calories.log(BigDecimal(95), "Apple")
        val before = everything()
        val file = backups.write(backups.current())
        calories.log(BigDecimal(500), "Pie")

        backups.restore(backups.read(file))
        assertEquals(before, everything())
        assertEquals(listOf("Apple"), database.transactionDao().getAllCalories().map { it.note })
    }

    @Test
    fun aBackupFromBeforeCaloriesStillWorks() = runTest {
        useEverything()
        val old = JSONObject(backups.write(backups.current())).put("format", 1).apply { remove("calories") }

        assertEquals(0, backups.read(old.toString()).calories.size)
        assertEquals(backups.current().transactions, backups.read(old.toString()).transactions)
    }
}
