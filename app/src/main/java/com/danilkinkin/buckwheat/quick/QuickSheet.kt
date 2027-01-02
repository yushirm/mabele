package com.danilkinkin.buckwheat.quick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.TextRow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.taglook.of
import com.danilkinkin.buckwheat.util.numberFormat

const val QUICK_SHEET = "quick"

/** What's always above the keypad, and which shop goes with which tag. */
@Composable
fun QuickSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val favourites by spendsViewModel.favourites.observeAsState(emptyList())
    val usual by spendsViewModel.usualSpends.observeAsState(emptyList())
    val shops by spendsViewModel.shopTags.observeAsState(emptyList())
    var isAddingFavourite by remember { mutableStateOf(false) }
    var isAddingShop by remember { mutableStateOf(false) }
    val looks by spendsViewModel.tagLooks.observeAsState(emptyList())
    val removed = stringResource(R.string.taken_off)
    val noIcons = stringResource(R.string.put_on_home_screen_not)
    val undo = stringResource(R.string.remove_spent_undo)

    fun describe(spend: UsualSpend) =
        "${numberFormat(context, spend.value, currency).trim()} ${spend.comment}".trim()

    fun offerUndo(onUndo: () -> Unit) = appViewModel.showSnackbar(removed, undo, SnackbarDuration.Long) {
        if (it == SnackbarResult.ActionPerformed) onUndo()
    }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.quick),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )

            Part(R.string.favourites, R.string.favourites_description, R.string.favourite_add) {
                isAddingFavourite = true
            }
            val suggestions = usual.filter { spend -> favourites.none { it.isSameAs(spend) } }
            if (suggestions.isNotEmpty()) FlowRow(
                modifier = Modifier.padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                suggestions.forEach {
                    SuggestionChip(
                        onClick = { spendsViewModel.addFavourite(it) },
                        label = { Text(stringResource(R.string.favourite_suggestion, describe(it))) },
                    )
                }
            }
            favourites.forEach {
                val look = looks.of(it.comment)?.emoji?.takeIf { emoji -> emoji.isNotEmpty() }

                RemovableRow(
                    text = describe(it),
                    onPutOnHomeScreen = {
                        if (!putOnHomeScreen(context, it, describe(it), look)) appViewModel.showSnackbar(noIcons)
                    },
                ) {
                    spendsViewModel.removeFavourite(it)
                    offerUndo { spendsViewModel.addFavourite(it) }
                }
            }

            Part(R.string.shops, R.string.shops_description, R.string.shop_add) { isAddingShop = true }
            shops.sortedBy { it.text.lowercase() }.forEach {
                RemovableRow(text = it.text, tag = it.tag) {
                    spendsViewModel.removeShopTag(it)
                    offerUndo { spendsViewModel.addShopTag(it) }
                }
            }
        }
    }

    if (isAddingFavourite) TwoFieldsDialog(
        title = R.string.favourite_add,
        first = R.string.bill_amount,
        second = R.string.favourite_tag,
        isAmount = true,
        onSave = { amount, tag ->
            isAddingFavourite = false
            spendsViewModel.addFavourite(UsualSpend(readLimit(amount)!!, tag))
        },
        onClose = { isAddingFavourite = false },
    )
    if (isAddingShop) TwoFieldsDialog(
        title = R.string.shop_add,
        first = R.string.shop_text,
        second = R.string.shop_tag,
        isAmount = false,
        onSave = { text, tag ->
            isAddingShop = false
            spendsViewModel.addShopTag(ShopTag(text, tag))
        },
        onClose = { isAddingShop = false },
    )
}

@Composable
private fun Part(title: Int, description: Int, add: Int, onAdd: () -> Unit) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
    )
    Text(
        text = stringResource(description),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
    )
    Button(onClick = onAdd, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(stringResource(add))
    }
}

@Composable
private fun RemovableRow(text: String, tag: String? = null, onPutOnHomeScreen: (() -> Unit)? = null, onRemove: () -> Unit) = TextRow(
    text = text,
    iconInset = false,
    endCaption = tag,
    endContent = {
        Row {
            if (onPutOnHomeScreen != null) IconButton(onClick = onPutOnHomeScreen) {
                Icon(
                    painter = painterResource(R.drawable.ic_home),
                    contentDescription = stringResource(R.string.put_on_home_screen),
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.delete),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    },
)

@Composable
private fun TwoFieldsDialog(
    title: Int,
    first: Int,
    second: Int,
    isAmount: Boolean,
    onSave: (first: String, second: String) -> Unit,
    onClose: () -> Unit,
) {
    var firstText by remember { mutableStateOf("") }
    var secondText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = firstText,
                    onValueChange = { if (!isAmount || AMOUNT.matches(it)) firstText = it },
                    label = { Text(stringResource(first)) },
                    singleLine = true,
                    keyboardOptions = if (isAmount) KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    else KeyboardOptions.Default,
                )
                OutlinedTextField(
                    value = secondText,
                    onValueChange = { secondText = it },
                    label = { Text(stringResource(second)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = secondText.isNotBlank() &&
                        if (isAmount) readLimit(firstText) != null else firstText.isNotBlank(),
                onClick = { onSave(firstText.trim(), secondText.trim()) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
