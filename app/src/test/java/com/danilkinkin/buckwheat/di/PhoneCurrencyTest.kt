package com.danilkinkin.buckwheat.di

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.ExtendCurrency
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class PhoneCurrencyTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repository = SpendsRepository(context, FakeTransactionDao(), GetCurrentDateUseCase())

    @Before
    fun setUp() = runTest { context.budgetDataStore.edit { it.clear() } }

    private suspend fun currencyAfterStartingIn(locale: Locale): String? {
        repository.startWithCurrencyOf(locale)
        return repository.getCurrency().first().value
    }

    @Test
    fun startsWithTheCurrencyOfThePhone() = runTest {
        assertEquals("ZAR", currencyAfterStartingIn(Locale("en", "ZA")))
    }

    @Test
    fun keepsAChosenCurrency() = runTest {
        repository.changeDisplayCurrency(ExtendCurrency.getInstance("EUR"))
        assertEquals("EUR", currencyAfterStartingIn(Locale("en", "ZA")))
    }

    @Test
    fun keepsItTurnedOff() = runTest {
        repository.changeDisplayCurrency(ExtendCurrency.none())
        assertEquals(null, currencyAfterStartingIn(Locale("en", "ZA")))
    }

    @Test
    fun staysEmptyWithoutARegion() = runTest {
        assertEquals(null, currencyAfterStartingIn(Locale("en")))
    }
}
