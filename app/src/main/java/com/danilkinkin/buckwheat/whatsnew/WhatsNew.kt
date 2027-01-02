package com.danilkinkin.buckwheat.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.BuildConfig
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel

const val WHATS_NEW_SHEET = "whatsNew"

/** What one version brought, in words for who uses it. */
data class News(val versionCode: Int, val version: String, @StringRes val points: List<Int>)

/** The newest first. Only what's worth telling: who wants everything has the releases on GitHub. */
val NEWS = listOf(
    News(77, "0.60", listOf(R.string.news_60_bills)),
    News(75, "0.59", listOf(R.string.news_59_square, R.string.news_59_sideways)),
    News(74, "0.58", listOf(R.string.news_58_summary, R.string.news_58_tags, R.string.news_58_icons)),
    News(73, "0.57", listOf(R.string.news_57_what_if, R.string.news_57_parts, R.string.news_57_ask)),
    News(72, "0.56", listOf(R.string.news_56_calendar, R.string.news_56_bars)),
    News(71, "0.55", listOf(R.string.news_55_day_end, R.string.news_55_two_phones)),
    News(70, "0.54", listOf(R.string.news_54_payday, R.string.news_54_groups, R.string.news_54_picture)),
    News(69, "0.53", listOf(R.string.news_53_bin, R.string.news_53_password)),
    News(68, "0.52", listOf(R.string.news_52_week, R.string.news_52_list)),
    News(67, "0.51", listOf(R.string.news_51_lasts, R.string.news_51_pay_off)),
    News(66, "0.50", listOf(R.string.news_50_menu, R.string.news_50_budgets)),
)

/**
 * Whether there's something to tell. [seen] is null for who never heard from this before: someone with a
 * budget had an older version, and someone without one is new, and then everything is.
 */
fun hasNews(seen: Int?, hasBudget: Boolean, now: Int): Boolean =
    if (seen == null) hasBudget else NEWS.any { it.versionCode in (seen + 1)..now }

/** Says it once after an update, and doesn't get in the way. */
@Composable
fun WhatsNewMessage(appViewModel: AppViewModel, spendsViewModel: SpendsViewModel) {
    val context = LocalContext.current
    // Null while it's loading
    val seen by appViewModel.seenNews.observeAsState()

    LaunchedEffect(seen) {
        val version = seen ?: return@LaunchedEffect
        if (version.code == BuildConfig.VERSION_CODE) return@LaunchedEffect

        // Without a budget the start date is today and not null, so it has to be this one
        val isNews = hasNews(version.code, spendsViewModel.finishPeriodDate.value != null, BuildConfig.VERSION_CODE)
        appViewModel.newsSeen()

        if (isNews) appViewModel.showSnackbar(
            message = context.getString(R.string.whats_new_message),
            actionLabel = context.getString(R.string.whats_new_show),
            duration = SnackbarDuration.Long,
        ) {
            if (it == SnackbarResult.ActionPerformed) appViewModel.openSheet(PathState(WHATS_NEW_SHEET))
        }
    }
}

@Composable
fun WhatsNewSheet() = Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.whats_new),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 12.dp),
        )
        NEWS.forEach { news ->
            Text(
                text = news.version,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            news.points.forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyLarge) }
        }
    }
}
