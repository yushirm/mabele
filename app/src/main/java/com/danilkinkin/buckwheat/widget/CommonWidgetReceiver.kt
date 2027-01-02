package com.danilkinkin.buckwheat.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.*
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.unit.ColorProvider
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import javax.inject.Inject


@Composable
fun Color.toColorProvider(): ColorProvider {
    return try {
        val constructor = ColorProvider::class.java.getDeclaredConstructor(Color::class.java)
        constructor.isAccessible = true
        constructor.newInstance(this)
    } catch (e: Exception) {
        LocalContentColor.current
    }
}

val LocalContentColor = compositionLocalOf<ColorProvider> { throw Error("No set") }
val LocalAccentColor = compositionLocalOf<ColorProvider> { throw Error("No set") }

abstract class WidgetReceiver : GlanceAppWidgetReceiver() {

    enum class StateBudget {
        NOT_SET,
        END_PERIOD,
        NORMAL,
        NEW_DAILY,
        IS_OVER,

        /** There's no budget, so it shows what today cost. */
        TRACKING,

        /** The app has to work out today first. Showing yesterday's amount would be wrong. */
        NEW_DAY,
    }

    companion object {
        const val UPDATE_ACTION = "updateAction"

        val todayBudgetPreferenceKey = stringPreferencesKey("today-budget-key")
        val currencyPreferenceKey = stringPreferencesKey("currency-key")
        val stateBudgetPreferenceKey = stringPreferencesKey("state-budget-key")
        val hideAmountPreferenceKey = booleanPreferencesKey("hide-amount-key")
        val spentPercentPreferenceKey = floatPreferencesKey("spent-percent-key")

        fun requestUpdateData(context: Context, receiverClass: Class<*>) {
            val intent = Intent(context, receiverClass)
            intent.action = UPDATE_ACTION
            context.sendBroadcast(intent)
        }
    }

    private val job = SupervisorJob()
    val coroutineScope = CoroutineScope(Dispatchers.IO + job)

    @Inject
    lateinit var databaseRepository: SpendsRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)

        observeData(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        if (intent.action == UPDATE_ACTION) {
            observeData(context)
        }
    }

    /** The amount changes when the next day starts. This doesn't wake the phone, it's there when you next look. */
    protected fun updateAtMidnight(context: Context) {
        context.getSystemService(AlarmManager::class.java).set(
            AlarmManager.RTC,
            DayClock.dayEnd.nextDay(LocalDateTime.now()).toDate().time,
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, javaClass).setAction(UPDATE_ACTION),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
    }

    protected open fun observeData(context: Context) {
        coroutineScope.launch {

            val glanceIds = GlanceAppWidgetManager(context).getGlanceIds(glanceAppWidget.javaClass)

            if (glanceIds.isNotEmpty()) updateAtMidnight(context)

            val finishDate = databaseRepository.getFinishPeriodDate().first()
            val actualFinishDate = databaseRepository.getFinishPeriodActualDate().first()
            val spentFromDailyBudget = databaseRepository.getSpentFromDailyBudget().first()
            val dailyBudget = databaseRepository.getDailyBudget().first()
            val currency = databaseRepository.getCurrency().first()
            val isHidden = settingsRepository.isHidingAmounts().first()

            val finishDateReached = finishDate !== null && finishDate.time <= timeNow().time
            val earlyFinishDateReached =
                actualFinishDate !== null && actualFinishDate.time <= timeNow().time

            // The next budget starts when the app is opened
            val startsAgain = finishDateReached && databaseRepository.getRepeat().first() != null

            if (
                !startsAgain
                && (finishDate === null || finishDateReached || earlyFinishDateReached)
            ) {
                glanceIds.forEach { glanceId ->
                    updateAppWidgetState(
                        context = context,
                        definition = PreferencesGlanceStateDefinition,
                        glanceId = glanceId
                    ) { preferences ->
                        preferences.toMutablePreferences()
                            .apply {
                                this[stateBudgetPreferenceKey] =
                                    if (finishDateReached || earlyFinishDateReached) {
                                        StateBudget.END_PERIOD.name
                                    } else {
                                        StateBudget.NOT_SET.name
                                    }
                            }
                    }

                    glanceAppWidget.update(context, glanceId)
                }
            } else if (!databaseRepository.isTodayWorkedOut()) {
                glanceIds.forEach { glanceId ->
                    updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) {
                        it.toMutablePreferences().apply {
                            this[stateBudgetPreferenceKey] = StateBudget.NEW_DAY.name
                        }
                    }

                    glanceAppWidget.update(context, glanceId)
                }
            } else {
                val newBudget = dailyBudget - spentFromDailyBudget

                // Worked out by the app's own sums, so both always say the same
                val newPerDayBudget = databaseRepository.whatBudgetForDay(
                    excludeCurrentDay = true,
                    applyTodaySpends = true,
                )

                val endBudget = newPerDayBudget <= BigDecimal.ZERO

                val percent =
                    if (dailyBudget > BigDecimal.ZERO) (dailyBudget - spentFromDailyBudget).divide(
                        dailyBudget,
                        5,
                        RoundingMode.HALF_EVEN
                    ) else BigDecimal.ZERO

                val isTracking = databaseRepository.isJustTracking().first()
                val finalBudgetValue = if (isTracking) {
                    spentFromDailyBudget
                } else if (newBudget >= BigDecimal.ZERO) {
                    newBudget
                } else {
                    newPerDayBudget.coerceAtLeast(BigDecimal.ZERO)
                }

                glanceIds.forEach { glanceId ->
                    updateAppWidgetState(
                        context = context,
                        definition = PreferencesGlanceStateDefinition,
                        glanceId = glanceId
                    ) { preferences ->
                        preferences.toMutablePreferences()
                            .apply {
                                this[todayBudgetPreferenceKey] = finalBudgetValue.toString()
                                this[hideAmountPreferenceKey] = isHidden
                                this[currencyPreferenceKey] = currency.value.toString()
                                this[stateBudgetPreferenceKey] =
                                    if (isTracking) {
                                        StateBudget.TRACKING.name
                                    } else if (newBudget >= BigDecimal.ZERO) {
                                        StateBudget.NORMAL.name
                                    } else if (endBudget) {
                                        StateBudget.IS_OVER.name
                                    } else {
                                        StateBudget.NEW_DAILY.name
                                    }
                                this[spentPercentPreferenceKey] = if (isTracking) 1f else percent.toFloat()
                            }
                    }

                    glanceAppWidget.update(context, glanceId)
                }
            }

        }
    }
}
