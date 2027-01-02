package com.danilkinkin.buckwheat.calories

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import java.math.BigDecimal

val CALORIES_UNIT = ExtendCurrency(value = "kcal", type = ExtendCurrency.Type.CUSTOM)

fun formatCalories(context: Context, value: Int) =
    numberFormat(context, value.toBigDecimal(), CALORIES_UNIT).trim()

/** What's left for today, with what's being typed taken off. It takes the place of the money left. */
@Composable
fun RowScope.CaloriesPill(
    caloriesViewModel: CaloriesViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val target by caloriesViewModel.target.observeAsState()
    val logged by caloriesViewModel.lastMonth.observeAsState()
    // Both change with every key, and redraw this
    val typed by editorViewModel.rawSpentValue.observeAsState("")
    val addends by editorViewModel.addends.observeAsState(emptyList())

    Card(
        modifier = Modifier
            .weight(1f)
            .height(50.dp),
        shape = CircleShape,
        onClick = { appViewModel.openSheet(PathState(CALORIES_SHEET)) },
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Half loaded would be a wrong number
            val target = target ?: return@Row
            val logged = logged ?: return@Row
            val amount = addends.fold(typed.toBigDecimalOrNull() ?: BigDecimal.ZERO) { sum, it -> sum + it }
            val left = target.toBigDecimal() - logged.on(dayNow()).total().toBigDecimal() - amount

            Text(
                text = stringResource(if (left.signum() < 0) R.string.calories_over else R.string.rest_budget_for_today),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = numberFormat(context, left.abs(), CALORIES_UNIT, maximumFractionDigits = 0).trim(),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
            )
        }
    }
}
