package com.danilkinkin.buckwheat.tile

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA")
class TodayTileTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var now = LocalDateTime.of(2026, 3, 1, 12, 0)
    private val repository = SpendsRepository(
        context,
        Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
            .allowMainThreadQueries()
            .build()
            .transactionDao(),
        object : GetCurrentDateUseCase() {
            override fun invoke(): Date = now.toDate()
        },
    )

    @Before
    fun setUp() = runBlocking {
        context.budgetDataStore.edit { it.clear() }
        Unit
    }

    private suspend fun text() =
        tileText(context, repository.leftToday(), ExtendCurrency.getInstance("ZAR"))

    // 1000 for 10 days is 100 a day
    private suspend fun setUpBudget() =
        repository.setBudget(BigDecimal(1000), LocalDate.of(2026, 3, 10).toDate())

    private suspend fun spend(value: Int) =
        repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(value), now.toDate()))

    @Test
    fun saysWhatIsLeft() = runBlocking {
        setUpBudget()
        spend(30)
        assertEquals("R70 left today", text())

        spend(90)
        // 100 - 30 - 90
        assertEquals("R20 over today", text())
    }

    @Test
    fun neverShowsYesterday() = runBlocking {
        setUpBudget()
        now = now.plusDays(1)
        assertEquals("Open to see today", text())
    }

    @Test
    fun saysNothingWithoutARunningBudget() = runBlocking {
        assertEquals("Open to see today", text())

        setUpBudget()
        repository.finishBudget(now.toDate())
        assertEquals("Open to see today", text())
    }

    @Test
    fun canKeepItToItself() = runBlocking {
        val rand = ExtendCurrency.getInstance("ZAR")
        setUpBudget()

        assertEquals("R100 left today", tileText(context, repository.leftToday(), rand, isHidden = false))
        assertEquals("Mabele", tileText(context, repository.leftToday(), rand, isHidden = true))
        // Not even that today isn't worked out
        assertEquals("Mabele", tileText(context, null, rand, isHidden = true))
    }
}
