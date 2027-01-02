package com.danilkinkin.buckwheat.widget.square

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.lock.HIDDEN_AMOUNT
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.widget.WidgetReceiver
import com.danilkinkin.buckwheat.widget.WidgetReceiver.StateBudget
import java.math.BigDecimal

/** What's above the amount, and the amount. Without one, it's only a line that says what to do. */
fun squareLines(context: Context, state: StateBudget, amount: BigDecimal, currency: String?, isHidden: Boolean): Pair<String, String?> {
    val shown = if (isHidden) HIDDEN_AMOUNT else numberFormat(context, amount, ExtendCurrency.getInstance(currency)).trim()

    return when (state) {
        StateBudget.NORMAL -> context.getString(R.string.rest_budget_for_today) to shown
        StateBudget.TRACKING -> context.getString(R.string.spent_today) to shown
        StateBudget.NEW_DAILY -> context.getString(R.string.new_daily_budget_short) to shown
        StateBudget.IS_OVER -> context.getString(R.string.budget_end) to null
        StateBudget.NEW_DAY -> context.getString(R.string.new_day) to null
        StateBudget.NOT_SET -> context.getString(R.string.budget_not_set) to null
        StateBudget.END_PERIOD -> context.getString(R.string.finish_period_title) to null
    }
}

/** The bigger the amount, the smaller it's written, so it always fits next to nothing else. */
fun squareFont(text: String, isWide: Boolean): TextUnit = when {
    text.length <= 4 -> 36
    text.length <= 6 -> 28
    text.length <= 8 -> 21
    else -> 16
}.let { if (isWide) it * 5 / 4 else it }.sp

/** Two by two, with only today in it. */
class SquareWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme { Content() } }
    }

    @Composable
    private fun Content() {
        val context = LocalContext.current
        val prefs = currentState<Preferences>()
        val (title, amount) = squareLines(
            context = context,
            state = StateBudget.valueOf(prefs[WidgetReceiver.stateBudgetPreferenceKey] ?: StateBudget.NOT_SET.name),
            amount = BigDecimal(prefs[WidgetReceiver.todayBudgetPreferenceKey] ?: "0"),
            currency = prefs[WidgetReceiver.currencyPreferenceKey],
            isHidden = prefs[WidgetReceiver.hideAmountPreferenceKey] ?: false,
        )

        Column(
            GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .cornerRadius(28.dp)
                .background(GlanceTheme.colors.primaryContainer)
                .clickable(actionStartActivity(Intent(context, MainActivity::class.java)))
                .padding(16.dp)
        ) {
            Text(
                text = title,
                maxLines = if (amount == null) 3 else 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = if (amount == null) 16.sp else 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            if (amount != null) Text(
                text = amount,
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = squareFont(amount, isWide = LocalSize.current == WIDE),
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(GlanceModifier.defaultWeight())
            Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                Image(
                    provider = ImageProvider(R.drawable.ic_add),
                    contentDescription = context.getString(R.string.add_spent),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
                    modifier = GlanceModifier.size(24.dp),
                )
            }
        }
    }

    private companion object {
        val SMALL = DpSize(100.dp, 100.dp)
        val WIDE = DpSize(160.dp, 100.dp)
    }
}
