package com.danilkinkin.buckwheat.home

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.asFlow
import com.danilkinkin.buckwheat.analytics.WHOLE_PERIOD_SHEET
import com.danilkinkin.buckwheat.buy.CAN_I_BUY_SHEET
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.history.FIND_SPENDS_SHEET
import kotlinx.coroutines.flow.first

/** The actions have to match res/xml/shortcuts.xml. */
enum class Shortcut(val action: String) {
    MONEY_IN("io.github.yushirm.mabele.MONEY_IN"),
    FIND("io.github.yushirm.mabele.FIND"),
    DAYS("io.github.yushirm.mabele.DAYS"),
    BUY("io.github.yushirm.mabele.BUY"),
}

fun Intent.shortcut(): Shortcut? = Shortcut.entries.find { it.action == action }

@Composable
fun OpenShortcut(
    appViewModel: AppViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val shortcut by appViewModel.shortcut.observeAsState()

    LaunchedEffect(shortcut) {
        val picked = shortcut ?: return@LaunchedEffect

        // Without a budget the app asks for one first, and all of these need it
        if (spendsViewModel.finishPeriodDate.asFlow().first() != null) when (picked) {
            Shortcut.MONEY_IN -> {
                editorViewModel.resetEditingSpent()
                editorViewModel.isMoneyIn.value = true
            }
            Shortcut.FIND -> appViewModel.openSheet(PathState(FIND_SPENDS_SHEET))
            Shortcut.DAYS -> appViewModel.openSheet(PathState(WHOLE_PERIOD_SHEET))
            Shortcut.BUY -> appViewModel.openSheet(PathState(CAN_I_BUY_SHEET))
        }
        appViewModel.shortcut.value = null
    }
}
