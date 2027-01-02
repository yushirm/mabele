package com.danilkinkin.buckwheat.wallet

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.errorForReport
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.util.toLocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVPrinter
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.lifecycle.asFlow

fun nameInCSV(type: TransactionType) = when (type) {
    TransactionType.MONEY_IN -> "money in"
    TransactionType.BILL -> "bill"
    else -> "spend"
}

/** The first three columns are the ones Buckwheat had, so older sheets keep working. */
fun writeCSV(out: Appendable, history: List<Transaction>) {
    val printer = CSVPrinter(
        out,
        CSVFormat.Builder.create()
            .setHeader("amount", "comment", "commit_time", "type", "refunded", "note")
            .build(),
    )
    // The same everywhere. 05/01/27 is a day in January or in May, depending on the phone.
    val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

    history.forEach {
        printer.printRecord(
            it.value,
            it.comment,
            it.date.toLocalDateTime().format(dateFormatter),
            nameInCSV(it.type),
            it.refunded,
            it.note,
        )
    }

    printer.flush()
}

@Composable
fun rememberExportCSV(
    appViewModel: AppViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
    pastBudget: PastBudget? = null,
): () -> Unit {
    if (activityResultRegistryOwner === null) return {}

    var createHistoryFileLauncher: ManagedActivityResultLauncher<String, Uri?>? = null

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val startPeriodDate by remember {
        mutableStateOf((pastBudget?.period?.startDate ?: spendsViewModel.startPeriodDate.value)?.toLocalDate())
    }
    val finishPeriodDate by remember {
        mutableStateOf((pastBudget?.endDate ?: spendsViewModel.finishPeriodDate.value)?.let {
            dayNow().coerceAtMost(it.toLocalDate())
        })
    }

    val snackBarExportToCSVSuccess = stringResource(R.string.export_to_csv_success)
    val snackBarExportToCSVFailed = stringResource(R.string.export_to_csv_failed)

    val yearFormatter = DateTimeFormatter.ofPattern("yyyy")

    val from = if (
        yearFormatter.format(startPeriodDate) == yearFormatter.format(finishPeriodDate)
    ) {
        DateTimeFormatter.ofPattern("dd-MM").format(startPeriodDate)
    } else {
        DateTimeFormatter.ofPattern("dd-MM-yyyy").format(startPeriodDate)
    }
    val to = DateTimeFormatter.ofPattern("dd-MM-yyyy").format(finishPeriodDate)


    val fileName = stringResource(R.string.export_to_csv_file_name, from, to)

    CompositionLocalProvider(
        LocalActivityResultRegistryOwner provides activityResultRegistryOwner
    ) {
        createHistoryFileLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri === null) {
                coroutineScope.launch {
                    appViewModel.showSnackbar(snackBarExportToCSVFailed)
                }

                return@rememberLauncherForActivityResult
            }

            coroutineScope.launch {
                // Android may have restarted the app while the file was picked, so this can still be loading
                val history = pastBudget?.history ?: spendsViewModel.history.asFlow().first()
                val isSaved = runCatching {
                    context.contentResolver.openOutputStream(uri)!!.writer().use { writeCSV(it, history) }
                }.isSuccess

                appViewModel.showSnackbar(
                    if (isSaved) snackBarExportToCSVSuccess else snackBarExportToCSVFailed
                )
            }
        }
    }

    return {
        try {
            createHistoryFileLauncher?.launch("$fileName.csv")
        } catch (e: Exception) {
            context.errorForReport = e.stackTraceToString()

            appViewModel.showSnackbar(snackBarExportToCSVFailed)
        }
    }
}
