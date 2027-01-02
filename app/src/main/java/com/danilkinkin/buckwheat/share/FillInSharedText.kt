package com.danilkinkin.buckwheat.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.asFlow
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.ai.readSpendList
import com.danilkinkin.buckwheat.ai.rememberListActions
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.quick.tagFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Puts the amount from a shared text on the keypad, or opens a shared list. Nothing is saved without a tap. */
@Composable
fun FillInSharedText(
    appViewModel: AppViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val text by appViewModel.sharedText.observeAsState()
    val listActions = rememberListActions(appViewModel)
    val nothingFound = stringResource(R.string.no_amount_in_text)

    val link by appViewModel.spendLink.observeAsState()

    LaunchedEffect(link) {
        val spend = link ?: return@LaunchedEffect

        editorViewModel.resetEditingSpent()
        editorViewModel.isMoneyIn.value = spend.isMoneyIn
        editorViewModel.fillIn(UsualSpend(spend.amount, spend.tag))
        appViewModel.spendLink.value = null
    }

    LaunchedEffect(text) {
        val shared = text ?: return@LaunchedEffect
        val amount = readAmount(shared)

        if (readSpendList(shared) != null) {
            listActions.check(shared)
        } else if (amount == null) {
            appViewModel.showSnackbar(nothingFound)
        } else {
            // Right after opening, the tags may still be on their way
            val tags = withTimeoutOrNull(1000) { spendsViewModel.tags.asFlow().first() } ?: emptyList()
            val shops = withTimeoutOrNull(1000) { spendsViewModel.shopTags.asFlow().first() } ?: emptyList()

            editorViewModel.resetEditingSpent()
            editorViewModel.fillIn(UsualSpend(amount, shops.tagFor(shared) ?: findTag(shared, tags) ?: ""))
        }
        appViewModel.sharedText.value = null
    }
}
