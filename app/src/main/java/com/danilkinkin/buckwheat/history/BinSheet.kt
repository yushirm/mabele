package com.danilkinkin.buckwheat.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.util.timeNow

const val BIN_SHEET = "bin"

/** What was deleted in the last 30 days, the newest first. */
@Composable
fun BinSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val bin by spendsViewModel.bin.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.bin),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(if (bin.isEmpty()) R.string.bin_empty else R.string.bin_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            bin.asReversed().forEach { binned ->
                val days = binned.daysLeft(timeNow())

                SpentItem(binned.transaction, currency)
                TextButton(
                    onClick = {
                        spendsViewModel.putBack(binned) { worked ->
                            appViewModel.showSnackbar(
                                context.getString(if (worked) R.string.bin_back else R.string.bin_no_budget)
                            )
                        }
                    },
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    Text(stringResource(R.string.bin_put_back) + ", " + pluralStringResource(R.plurals.bin_days_left, days, days))
                }
            }
        }
    }
}
