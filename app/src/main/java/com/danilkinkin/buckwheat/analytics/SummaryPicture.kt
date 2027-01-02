package com.danilkinkin.buckwheat.analytics

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.CheckedRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.bills.wentOff
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.withoutFullRefunds
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

const val SUMMARY_PICTURE_SHEET = "summaryPicture"

/** More than this doesn't say anything in a picture. */
private const val MOST_TAGS = 5

/** What goes in the picture. A [PictureTag] without a name is everything else. */
data class SummaryInPicture(
    val spent: BigDecimal,
    /** Null without a budget. */
    val budget: BigDecimal?,
    val days: Int,
    val tags: List<PictureTag>,
) {
    /** In whole percents. Null without a budget. */
    val spentPercent get() = budget?.takeIf { it.signum() > 0 }?.let { percent(spent, it) }
}

data class PictureTag(val name: String?, val spent: BigDecimal, val percent: Int)

private fun percent(part: BigDecimal, whole: BigDecimal) =
    (part * BigDecimal(100)).divide(whole, 0, RoundingMode.HALF_EVEN).toInt()

/** [other] is what was spent without a spend, like the bills. */
fun summaryInPicture(
    spends: List<Transaction>,
    other: BigDecimal,
    budget: BigDecimal?,
    start: LocalDate,
    until: LocalDate,
): SummaryInPicture {
    val all = spends.fold(BigDecimal.ZERO) { sum, it -> sum + it.value }
    val byTag = spends.filter { it.comment.isNotBlank() }
        .groupBy { it.comment.trim().lowercase() }
        .map { (_, same) -> same.last().comment.trim() to same.fold(BigDecimal.ZERO) { sum, it -> sum + it.value } }
        .filter { (_, spent) -> spent.signum() > 0 }
        .sortedByDescending { (_, spent) -> spent }
        .take(MOST_TAGS)
    val rest = all - byTag.fold(BigDecimal.ZERO) { sum, (_, spent) -> sum + spent }

    return SummaryInPicture(
        spent = all + other,
        budget = budget,
        days = (ChronoUnit.DAYS.between(start, until) + 1).toInt().coerceAtLeast(1),
        // Only "everything else" says nothing
        tags = if (byTag.isEmpty()) emptyList() else
            byTag.map { (name, spent) -> PictureTag(name, spent, percent(spent, all)) } +
                    listOfNotNull(PictureTag(null, rest, percent(rest, all)).takeIf { rest.signum() > 0 }),
    )
}

/** Shows the picture first, because it may have more in it than someone wants to share. */
@Composable
fun SummaryPictureSheet(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val spends by spendsViewModel.spends.observeAsState(emptyList())
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val budget by spendsViewModel.budget.observeAsState(BigDecimal.ZERO)
    val currency by spendsViewModel.currency.observeAsState()
    val start by spendsViewModel.startPeriodDate.observeAsState()
    val finish by spendsViewModel.finishPeriodDate.observeAsState()
    val actualFinish by spendsViewModel.finishPeriodActualDate.observeAsState()
    val isTracking by spendsViewModel.isJustTracking.observeAsState(false)
    // Percents say enough, and what someone earns is easily shared by accident
    var isWithAmounts by rememberSaveable { mutableStateOf(false) }
    val lastDay = (actualFinish ?: finish)?.toLocalDate()

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.picture),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            if (start != null && lastDay != null && currency != null) {
                val until = minOf(dayNow(), lastDay)
                val summary = summaryInPicture(
                    spends = spends.withoutFullRefunds(),
                    other = setAside.wentOff(until).total(),
                    budget = if (isTracking) null else budget,
                    start = start!!.toLocalDate(),
                    until = until,
                )

                Box(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                ) {
                    Picture(
                        summary = summary,
                        dates = stringResource(
                            R.string.picture_dates,
                            prettyDate(start!!, pattern = "d MMM", simplifyIfToday = false),
                            prettyDate(actualFinish ?: finish!!, pattern = "d MMM", simplifyIfToday = false),
                        ),
                        money = { amount ->
                            if (isWithAmounts) numberFormat(context, amount, currency!!).trim() else null
                        },
                    )
                }
                CheckedRow(
                    checked = isWithAmounts,
                    onValueChange = { isWithAmounts = it },
                    text = stringResource(R.string.picture_amounts),
                )
                Button(
                    onClick = {
                        scope.launch {
                            runCatching {
                                val picture = layer.toImageBitmap().asAndroidBitmap()
                                context.sharePicture(picture, context.getString(R.string.picture))
                            }.onFailure {
                                Toast.makeText(context, R.string.picture_failed, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                ) { Text(stringResource(R.string.picture_share)) }
            }
        }
    }
}

@Composable
private fun Picture(summary: SummaryInPicture, dates: String, money: (BigDecimal) -> String?) = Column(
    modifier = Modifier
        .fillMaxWidth()
        // No round corners, or they'd be black in some apps
        .background(MaterialTheme.colorScheme.primaryContainer)
        .padding(28.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    val spent = money(summary.spent)
    val percent = summary.spentPercent

    Text(dates, style = MaterialTheme.typography.titleMedium, color = color)
    when {
        spent != null -> {
            Text(spent, style = MaterialTheme.typography.displayMedium, color = color)
            Text(
                text = if (summary.budget == null) stringResource(R.string.picture_spent)
                else stringResource(R.string.picture_spent_of, money(summary.budget).orEmpty()),
                style = MaterialTheme.typography.titleMedium,
                color = color,
            )
        }
        percent != null -> {
            Text("$percent%", style = MaterialTheme.typography.displayMedium, color = color)
            Text(stringResource(R.string.picture_of_budget), style = MaterialTheme.typography.titleMedium, color = color)
        }
        else -> Text(stringResource(R.string.picture_where), style = MaterialTheme.typography.headlineMedium, color = color)
    }
    if (percent != null) Line(percent)
    summary.tags.forEach {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text(
                    text = it.name ?: stringResource(R.string.groups_rest),
                    color = color,
                    modifier = Modifier.weight(1f),
                )
                Text(money(it.spent) ?: "${it.percent}%", color = color)
            }
            Line(it.percent)
        }
    }
    Text(
        text = stringResource(R.string.picture_made_with),
        style = MaterialTheme.typography.labelMedium,
        color = color.copy(alpha = 0.7f),
        modifier = Modifier.align(Alignment.End),
    )
}

@Composable
private fun Line(percent: Int) = Box(
    Modifier
        .fillMaxWidth()
        .height(8.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f))
) {
    Box(
        Modifier
            .fillMaxWidth(percent.coerceIn(0, 100) / 100f)
            .fillMaxHeight()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
    )
}

private suspend fun Context.sharePicture(picture: Bitmap, title: String) {
    val file = withContext(Dispatchers.IO) {
        File(cacheDir, "shared").apply { mkdirs() }.resolve("mabele.png").also { file ->
            file.outputStream().use {
                // The one from the screen can't always be read directly
                picture.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)

    startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                // The preview may only look at it with this
                .apply { clipData = ClipData.newRawUri(title, uri) }
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            title,
        )
    )
}
