package com.danilkinkin.buckwheat.wallet

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.asFlow
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.WithResultsFrom
import com.danilkinkin.buckwheat.bills.wentOff
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.util.toLocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVPrinter
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The spends, money in and bills that went off of one budget. */
data class BudgetToExport(val start: LocalDate, val currency: String?, val history: List<Transaction>)

/** Every budget in one sheet. The names of the columns are the ones Mabele can read back from a list. */
fun writeEverythingCSV(out: Appendable, budgets: List<BudgetToExport>) {
    val printer = CSVPrinter(
        out,
        CSVFormat.Builder.create()
            .setHeader("budget_start", "date", "amount", "tag", "type", "refunded", "currency", "note")
            .build(),
    )
    val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

    budgets.sortedBy { it.start }.forEach { budget ->
        budget.history.sortedBy { it.date }.forEach {
            printer.printRecord(
                budget.start,
                it.date.toLocalDateTime().format(dateFormatter),
                it.value.toPlainString(),
                it.comment,
                nameInCSV(it.type),
                it.refunded.toPlainString(),
                budget.currency.orEmpty(),
                it.note,
            )
        }
    }

    printer.flush()
}

@Composable
fun ExportEverythingRow(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    if (activityResultRegistryOwner == null) return

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    fun tell(worked: Boolean) = appViewModel.showSnackbar(
        context.getString(if (worked) R.string.export_to_csv_success else R.string.export_to_csv_failed)
    )

    suspend fun save(uri: Uri) {
        val past = spendsViewModel.pastBudgets.asFlow().first().map {
            BudgetToExport(it.period.startDate.toLocalDate(), it.period.currency, it.history + it.bills)
        }
        val waiting = spendsViewModel.parkedBudgets.asFlow().first().map {
            BudgetToExport(
                it.period.startDate.toLocalDate(), it.period.currency, it.history + it.bills.wentOff(dayNow()),
            )
        }
        val current = spendsViewModel.startPeriodDate.asFlow().first()?.let {
            BudgetToExport(
                it.toLocalDate(),
                spendsViewModel.currency.asFlow().first().value,
                spendsViewModel.history.asFlow().first() +
                        spendsViewModel.setAside.asFlow().first().wentOff(dayNow()),
            )
        }

        // "wt" empties the file first, or the end of a longer one would stay
        context.contentResolver.openOutputStream(uri, "wt")!!.writer().use {
            writeEverythingCSV(it, past + waiting + listOfNotNull(current))
        }
    }

    val saver = WithResultsFrom(activityResultRegistryOwner) {
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) coroutineScope.launch { tell(runCatching { save(uri) }.isSuccess) }
        }
    }

    ButtonRow(
        icon = painterResource(R.drawable.ic_file_download),
        text = stringResource(R.string.export_everything),
        description = stringResource(R.string.export_everything_description),
        onClick = {
            runCatching { saver.launch("mabele-${dayNow()}.csv") }.onFailure { tell(worked = false) }
        },
    )
}
