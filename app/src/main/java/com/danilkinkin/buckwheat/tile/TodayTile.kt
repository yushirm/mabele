package com.danilkinkin.buckwheat.tile

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.numberFormat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import javax.inject.Inject

/** What the tile says. [left] is null when the app has to work out the day first. */
fun tileText(
    context: Context,
    left: BigDecimal?,
    currency: ExtendCurrency,
    isHidden: Boolean = false,
    /** What today cost, when there's no budget. */
    tracked: BigDecimal? = null,
): String {
    if (isHidden) return context.getString(R.string.app_name)
    if (tracked != null) {
        return context.getString(R.string.tile_spent_today, numberFormat(context, tracked, currency).trim())
    }
    if (left == null) return context.getString(R.string.tile_open_app)

    val amount = numberFormat(context, left.abs(), currency).trim()

    return context.getString(
        if (left.signum() < 0) R.string.tile_over_today else R.string.tile_left_today,
        amount,
    )
}

/** A Quick Settings tile with what's left for today. Tapping it opens the app. */
@AndroidEntryPoint
class TodayTile : TileService() {
    @Inject
    lateinit var spendsRepository: SpendsRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var showing: Job? = null

    override fun onStartListening() {
        super.onStartListening()

        // Anyone can pull this down on a locked phone
        if (isLocked) {
            show(getString(R.string.app_name), hasMoney = false)
            return
        }

        showing?.cancel()
        showing = scope.launch {
            // Again after every change, because a spend can be logged from a notification in the same panel
            budgetDataStore.data.collect {
                val left = spendsRepository.leftToday()
                val isHidden = settingsRepository.isHidingAmounts().first()

                show(
                    tileText(this@TodayTile, left, spendsRepository.getCurrency().first(), isHidden, spendsRepository.trackedToday()),
                    // Whether it's lit says something too
                    hasMoney = !isHidden && left != null && left.signum() > 0,
                )
            }
        }
    }

    override fun onStopListening() {
        showing?.cancel()
        super.onStopListening()
    }

    private fun show(text: String, hasMoney: Boolean) {
        // Null once the panel is closed
        val tile = qsTile ?: return

        tile.label = text
        tile.state = if (hasMoney) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()

        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(open)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
