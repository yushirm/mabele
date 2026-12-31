package com.danilkinkin.buckwheat.lock

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.danilkinkin.buckwheat.di.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Long enough to copy an amount from another app, or to pick a file for a backup. */
private const val AWAY_FOR = 60_000L

/** Keeps the app behind the phone's own fingerprint or PIN. There's no separate password to forget. */
@Singleton
class AppLock @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {
    var isOn by mutableStateOf(false)
        private set
    var isLocked by mutableStateOf(false)
        private set

    private var isLoaded = false
    private var leftAt: Long? = null

    // Replaced in tests
    internal var time: () -> Long = SystemClock::elapsedRealtime

    /** Without a PIN on the phone nothing could open the app again, so then it doesn't lock. */
    fun canLock(): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    /** Before anything is shown. */
    suspend fun load() {
        if (isLoaded) return

        isOn = settingsRepository.isAppLockOn().first()
        isLocked = isOn && canLock()
        isLoaded = true
    }

    fun left() {
        leftAt = time()
    }

    fun cameBack() {
        val wasAway = leftAt?.let { time() - it > AWAY_FOR } ?: false

        if (isOn && wasAway && canLock()) isLocked = true
    }

    fun unlock() {
        isLocked = false
        leftAt = null
    }

    suspend fun turn(on: Boolean) {
        settingsRepository.setAppLock(on)
        isOn = on
    }
}
