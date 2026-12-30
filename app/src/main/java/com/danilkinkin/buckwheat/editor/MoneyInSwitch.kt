package com.danilkinkin.buckwheat.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.SpendsViewModel

/** Turns the amount being typed into money in, instead of a spend. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyInSwitch(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val isMoneyIn by editorViewModel.isMoneyIn.observeAsState(false)
    val finishPeriodDate by spendsViewModel.finishPeriodDate.observeAsState()

    // No budget yet, so there's nothing to add the money to
    if (finishPeriodDate == null) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        FilterChip(
            selected = isMoneyIn,
            onClick = { editorViewModel.isMoneyIn.value = !isMoneyIn },
            shape = CircleShape,
            label = { Text(stringResource(R.string.money_in)) },
            leadingIcon = {
                Icon(
                    painter = painterResource(if (isMoneyIn) R.drawable.ic_apply else R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            },
        )
    }
}
