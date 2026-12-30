package com.danilkinkin.buckwheat.wallet

import android.content.Context
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h733dp-xhdpi")
class WalletKeyboardTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val keyboardHeight = 270.dp

    @Test
    fun applyCanBeScrolledAboveTheKeyboard() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
            .allowMainThreadQueries()
            .build()
            .transactionDao()
        val appViewModel = AppViewModel(SavedStateHandle(), SettingsRepository(context))
        val spendsViewModel = SpendsViewModel(
            SavedStateHandle(),
            SpendsRepository(context, dao, GetCurrentDateUseCase()),
        )
        spendsViewModel.budget.await()
        spendsViewModel.currency.await()
        spendsViewModel.spends.await()
        spendsViewModel.topUps.await()

        compose.runOnUiThread {
            WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false)
        }
        var keyboardSeen = 0
        compose.setContent {
            keyboardSeen = WindowInsets.ime.getBottom(LocalDensity.current)

            BuckwheatTheme {
                Wallet(
                    forceChange = true,
                    appViewModel = appViewModel,
                    spendsViewModel = spendsViewModel,
                )
            }
        }
        openKeyboard()
        compose.waitForIdle()

        // Otherwise the test below would check nothing
        assertEquals(with(compose.density) { keyboardHeight.roundToPx() }, keyboardSeen)

        val apply = compose.onNodeWithText("Apply")
        apply.performScrollTo()

        val keyboardTop = compose.onRoot().getUnclippedBoundsInRoot().bottom - keyboardHeight
        val applyBottom = apply.getUnclippedBoundsInRoot().bottom
        assertTrue("Apply ends at $applyBottom, keyboard starts at $keyboardTop", applyBottom <= keyboardTop)
    }

    /** Every inset update from now on says the keyboard is open. */
    private fun openKeyboard() = compose.runOnUiThread {
        val content = compose.activity.findViewById<ViewGroup>(android.R.id.content)
        val height = with(compose.density) { keyboardHeight.roundToPx() }
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
            .setVisible(WindowInsetsCompat.Type.ime(), true)
            .build()

        ViewCompat.setOnApplyWindowInsetsListener(content) { _, _ -> insets }
        ViewCompat.requestApplyInsets(content)
    }
}
