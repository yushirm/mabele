package com.danilkinkin.buckwheat.base

import androidx.activity.ComponentActivity
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalMaterialApi::class)
@RunWith(RobolectricTestRunner::class)
class BottomSheetRestoreTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun openSheetKeepsItsArgsAfterRotation() {
        val appViewModel = AppViewModel(
            SavedStateHandle(),
            SettingsRepository(ApplicationProvider.getApplicationContext()),
        )
        val drawnWithoutArgs = mutableListOf<Boolean>()
        val restoration = StateRestorationTester(compose)

        restoration.setContent {
            BuckwheatTheme {
                BottomSheetWrapper(name = "sheet", appViewModel = appViewModel) { state ->
                    val text = state.args["text"] as String?
                    drawnWithoutArgs.add(text === null)
                    Text(text ?: "")
                }
            }
        }
        compose.runOnUiThread {
            appViewModel.openSheet(PathState("sheet", mapOf("text" to "March budget")))
        }
        compose.onNodeWithText("March budget").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("March budget").assertIsDisplayed()
        assertFalse("Content was drawn without its args", drawnWithoutArgs.any { it })
    }
}
