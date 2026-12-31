package com.danilkinkin.buckwheat.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.asFlow
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.editor.EditorViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Puts the amount from a shared text on the keypad. It isn't saved until the tick is pressed. */
@Composable
fun FillInSharedText(
    appViewModel: AppViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val text by appViewModel.sharedText.observeAsState()
    val nothingFound = stringResource(R.string.no_amount_in_text)

    LaunchedEffect(text) {
        val shared = text ?: return@LaunchedEffect
        val amount = readAmount(shared)

        if (amount == null) {
            appViewModel.showSnackbar(nothingFound)
        } else {
            // Right after opening, the tags may still be on their way
            val tags = withTimeoutOrNull(1000) { spendsViewModel.tags.asFlow().first() } ?: emptyList()

            editorViewModel.resetEditingSpent()
            editorViewModel.fillIn(UsualSpend(amount, findTag(shared, tags) ?: ""))
        }
        appViewModel.sharedText.value = null
    }
}
