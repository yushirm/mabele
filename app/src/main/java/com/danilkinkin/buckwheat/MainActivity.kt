package com.danilkinkin.buckwheat

import OverrideLocalize
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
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
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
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
import com.danilkinkin.buckwheat.data.dao.StorageDao
import com.danilkinkin.buckwheat.di.migrateToDataStore
import com.danilkinkin.buckwheat.home.MainScreen
import dagger.hilt.android.AndroidEntryPoint
import com.danilkinkin.buckwheat.home.shortcut
import com.danilkinkin.buckwheat.lock.AppLock
import com.danilkinkin.buckwheat.lock.LockScreen
import com.danilkinkin.buckwheat.reminder.Reminder
import com.danilkinkin.buckwheat.share.sharedText
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.ui.ThemeMode
import com.danilkinkin.buckwheat.ui.syncTheme
import com.danilkinkin.buckwheat.util.locScreenOrientation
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openedWith(intent)
    }

    private fun openedWith(intent: Intent) {
        intent.sharedText()?.let { appViewModel.sharedText.value = it }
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
        var asked = 0
        fun say(what: String) = android.util.Log.i("MabeleStart", what)
        say("create")
        installSplashScreen().setKeepOnScreenCondition { if (asked++ % 20 == 0) say("asked $asked ${isDone.value}"); !isDone.value }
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
                say("effect")
                syncTheme(localContext)
                say("theme")
                syncOverrideLocale(localContext)
                say("locale")
                migrateToDataStore(context, storageDao)
                say("migrated")
                lock.load()
                say("lock")

                // App ready for work
                isReady.value = true
            }

            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass

            if (widthSizeClass == WindowWidthSizeClass.Compact) {
                locScreenOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
            }

            val windowInsets = WindowInsets
                .systemBars
                .asPaddingValues()

            CatchAndSendCrashReport()

            // No amounts in the list of recent apps
            LaunchedEffect(lock.isOn) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!lock.isOn)
            }

            val whatWasOpen = rememberSaveableStateHolder()

            if (isReady.value) {
                BuckwheatTheme {
                    OverrideLocalize {
                        BalloonProvider {
                            CompositionLocalProvider(
                                LocalWindowSize provides widthSizeClass,
                                LocalWindowInsets provides windowInsets,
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
                                    say("done")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
