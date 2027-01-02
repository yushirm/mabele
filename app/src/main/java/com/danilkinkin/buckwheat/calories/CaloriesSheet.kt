package com.danilkinkin.buckwheat.calories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.TextRow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate

const val CALORIES_SHEET = "calories"

@Composable
fun CaloriesSheet(
    caloriesViewModel: CaloriesViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val target by caloriesViewModel.target.observeAsState()
    val logged by caloriesViewModel.lastMonth.observeAsState()
    val removed = stringResource(R.string.calories_removed)
    val undo = stringResource(R.string.remove_spent_undo)

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
        ) {
            Text(
                text = stringResource(R.string.calories),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )

            val all = logged ?: return@Column
            val today = all.on(dayNow())
            val earlier = all.filter { it.date.toLocalDate() < dayNow() }
                .groupBy { it.date.toLocalDate() }
                .entries
                .reversed()

            Text(
                text = target.let {
                    if (it == null) {
                        formatCalories(context, today.total())
                    } else {
                        stringResource(
                            R.string.spent_of,
                            formatCalories(context, today.total()),
                            formatCalories(context, it),
                        )
                    }
                },
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            LazyColumn(Modifier.padding(bottom = LocalWindowInsets.current.calculateBottomPadding())) {
                items(today.reversed(), key = { it.uid }) { entry ->
                    TextRow(
                        text = entry.note.ifEmpty { prettyDate(entry.date, forceHideDate = true) },
                        endCaption = formatCalories(context, entry.value),
                        endContent = {
                            IconButton(
                                onClick = {
                                    caloriesViewModel.remove(entry)
                                    appViewModel.showSnackbar(
                                        message = removed,
                                        actionLabel = undo,
                                        duration = SnackbarDuration.Long,
                                    ) {
                                        if (it == SnackbarResult.ActionPerformed) caloriesViewModel.undoRemove(entry)
                                    }
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = stringResource(R.string.delete),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                        iconInset = false,
                    )
                }
                if (earlier.isNotEmpty()) item("earlier") {
                    Text(
                        text = stringResource(R.string.calories_earlier),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp),
                    )
                }
                items(earlier, key = { it.key.toString() }) { (day, entries) ->
                    TextRow(
                        text = prettyDate(day.toDate(), pattern = "EEE d MMM"),
                        endCaption = formatCalories(context, entries.total()),
                        iconInset = false,
                    )
                }
            }
        }
    }
}
