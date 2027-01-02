package com.danilkinkin.buckwheat.editor.toolbar.restBudgetPill

import android.content.Context
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.numberFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

enum class DaileBudgetState {
    NOT_SET,
    OVERDRAFT,
    BUDGET_END,
    NORMAL,

    /** There's no budget, so it shows what today cost. */
    TRACKING,
}

@HiltViewModel
class RestBudgetPillViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val spendsRepository: SpendsRepository,
) : ViewModel() {
    var state = MutableLiveData(DaileBudgetState.NOT_SET)
        private set
    var percentWithNewSpent = MutableLiveData(1f)
        private set
    var percentWithoutNewSpent = MutableLiveData(1f)
        private set
    var todayBudget = MutableLiveData("")
        private set
    var newDailyBudget = MutableLiveData("")
        private set

    private var calculation: Job? = null

    /**
     * Shows what today looks like once [amount] is saved: as a spend today, as money in, or as a
     * spend on an [isOtherDay]. Like money in, that one is shared by all the days left.
     */
    fun calculateValues(
        context: Context,
        amount: BigDecimal,
        isMoneyIn: Boolean,
        isOtherDay: Boolean = false,
    ) {
        val ths = this
        val currentSpent = if (isMoneyIn || isOtherDay) BigDecimal.ZERO else amount
        val shared = when {
            isMoneyIn -> amount
            isOtherDay -> amount.negate()
            else -> BigDecimal.ZERO
        }

        // Only the newest amount counts. An older one finishing last would leave a wrong number on screen.
        calculation?.cancel()
        calculation = viewModelScope.launch {
            val budget = spendsRepository.getBudget().first()
            val spentFromDailyBudget = spendsRepository.getSpentFromDailyBudget().first()
            val dailyBudget =
                spendsRepository.getDailyBudget().first() + spendsRepository.shareForToday(shared)
            val currency = spendsRepository.getCurrency().first()

            if (spendsRepository.getFinishPeriodDate().first() == null) {
                ths.state.value = DaileBudgetState.NOT_SET
                return@launch
            }

            if (spendsRepository.isJustTracking().first()) {
                ths.state.value = DaileBudgetState.TRACKING
                ths.percentWithNewSpent.value = 1f
                ths.percentWithoutNewSpent.value = 1f
                ths.newDailyBudget.value = ""
                ths.todayBudget.value = numberFormat(
                    context, spentFromDailyBudget + currentSpent, currency = currency, trimDecimalPlaces = true,
                )

                return@launch
            }

            if (dailyBudget <= BigDecimal.ZERO) {
                ths.state.value = DaileBudgetState.BUDGET_END
                ths.percentWithNewSpent.value = 0f
                ths.percentWithoutNewSpent.value = 0f
                ths.newDailyBudget.value = ""
                ths.todayBudget.value = ""

                return@launch
            }

            val restFromDayBudget = dailyBudget - spentFromDailyBudget - currentSpent
            val newDailyBudget = spendsRepository.whatBudgetForDay(
                excludeCurrentDay = true,
                applyTodaySpends = true,
                notCommittedSpent = currentSpent - shared,
            )

            val isOverdraft = restFromDayBudget < BigDecimal.ZERO
            val isBudgetEnd = newDailyBudget <= BigDecimal.ZERO


            val percentWithNewSpent = restFromDayBudget
                .divide(dailyBudget, 2, RoundingMode.HALF_EVEN)
                .coerceAtLeast(BigDecimal.ZERO)

            val percentWithoutNewSpent = (restFromDayBudget + currentSpent)
                .divide(dailyBudget, 2, RoundingMode.HALF_EVEN)
                .coerceAtLeast(BigDecimal.ZERO)

            val formattedBudgetTodayValue = numberFormat(
                context,
                restFromDayBudget.coerceAtLeast(BigDecimal.ZERO),
                currency = currency,
                trimDecimalPlaces = true,
            )

            val formattedBudgetNewDailyValue = numberFormat(
                context,
                newDailyBudget
                    .setScale(0, RoundingMode.HALF_EVEN)
                    .coerceAtLeast(BigDecimal.ZERO),
                currency = currency,
                trimDecimalPlaces = true,
            )

            ths.state.value = when {
                isBudgetEnd -> DaileBudgetState.BUDGET_END
                isOverdraft -> DaileBudgetState.OVERDRAFT
                else -> DaileBudgetState.NORMAL
            }
            ths.percentWithNewSpent.value = percentWithNewSpent.toFloat()
            ths.percentWithoutNewSpent.value = percentWithoutNewSpent.toFloat()
            ths.newDailyBudget.value = formattedBudgetNewDailyValue
            ths.todayBudget.value = formattedBudgetTodayValue
        }
    }
}