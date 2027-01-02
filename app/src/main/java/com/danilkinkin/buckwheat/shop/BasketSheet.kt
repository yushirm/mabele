package com.danilkinkin.buckwheat.shop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.TextRow
import com.danilkinkin.buckwheat.buy.AnswerCard
import com.danilkinkin.buckwheat.buy.canIBuy
import com.danilkinkin.buckwheat.buy.moneyNow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import java.math.BigDecimal

const val BASKET_SHEET = "basket"

/** Adds up what's in the basket before paying, and says what that leaves. */
@Composable
fun BasketSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val items by appViewModel.basket.observeAsState(emptyList())
    val toBuy by spendsViewModel.shoppingList.observeAsState(emptyList())
    val prices by spendsViewModel.prices.observeAsState(emptyList())
    val now = spendsViewModel.moneyNow()
    var priceText by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val price = readLimit(priceText)
    val emptied = stringResource(R.string.basket_emptied)
    val undo = stringResource(R.string.remove_spent_undo)

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

    fun add() {
        // Made here, because the fields are empty by the time it's saved
        val item = BasketItem(name.trim(), price ?: return)

        appViewModel.changeBasket { it.with(item) }
        spendsViewModel.changeShoppingList { it.withoutThing(item.name) }
        priceText = ""
        name = ""
    }

    fun putOnList() {
        val thing = name.trim()

        spendsViewModel.changeShoppingList { it.withThing(thing) }
        name = ""
    }

    fun empty() {
        val before = items

        appViewModel.changeBasket { emptyList() }
        appViewModel.showSnackbar(emptied, undo, SnackbarDuration.Long) {
            if (it == SnackbarResult.ActionPerformed) appViewModel.changeBasket { before }
        }
    }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.basket),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Row(
                modifier = Modifier.padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { if (AMOUNT.matches(it)) priceText = it },
                    label = { Text(stringResource(R.string.basket_price)) },
                    singleLine = true,
                    // The next price straight after this one, without closing the keyboard
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (price != null) add() }),
                    modifier = Modifier.weight(1f),
                )
                Button(enabled = price != null, onClick = ::add) { Text(stringResource(R.string.basket_add)) }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.basket_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            )
            prices.of(name)?.let { known ->
                Text(
                    text = stringResource(
                        R.string.last_time,
                        money(known.price),
                        prettyDate(known.date.toDate(), pattern = "d MMM", simplifyIfToday = false),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            if (name.isNotBlank() && price == null) TextButton(
                onClick = ::putOnList,
                modifier = Modifier.padding(horizontal = 12.dp),
            ) { Text(stringResource(R.string.to_buy_add)) }
            if (items.isEmpty()) Text(
                text = stringResource(R.string.basket_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            items.forEachIndexed { index, item ->
                ItemRow(item, prices.of(item.name)?.price, ::money) { count -> appViewModel.changeBasket { it.withCount(index, count) } }
            }
            if (items.isNotEmpty()) {
                val count = items.sumOf { it.count }

                Text(
                    text = pluralStringResource(R.plurals.basket_total, count, count, money(items.total())),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                if (now != null) AnswerCard(now.canIBuy(items.total()), now, ::money)
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = {
                        editorViewModel.resetEditingSpent()
                        editorViewModel.fillIn(UsualSpend(items.total(), ""))
                        spendsViewModel.rememberPrices(items)
                        empty()
                        appViewModel.closeSheet(BASKET_SHEET)
                        appViewModel.closeSheet(WALLET_SHEET)
                    }) { Text(stringResource(R.string.can_i_buy_log)) }
                    FilledTonalButton(onClick = ::empty) { Text(stringResource(R.string.basket_empty)) }
                }
            }
            if (toBuy.isNotEmpty()) Text(
                text = stringResource(R.string.to_buy),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            )
            toBuy.forEach { thing ->
                val known = prices.of(thing)

                ButtonRow(
                    text = thing,
                    description = stringResource(R.string.to_buy_tap),
                    iconInset = false,
                    endCaption = known?.let { money(it.price) },
                    endContent = {
                        IconButton(onClick = { spendsViewModel.changeShoppingList { it.withoutThing(thing) } }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.to_buy_remove, thing),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = {
                        // The price is probably the same, and easy to change when it isn't
                        name = thing
                        priceText = known?.price?.stripTrailingZeros()?.toPlainString().orEmpty()
                    },
                )
            }
            ButtonRow(
                icon = painterResource(R.drawable.ic_choice),
                text = stringResource(R.string.cheaper),
                description = stringResource(R.string.cheaper_description),
                onClick = { appViewModel.openSheet(PathState(CHEAPER_SHEET)) },
            )
        }
    }
}

@Composable
private fun ItemRow(
    item: BasketItem,
    lastPrice: BigDecimal?,
    money: (BigDecimal) -> String,
    onCount: (Int) -> Unit,
) {
    val more = lastPrice?.let { item.price - it } ?: BigDecimal.ZERO
    val name = item.name.ifEmpty { stringResource(R.string.basket_item) }

    TextRow(
        text = name,
        description = stringResource(R.string.basket_times, item.count, money(item.price)) + when (more.signum()) {
            0 -> ""
            1 -> "\n" + stringResource(R.string.basket_dearer, money(more))
            else -> "\n" + stringResource(R.string.basket_cheaper, money(more.abs()))
        },
        iconInset = false,
        endCaption = money(item.total),
        endContent = {
            CountButton("−", stringResource(R.string.basket_less, name)) { onCount(item.count - 1) }
            CountButton("+", stringResource(R.string.basket_more, name)) { onCount(item.count + 1) }
        },
    )
}

@Composable
private fun CountButton(sign: String, label: String, onClick: () -> Unit) = IconButton(onClick) {
    Text(
        text = sign,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
    )
}

const val CHEAPER_SHEET = "cheaper"

/** Two packs next to each other. */
@Composable
fun CheaperSheet(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    var firstPrice by rememberSaveable { mutableStateOf("") }
    var firstSize by rememberSaveable { mutableStateOf("") }
    var secondPrice by rememberSaveable { mutableStateOf("") }
    var secondSize by rememberSaveable { mutableStateOf("") }

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()
    fun pack(price: String, size: String): Pack? =
        Pack(readLimit(price) ?: return null, readLimit(size) ?: return null)

    val first = pack(firstPrice, firstSize)
    val second = pack(secondPrice, secondSize)

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.cheaper),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(R.string.cheaper_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            PackFields(R.string.cheaper_first, firstPrice, firstSize, { firstPrice = it }, { firstSize = it })
            PackFields(R.string.cheaper_second, secondPrice, secondSize, { secondPrice = it }, { secondSize = it })

            if (first != null && second != null) {
                val result = compare(first, second)

                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = when (result.cheapest) {
                                0 -> stringResource(R.string.cheaper_first_wins, result.percentLess)
                                1 -> stringResource(R.string.cheaper_second_wins, result.percentLess)
                                else -> stringResource(R.string.cheaper_same)
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        listOf(R.string.cheaper_first, R.string.cheaper_second).forEachIndexed { index, name ->
                            Text(
                                text = stringResource(
                                    if (result.per == 1) R.string.cheaper_per_one else R.string.cheaper_per_hundred,
                                    stringResource(name),
                                    money(result.prices[index]),
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackFields(
    name: Int,
    price: String,
    size: String,
    onPrice: (String) -> Unit,
    onSize: (String) -> Unit,
) {
    Text(
        text = stringResource(name),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
    )
    Row(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            Triple(R.string.basket_price, price, onPrice),
            Triple(R.string.cheaper_size, size, onSize),
        ).forEach { (label, value, onChange) ->
            OutlinedTextField(
                value = value,
                onValueChange = { if (AMOUNT.matches(it)) onChange(it) },
                label = { Text(stringResource(label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
