package com.danilkinkin.buckwheat.widget.comingUp

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.lock.HIDDEN_AMOUNT
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.widget.WidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

/** Far enough to see every monthly bill once. */
private const val DAYS_AHEAD = 31L

@AndroidEntryPoint
class ComingUpWidgetReceiver : WidgetReceiver() {
    override val glanceAppWidget = ComingUpWidget()

    override fun observeData(context: Context) {
        coroutineScope.launch {
            val ids = GlanceAppWidgetManager(context).getGlanceIds(ComingUpWidget::class.java)
            if (ids.isEmpty()) return@launch

            updateAtMidnight(context)

            val today = dayNow()
            val currency = databaseRepository.getCurrency().first()
            val isHidden = settingsRepository.isHidingAmounts().first()
            val format = DateTimeFormatter.ofPattern("d MMM", context.resources.configuration.locales[0])
            val lines = comingUp(
                bills = databaseRepository.billsBetween(today, today.plusDays(DAYS_AHEAD)),
                goals = databaseRepository.goalsNow(),
                day = {
                    when (it) {
                        today -> context.getString(R.string.today)
                        today.plusDays(1) -> context.getString(R.string.tomorrow)
                        else -> it.format(format)
                    }
                },
                money = { if (isHidden) HIDDEN_AMOUNT else numberFormat(context, it, currency).trim() },
            )

            ids.forEach { id ->
                updateAppWidgetState(context, id) {
                    it.remove(comingUpLinesKey)
                    writeLines(lines)?.let { text -> it[comingUpLinesKey] = text }
                }
                glanceAppWidget.update(context, id)
            }
        }
    }
}
