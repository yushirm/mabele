package com.danilkinkin.buckwheat.lock

import android.app.KeyguardManager
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.settingsDataStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AppLockTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = SettingsRepository(context)
    private var now = 0L

    private fun lock() = AppLock(context, settings).also { it.time = { now } }

    private fun phoneHasPin(has: Boolean) =
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(has)

    @Before
    fun setUp() {
        runBlocking { context.settingsDataStore.edit { it.clear() } }
        phoneHasPin(true)
    }

    @Test
    fun isOffAtFirst() = runTest {
        val lock = lock()
        lock.load()
        lock.left()
        now += 100_000
        lock.cameBack()

        assertEquals(false, lock.isLocked)
    }

    @Test
    fun locksWhenOpenedAndAfterAMinuteAway() = runTest {
        lock().turn(true)

        val lock = lock()
        lock.load()
        assertEquals(true, lock.isLocked)
        lock.unlock()

        lock.left()
        now += 59_000
        lock.cameBack()
        assertEquals(false, lock.isLocked)

        lock.left()
        now += 61_000
        lock.cameBack()
        assertEquals(true, lock.isLocked)
    }

    @Test
    fun turningThePhoneDoesNotUnlock() = runTest {
        lock().turn(true)
        val lock = lock()
        lock.load()

        lock.load()

        assertEquals(true, lock.isLocked)
    }

    @Test
    fun neverLocksYouOutOfAPhoneWithoutAPin() = runTest {
        lock().turn(true)
        phoneHasPin(false)
        val lock = lock()

        lock.load()

        assertEquals(true, lock.isOn)
        assertEquals(false, lock.isLocked)
    }
}
