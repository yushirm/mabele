package com.danilkinkin.buckwheat.data

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.BuildConfig
import com.danilkinkin.buckwheat.analytics.PickedCard
import com.danilkinkin.buckwheat.base.balloon.BalloonController
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.TUTORS
import com.danilkinkin.buckwheat.effects.ConfettiController
import com.danilkinkin.buckwheat.home.Shortcut
import com.danilkinkin.buckwheat.share.SpendLink
import com.danilkinkin.buckwheat.shop.BasketItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject
import java.math.BigDecimal

data class SystemBarState (
    val statusBarColor: Color,
    val statusBarDarkIcons: Boolean,
    val navigationBarDarkIcons: Boolean,
    val navigationBarColor: Color,
)

data class PathState (
    val name: String,
    val args: Map<String, Any?> = emptyMap(),
    val callback: (result: Map<String, Any?>) -> Unit = {},
)

@HiltViewModel
class AppViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    var _snackbarHostState = SnackbarHostState()
        private set
    fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        duration: SnackbarDuration =
            if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Indefinite,
        snackbarResult: (SnackbarResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            _snackbarHostState.currentSnackbarData?.dismiss()

            val result = _snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = duration,
            )

            snackbarResult(result)
        }
    }

    var confettiController = ConfettiController()
        private set


    var balloonController = BalloonController()
        private set

    var topSheetDown: MutableState<Boolean> = mutableStateOf(false)

    var lockSwipeable: MutableState<Boolean> = mutableStateOf(false)

    var lockDraggable: MutableState<Boolean> = mutableStateOf(false)

    var showSystemKeyboard: MutableState<Boolean> = mutableStateOf(false)

    var statusBarStack: MutableList<() -> SystemBarState> = emptyList<() -> SystemBarState>().toMutableList()

    var sheetStates: MutableLiveData<Map<String, PathState>> = MutableLiveData(emptyMap())

    var isDebug = settingsRepository.isDebug().asLiveData()

    var showSpentCardByDefault = settingsRepository.isShowSpentCardByDefault().asLiveData()

    fun getTutorialStage(name: TUTORS) = settingsRepository.getTutorialStage(name).asLiveData()

    fun setShowSpentCardByDefault(showByDefault: Boolean) {
        viewModelScope.launch {
            settingsRepository.switchShowSpentCardByDefault(showByDefault)
        }
    }

    fun setIsDebug(debug: Boolean) {
        viewModelScope.launch {
            settingsRepository.switchDebug(debug)
        }
    }

    /** Text shared from another app, until the keypad has taken the amount from it. */
    val sharedText = MutableLiveData<String?>(null)

    /** From a mabele:// link, until it's on the keypad. */
    val spendLink = MutableLiveData<SpendLink?>(null)

    val exchangeRate = settingsRepository.getExchangeRate().asLiveData()

    fun setExchangeRate(rate: String) {
        viewModelScope.launch { settingsRepository.setExchangeRate(rate) }
    }

    val isHidingAmounts = settingsRepository.isHidingAmounts().asLiveData()

    fun setHidingAmounts(on: Boolean, onSaved: () -> Unit) {
        viewModelScope.launch {
            settingsRepository.setHidingAmounts(on)
            onSaved()
        }
    }

    val isBillsOnTheDay = settingsRepository.isBillsOnTheDay().asLiveData()

    fun setBillsOnTheDay(on: Boolean) {
        viewModelScope.launch { settingsRepository.setBillsOnTheDay(on) }
    }

    val basket = settingsRepository.getBasket().asLiveData()

    fun changeBasket(change: (List<BasketItem>) -> List<BasketItem>) {
        viewModelScope.launch { settingsRepository.changeBasket(change) }
    }

    val hourlyPay = settingsRepository.getHourlyPay().asLiveData()

    val seenNews = settingsRepository.getSeenNews().asLiveData()

    fun newsSeen() {
        viewModelScope.launch { settingsRepository.setSeenNews(BuildConfig.VERSION_CODE) }
    }

    val summaryCards = settingsRepository.getSummaryCards().asLiveData()

    fun setSummaryCards(cards: List<PickedCard>) {
        viewModelScope.launch { settingsRepository.setSummaryCards(cards) }
    }

    val askFirst = settingsRepository.getAskFirst().asLiveData()

    fun setAskFirst(amount: BigDecimal?) {
        viewModelScope.launch { settingsRepository.setAskFirst(amount) }
    }

    fun setHourlyPay(pay: BigDecimal?) {
        viewModelScope.launch { settingsRepository.setHourlyPay(pay) }
    }

    /** Picked by pressing long on the app's icon. */
    val shortcut = MutableLiveData<Shortcut?>(null)

    fun openSheet(state: PathState) {
        sheetStates.value = sheetStates.value!!.plus(Pair(state.name, state))
    }

    fun closeSheet(name: String) {
        sheetStates.value = sheetStates.value!!.minus(name)
    }

    fun passTutorial(name: TUTORS) {
        viewModelScope.launch {
            settingsRepository.passTutorial(name)
        }
    }

    fun activateTutorial(name: TUTORS) {
        viewModelScope.launch {
            settingsRepository.activateTutorial(name)
        }
    }
}