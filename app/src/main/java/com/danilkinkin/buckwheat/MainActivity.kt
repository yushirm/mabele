package com.danilkinkin.buckwheat

import OverrideLocalize
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.lifecycleScope
import com.danilkinkin.buckwheat.backup.AutoBackup
import com.danilkinkin.buckwheat.base.balloon.BalloonProvider
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.dao.StorageDao
import com.danilkinkin.buckwheat.di.migrateToDataStore
import com.danilkinkin.buckwheat.home.MainScreen
import dagger.hilt.android.AndroidEntryPoint
import com.danilkinkin.buckwheat.home.shortcut
import com.danilkinkin.buckwheat.lock.AppLock
import com.danilkinkin.buckwheat.lock.LockScreen
import com.danilkinkin.buckwheat.reminder.Reminder
import com.danilkinkin.buckwheat.share.sharedText
import com.danilkinkin.buckwheat.share.spendLink
import com.danilkinkin.buckwheat.taglook.LocalTagLooks
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.ui.ThemeMode
import com.danilkinkin.buckwheat.ui.syncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import syncOverrideLocale
import java.util.*
import javax.inject.Inject

val Context.budgetDataStore by preferencesDataStore("budget")
val Context.settingsDataStore by preferencesDataStore("settings")
var Context.appTheme by mutableStateOf(ThemeMode.SYSTEM)
var Context.appLocale: Locale? by mutableStateOf(null)
var Context.systemLocale: Locale? by mutableStateOf(null)
var Context.errorForReport: String? by mutableStateOf(null)

val LocalWindowSize = compositionLocalOf { WindowWidthSizeClass.Compact }

/** Wide and not high: the amount is next to the keypad instead of above it. */
val LocalIsSideways = compositionLocalOf { false }
val LocalWindowInsets = compositionLocalOf { PaddingValues(0.dp) }

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    // Broke tests. Set to true for tests
    private val isDone: MutableState<Boolean> = mutableStateOf(false)
    private val isReady: MutableState<Boolean> = mutableStateOf(false)

    //TODO: Remove after 01.01.2024. Need for migration to DataStore
    @Inject
    lateinit var storageDao: StorageDao

    @Inject
    lateinit var reminder: Reminder

    @Inject
    lateinit var autoBackup: AutoBackup

    @Inject
    lateinit var lock: AppLock

    private val appViewModel: AppViewModel by viewModels()
    private val spendsViewModel: SpendsViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openedWith(intent)
    }

    private fun openedWith(intent: Intent) {
        intent.sharedText()?.let { appViewModel.sharedText.value = it }
        intent.spendLink()?.let { appViewModel.spendLink.value = it }
        intent.shortcut()?.let { appViewModel.shortcut.value = it }
    }

    override fun onStart() {
        super.onStart()
        lock.cameBack()
    }

    override fun onStop() {
        super.onStop()
        lock.left()
        autoBackup.runInBackground()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val context = this.applicationContext
        WindowCompat.setDecorFitsSystemWindows(window, false)
        installSplashScreen().setKeepOnScreenCondition { !isDone.value }
        lifecycleScope.launch {
            context.settingsDataStore.data.first()
        }

        super.onCreate(savedInstanceState)

        // After super.onCreate, because nothing is injected before it.
        // It's here because Android drops alarms when it force stops an app.
        lifecycleScope.launch { reminder.schedule() }

        // Not after a restart, or the same text would be filled in again
        if (savedInstanceState == null) openedWith(intent)

        setContent {
            val localContext = LocalContext.current
            val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current

            LaunchedEffect(Unit) {
                syncTheme(localContext)
                syncOverrideLocale(localContext)
                migrateToDataStore(context, storageDao)
                lock.load()

                // App ready for work
                isReady.value = true
            }

            val sizeClass = calculateWindowSizeClass(this)
            val widthSizeClass = sizeClass.widthSizeClass
            // A phone on its side. A tablet is high enough for everything at once.
            val isSideways = sizeClass.heightSizeClass == WindowHeightSizeClass.Compact &&
                    widthSizeClass != WindowWidthSizeClass.Compact

            val windowInsets = WindowInsets
                .systemBars
                .asPaddingValues()

            CatchAndSendCrashReport()

            // No amounts in the list of recent apps
            val isHidingAmounts by appViewModel.isHidingAmounts.observeAsState(false)
            LaunchedEffect(lock.isOn, isHidingAmounts) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setRecentsScreenshotEnabled(!lock.isOn && !isHidingAmounts)
                }
            }

            val whatWasOpen = rememberSaveableStateHolder()

            if (isReady.value) {
                BuckwheatTheme {
                    OverrideLocalize {
                        BalloonProvider {
                            // Not before everything is ready, because making this one starts looking at the day
                            val tagLooks by spendsViewModel.tagLooks.observeAsState(emptyList())

                            CompositionLocalProvider(
                                LocalWindowSize provides widthSizeClass,
                                LocalIsSideways provides isSideways,
                                LocalWindowInsets provides windowInsets,
                                LocalTagLooks provides tagLooks,
                            ) {
                                // Instead of the app and not over it, because dialogs would be on top
                                if (lock.isLocked) {
                                    LockScreen(onUnlock = lock::unlock)
                                } else {
                                    whatWasOpen.SaveableStateProvider("app") {
                                        MainScreen(activityResultRegistryOwner)
                                    }
                                }

                                LaunchedEffect(Unit) {
                                    // App rendered and splash screen can be hidden
                                    isDone.value = true
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
