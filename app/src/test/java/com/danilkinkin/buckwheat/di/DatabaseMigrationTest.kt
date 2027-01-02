package com.danilkinkin.buckwheat.di

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.data.entities.Calories
import com.danilkinkin.buckwheat.data.entities.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.math.BigDecimal
import java.util.Date

@RunWith(RobolectricTestRunner::class)
class DatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    /** Creates an empty database exactly as that version of the app would have. */
    private fun createDatabase(name: String, version: Int): SQLiteDatabase {
        val schema = JSONObject(
            File("schemas/${DatabaseModule::class.java.name}/$version.json").readText()
        ).getJSONObject("database")
        val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        val database = SQLiteDatabase.openOrCreateDatabase(file, null)

        schema.getJSONArray("entities").objects().forEach {
            database.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", it.getString("tableName")))
        }
        val setup = schema.getJSONArray("setupQueries")
        (0 until setup.length()).forEach { database.execSQL(setup.getString(it)) }
        database.version = version

        return database
    }

    @Test
    fun upgradeFrom5KeepsTheCurrentBudget() {
        createDatabase("upgrade-test", version = 5).use {
            it.execSQL("INSERT INTO transactions (type, value, date) VALUES ('INCOME', '1000', 1)")
            it.execSQL("INSERT INTO transactions (type, value, date, comment) VALUES ('SPENT', '12.50', 2, 'Groceries')")
        }

        // Opens it the way the app does
        val database = DatabaseModule.open(context, "upgrade-test")
        val transactions = database.transactionDao().getAll().await()

        assertEquals(listOf(TransactionType.INCOME, TransactionType.SPENT), transactions.map { it.type })
        assertEquals(BigDecimal("12.50"), transactions[1].value)
        assertEquals(Date(2), transactions[1].date)
        assertEquals("Groceries", transactions[1].comment)
        assertTrue(database.transactionDao().getPastBudgets().await().isEmpty())
    }

    @Test
    fun upgradeFrom6KeepsEverythingAndHasNoRefunds() {
        createDatabase("upgrade-test-6", version = 6).use {
            it.execSQL("INSERT INTO transactions (type, value, date) VALUES ('INCOME', '1000', 1)")
            it.execSQL("INSERT INTO transactions (type, value, date, comment) VALUES ('SPENT', '12.50', 2, 'Groceries')")
            it.execSQL("INSERT INTO transactions (type, value, date, comment) VALUES ('MONEY_IN', '500', 3, 'Gift')")
            it.execSQL("INSERT INTO budget_periods (uid, amount, currency, startDate, finishDate) VALUES (1, '800', 'ZAR', 1, 2)")
            it.execSQL("INSERT INTO transactions (type, value, date, periodId) VALUES ('SPENT', '40', 1, 1)")
        }

        val database = DatabaseModule.open(context, "upgrade-test-6")
        val transactions = database.transactionDao().getAll().await()

        assertEquals(
            listOf(TransactionType.INCOME, TransactionType.SPENT, TransactionType.MONEY_IN),
            transactions.map { it.type },
        )
        assertEquals(BigDecimal("12.50"), transactions[1].value)
        assertTrue(transactions.all { it.refunded.signum() == 0 })

        val past = database.transactionDao().getPastBudgets().await().single()
        assertEquals(BigDecimal("800"), past.period.amount)
        assertEquals(BigDecimal("40"), past.spent)
    }

    @Test
    fun upgradeFrom7KeepsEverythingAndCanCountCalories() {
        createDatabase("upgrade-test-7", version = 7).use {
            it.execSQL("INSERT INTO transactions (type, value, date) VALUES ('INCOME', '1000', 1)")
            it.execSQL("INSERT INTO transactions (type, value, date, comment, refunded) VALUES ('SPENT', '12.50', 2, 'Groceries', '3')")
        }

        val dao = DatabaseModule.open(context, "upgrade-test-7").transactionDao()
        val spend = dao.getAll().await()[1]

        assertEquals(BigDecimal("12.50") to BigDecimal("3"), spend.value to spend.refunded)
        assertTrue(dao.getAllCalories().isEmpty())
        dao.insertCalories(Calories(95, "Apple", Date(3)))
        assertEquals(95, dao.getAllCalories().single().value)
    }

    @Test
    fun upgradeFrom8KeepsEverythingAndHasNoDetails() {
        createDatabase("upgrade-test-8", version = 8).use {
            it.execSQL("INSERT INTO transactions (type, value, date) VALUES ('INCOME', '1000', 1)")
            it.execSQL("INSERT INTO transactions (type, value, date, comment, refunded) VALUES ('SPENT', '12.50', 2, 'Groceries', '3')")
            it.execSQL("INSERT INTO transactions (type, value, date, comment) VALUES ('BILL', '300', 3, 'Rent')")
            it.execSQL("INSERT INTO budget_periods (uid, amount, currency, startDate, finishDate) VALUES (1, '800', 'ZAR', 1, 2)")
            it.execSQL("INSERT INTO transactions (type, value, date, periodId) VALUES ('SPENT', '40', 1, 1)")
            it.execSQL("INSERT INTO calories (value, note, date) VALUES (95, 'Apple', 3)")
        }

        val dao = DatabaseModule.open(context, "upgrade-test-8").transactionDao()
        val rows = dao.getAllFromAllBudgets()

        assertEquals(listOf("1000", "12.50", "300", "40"), rows.map { it.value.toPlainString() })
        assertEquals("Groceries" to BigDecimal("3"), rows[1].comment to rows[1].refunded)
        assertTrue(rows.all { !it.isSpread && it.note == "" && it.photo == null })
        assertEquals(1, dao.getAllPeriods().size)
        assertEquals("Apple", dao.getAllCalories().single().note)

        dao.insert(rows[1].copy(isSpread = true, note = "From the market", photo = "a.jpg"))
        val added = dao.getAllFromAllBudgets().last()
        assertEquals(Triple(true, "From the market", "a.jpg"), Triple(added.isSpread, added.note, added.photo))
    }
}
