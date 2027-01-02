package com.danilkinkin.buckwheat.data

import android.content.res.Resources
import android.net.Uri
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.bank.BankAccount
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.buy.Wish
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.goals.Goal
import com.danilkinkin.buckwheat.groups.TagGroup
import com.danilkinkin.buckwheat.history.Binned
import com.danilkinkin.buckwheat.owed.Debt
import com.danilkinkin.buckwheat.quick.ShopTag
import com.danilkinkin.buckwheat.quick.isSameAs
import com.danilkinkin.buckwheat.quick.with
import com.danilkinkin.buckwheat.shop.BasketItem
import com.danilkinkin.buckwheat.swap.Swap
import com.danilkinkin.buckwheat.taglook.TagLook
import com.danilkinkin.buckwheat.util.countDaysToToday
import com.danilkinkin.buckwheat.util.isToday
import com.danilkinkin.buckwheat.util.timeNow
import com.danilkinkin.buckwheat.util.toDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Date
import javax.inject.Inject

enum class RestedBudgetDistributionMethod { REST, ADD_TODAY, ASK }

@HiltViewModel
class SpendsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val spendsRepository: SpendsRepository,
) : ViewModel() {
    var tags = spendsRepository.getAllTags()
    var transactions = spendsRepository.getAllTransactions()
    var spends = spendsRepository.getAllSpends()
    val history = spendsRepository.getHistory()
    val usualSpends = spendsRepository.getUsualSpends()
    val topUps = spendsRepository.getTopUps()
    val pastBudgets = spendsRepository.getPastBudgets()
    var budget = spendsRepository.getBudget().asLiveData()
    var spent = spendsRepository.getSpent().asLiveData()
    var dailyBudget = spendsRepository.getDailyBudget().asLiveData()
    var spentFromDailyBudget = spendsRepository.getSpentFromDailyBudget().asLiveData()
    var startPeriodDate = spendsRepository.getStartPeriodDate().asLiveData()
    var finishPeriodDate = spendsRepository.getFinishPeriodDate().asLiveData()
    var finishPeriodActualDate = spendsRepository.getFinishPeriodActualDate().asLiveData()
    var lastChangeDailyBudgetDate = spendsRepository.getLastChangeDailyBudgetDate().asLiveData()

    var currency = spendsRepository.getCurrency().asLiveData()
    var restedBudgetDistributionMethod =
        spendsRepository.getRestedBudgetDistributionMethod().asLiveData()
    var hideOverspendingWarn = spendsRepository.getHideOverspendingWarn().asLiveData()
    val repeat = spendsRepository.getRepeat().asLiveData()
    val isRepeatWithRest = spendsRepository.isRepeatWithRest().asLiveData()

    val bills = spendsRepository.getBills().asLiveData()
    val setAside = spendsRepository.getSetAside()
    val dayShares = spendsRepository.getDayShares().asLiveData()
    val buffer = spendsRepository.getBuffer().asLiveData()
    val kept = spendsRepository.getKept()
    val parked = spendsRepository.getParked().asLiveData()
    val parkedBudgets = spendsRepository.getParkedBudgets().asLiveData()
    val budgetName = spendsRepository.getBudgetName().asLiveData()
    val isJustTracking = spendsRepository.isJustTracking().asLiveData()
    val bankAccount = spendsRepository.getBankAccount().asLiveData()
    val noSpendTarget = spendsRepository.getNoSpendTarget().asLiveData()
    val favourites = spendsRepository.getFavourites().asLiveData()
    val tagLooks = spendsRepository.getTagLooks().asLiveData()
    val tagGroups = spendsRepository.getTagGroups().asLiveData()
    val shopTags = spendsRepository.getShopTags().asLiveData()
    val goals = spendsRepository.getGoals().asLiveData()
    val debts = spendsRepository.getDebts().asLiveData()
    val wishes = spendsRepository.getWishes().asLiveData()
    val weekLimits = spendsRepository.getWeekLimits().asLiveData()
    val shoppingList = spendsRepository.getShoppingList().asLiveData()
    val prices = spendsRepository.getPrices().asLiveData()
    val bin = spendsRepository.getBin().asLiveData()
    val tagLimits = spendsRepository.getTagLimits().asLiveData()

    var requireDistributionRestedBudget = MutableLiveData(false)
    var requireSetBudget = MutableLiveData(false)
    var periodFinished = MutableLiveData(false)
    var lastRemovedTransaction: MutableLiveData<Transaction> = MutableLiveData()

    /** A repeated budget has just started by itself. */
    val nextBudgetStarted = MutableLiveData(false)
    private val changingDay = Mutex()

    init {
        runChangeDayAction()
        runScheduledDetectChangeDayTask()
        // Never worth a crash
        viewModelScope.launch { runCatching { spendsRepository.deleteUnusedPhotos() } }
    }

    // Budget handling

    fun setBudget(newBudget: BigDecimal, newFinishDate: Date, start: LocalDate? = null) {
        viewModelScope.launch {
            spendsRepository.setBudget(newBudget, newFinishDate, start)

            requireSetBudget.value = false
            periodFinished.value = false
        }
    }

    fun startPayday(
        amount: BigDecimal, lastDay: LocalDate, buffer: BigDecimal?, goals: List<Pair<Goal, BigDecimal>>, onDone: () -> Unit,
    ) = switchBudget(onDone) { spendsRepository.startPayday(amount, lastDay.toDate(), buffer, goals) }

    fun writeSwap(onDone: (String) -> Unit) {
        viewModelScope.launch { onDone(spendsRepository.writeSwap()) }
    }

    fun readSwap(uri: Uri, onRead: (Swap) -> Unit, onProblem: (isOtherCurrency: Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                val swap = spendsRepository.compareSwap(spendsRepository.readSwapFile(uri))
                if (swap == null) onProblem(true) else onRead(swap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onProblem(false)
            }
        }
    }

    fun addSwap(swap: Swap, onAdded: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val added = spendsRepository.addSwap(swap)

            onAdded { viewModelScope.launch { spendsRepository.undoSwap(swap, added) } }
        }
    }

    fun setTagLook(look: TagLook) {
        viewModelScope.launch { spendsRepository.setTagLook(look) }
    }

    fun changeTagGroups(change: (List<TagGroup>) -> List<TagGroup>) {
        viewModelScope.launch { spendsRepository.changeTagGroups(change) }
    }

    fun addBudget(name: String, amount: BigDecimal, lastDay: Date, onDone: () -> Unit) =
        switchBudget(onDone) { spendsRepository.addBudget(name, amount, lastDay) }

    fun goToBudget(id: Int, onDone: () -> Unit) = switchBudget(onDone) { spendsRepository.goToBudget(id) }

    fun closeAndGoTo(id: Int, onDone: () -> Unit) = switchBudget(onDone) { spendsRepository.closeAndGoTo(id) }

    fun setBudgetName(name: String) {
        viewModelScope.launch { spendsRepository.setBudgetName(name) }
    }

    private fun switchBudget(onDone: () -> Unit, switch: suspend () -> Unit) {
        viewModelScope.launch {
            // Or a new day could be worked out for one budget and saved in the other
            changingDay.withLock { switch() }
            onEverythingReplaced()
            onDone()
        }
    }

    fun startTracking() {
        viewModelScope.launch {
            spendsRepository.startTracking()

            requireSetBudget.value = false
            periodFinished.value = false
        }
    }

    fun changeBudget(newBudget: BigDecimal, newFinishDate: Date) {
        viewModelScope.launch {
            spendsRepository.changeBudget(newBudget, newFinishDate)

            requireSetBudget.value = false
            periodFinished.value = false
        }
    }

    fun finishBudget() {
        viewModelScope.launch {
            spendsRepository.finishBudget(timeNow())

            requireSetBudget.value = false
            periodFinished.value = true
        }
    }

    fun setDailyBudget(newDailyBudget: BigDecimal) {
        viewModelScope.launch {
            spendsRepository.setDailyBudget(newDailyBudget)
        }
    }

    // Spend handling

    fun addSpent(transactionForAdd: Transaction) {
        viewModelScope.launch {
            spendsRepository.addSpent(transactionForAdd)
        }
    }

    /**
     * Logs something new from the keypad. [onTwice] is for when the same was logged minutes ago, and
     * gets what takes this one away again. [onNearLimit] is for when it took a tag to its limit.
     */
    fun logSpent(
        spend: Transaction,
        onNearLimit: (NearLimit) -> Unit = {},
        onTwice: (undo: () -> Unit) -> Unit,
    ) {
        viewModelScope.launch {
            val isTwin = spend.type == TransactionType.SPENT && spendsRepository.findTwin(spend) != null

            spendsRepository.addSpent(spend)

            if (isTwin) onTwice {
                viewModelScope.launch { spendsRepository.findTwin(spend)?.let { spendsRepository.removeSpent(it) } }
            } else if (spend.type == TransactionType.SPENT) {
                spendsRepository.nearLimit(spend)?.let(onNearLimit)
            }
        }
    }

    /** More than one at once. [onDone] gets what undoes it. */
    fun logAll(spends: List<Transaction>, onDone: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val added = spendsRepository.addAll(spends)

            onDone { viewModelScope.launch { spendsRepository.removeAll(added) } }
        }
    }

    /** [onDone] gets what undoes it. */
    fun setTags(uids: Set<Int>, tag: String, onDone: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val old = spendsRepository.setTags(uids, tag)

            onDone { viewModelScope.launch { spendsRepository.putBackTags(old) } }
        }
    }

    /** [onDone] gets what undoes it. */
    fun removeMany(uids: Set<Int>, onDone: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val removed = spendsRepository.removeMany(uids)
            spendsRepository.putInBin(removed)

            onDone {
                viewModelScope.launch {
                    spendsRepository.takeOutOfBin(uids)
                    spendsRepository.addAll(removed)
                }
            }
        }
    }

    fun setBankAccount(account: BankAccount) {
        viewModelScope.launch { spendsRepository.setBankAccount(account) }
    }

    fun putBack(binned: Binned, onDone: (worked: Boolean) -> Unit) {
        viewModelScope.launch { onDone(spendsRepository.putBack(binned)) }
    }

    fun setNoSpendTarget(days: Int?) {
        viewModelScope.launch { spendsRepository.setNoSpendTarget(days) }
    }

    fun removeSpent(transactionForRemove: Transaction, silent: Boolean = false) {
        viewModelScope.launch {
            spendsRepository.removeSpent(transactionForRemove)

            if (!silent) {
                spendsRepository.putInBin(listOf(transactionForRemove))
                lastRemovedTransaction.value = transactionForRemove
            }
        }
    }

    fun refundSpent(spend: Transaction, amount: BigDecimal) {
        viewModelScope.launch {
            spendsRepository.refundSpent(spend.uid, amount)
        }
    }

    fun undoRefund(spend: Transaction, amount: BigDecimal) {
        viewModelScope.launch {
            spendsRepository.undoRefund(spend.uid, amount)
        }
    }

    fun undoRemoveSpent() {
        viewModelScope.launch {
            lastRemovedTransaction.value?.let {
                spendsRepository.takeOutOfBin(setOf(it.uid))
                spendsRepository.addSpent(it)
            }
        }
    }

    fun addWish(wish: Wish) {
        viewModelScope.launch { spendsRepository.addWish(wish) }
    }

    fun removeWish(wish: Wish) {
        viewModelScope.launch { spendsRepository.removeWish(wish) }
    }

    fun setWeekendShare(share: BigDecimal) {
        viewModelScope.launch { spendsRepository.setWeekendShare(share) }
    }

    fun setBuffer(amount: BigDecimal?) {
        viewModelScope.launch { spendsRepository.setBuffer(amount) }
    }

    /** [onUsed] gets what undoes it. */
    fun useBuffer(amount: BigDecimal, onUsed: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            spendsRepository.useBuffer(amount)

            onUsed { viewModelScope.launch { spendsRepository.useBuffer(amount.negate()) } }
        }
    }

    /** At the end, next to the keypad. */
    fun addFavourite(spend: UsualSpend) {
        viewModelScope.launch {
            spendsRepository.changeFavourites { list -> list.filter { !it.isSameAs(spend) } + spend }
        }
    }

    fun removeFavourite(spend: UsualSpend) {
        viewModelScope.launch { spendsRepository.changeFavourites { it - spend } }
    }

    fun addShopTag(shop: ShopTag) {
        viewModelScope.launch { spendsRepository.changeShopTags { it.with(shop) } }
    }

    fun removeShopTag(shop: ShopTag) {
        viewModelScope.launch { spendsRepository.changeShopTags { it - shop } }
    }

    fun addGoal(goal: Goal) {
        viewModelScope.launch { spendsRepository.changeGoals { it + goal } }
    }

    fun removeGoal(goal: Goal) {
        viewModelScope.launch { spendsRepository.changeGoals { it - goal } }
    }

    fun replaceGoal(old: Goal, new: Goal) {
        viewModelScope.launch { spendsRepository.changeGoals { goals -> goals.map { if (it == old) new else it } } }
    }

    /** [onDone] gets what undoes it. */
    fun putInGoal(goal: Goal, amount: BigDecimal, onDone: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val uid = spendsRepository.putInGoal(goal, amount)

            onDone { viewModelScope.launch { spendsRepository.skipBill(uid) } }
        }
    }

    fun addDebt(debt: Debt) {
        viewModelScope.launch { spendsRepository.changeDebts { it + debt } }
    }

    fun removeDebt(debt: Debt) {
        viewModelScope.launch { spendsRepository.changeDebts { it - debt } }
    }

    /** [onPaid] gets what undoes it. */
    fun payBack(debt: Debt, amount: BigDecimal, log: Boolean, onPaid: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val paid = spendsRepository.payBack(debt, amount, log) ?: return@launch

            onPaid { viewModelScope.launch { spendsRepository.undoPayBack(paid) } }
        }
    }

    fun addBill(bill: Bill) {
        viewModelScope.launch { spendsRepository.addBill(bill) }
    }

    fun replaceBill(old: Bill, new: Bill) {
        viewModelScope.launch { spendsRepository.replaceBill(old, new) }
    }

    /** [onRemoved] gets what undoes it. */
    fun removeBill(bill: Bill, onRemoved: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val rows = spendsRepository.removeBill(bill)

            onRemoved { viewModelScope.launch { spendsRepository.putBackBill(bill, rows) } }
        }
    }

    fun skipBill(row: Transaction) {
        viewModelScope.launch { spendsRepository.skipBill(row.uid) }
    }

    fun undoSkipBill(row: Transaction) {
        viewModelScope.launch { spendsRepository.setAside(listOf(row)) }
    }

    fun setWeekLimit(tag: String, limit: BigDecimal?) {
        viewModelScope.launch { spendsRepository.setWeekLimit(tag, limit) }
    }

    fun changeShoppingList(change: (List<String>) -> List<String>) {
        viewModelScope.launch { spendsRepository.changeShoppingList(change) }
    }

    fun rememberPrices(items: List<BasketItem>) {
        viewModelScope.launch { spendsRepository.rememberPrices(items) }
    }

    fun setTagLimit(tag: String, limit: BigDecimal?) {
        viewModelScope.launch { spendsRepository.setTagLimit(tag, limit) }
    }

    /** [onRenamed] gets what undoes it. */
    fun renameTag(from: String, to: String, onRenamed: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val old = spendsRepository.renameTag(from, to)

            onRenamed { viewModelScope.launch { spendsRepository.undoRename(old) } }
        }
    }

    /** [onDeleted] gets what undoes it. */
    fun deletePastBudget(uid: Int, onDeleted: (undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val deleted = spendsRepository.deletePastBudget(uid) ?: return@launch

            onDeleted { viewModelScope.launch { spendsRepository.putBackPastBudget(deleted) } }
        }
    }

    // Other

    fun changeDisplayCurrency(currency: ExtendCurrency) {
        viewModelScope.launch {
            spendsRepository.changeDisplayCurrency(currency)
        }
    }

    fun changeRestedBudgetDistributionMethod(method: RestedBudgetDistributionMethod) {
        viewModelScope.launch {
            spendsRepository.changeRestedBudgetDistributionMethod(method)
        }
    }

    fun hideOverspendingWarn(hide: Boolean) {
        viewModelScope.launch {
            spendsRepository.hideOverspendingWarn(hide)
        }
    }

    // Need to be refactored

    fun howMuchBudgetRest(): LiveData<BigDecimal> {
        val data = MutableLiveData<BigDecimal>()

        viewModelScope.launch {
            data.value = spendsRepository.howMuchBudgetRest()
        }

        return data
    }

    fun startWithPhoneCurrency() {
        viewModelScope.launch {
            // The phone's own region, because the app's language says nothing about where you are
            spendsRepository.startWithCurrencyOf(Resources.getSystem().configuration.locales[0])
        }
    }

    fun setRepeat(repeat: Repeat?) {
        viewModelScope.launch { spendsRepository.setRepeat(repeat) }
    }

    fun setRepeatWithRest(on: Boolean) {
        viewModelScope.launch { spendsRepository.setRepeatWithRest(on) }
    }

    suspend fun amountToRepeat(): BigDecimal = spendsRepository.amountToRepeat()

    /** What each day after today gets, if nothing more is spent today. Days that count for more get more. */
    suspend fun dailyAmountAfterToday(): BigDecimal = spendsRepository.perShareAfterToday()

    /** After restoring a backup: forget what was asked about the old budget, and look at the new one. */
    fun onEverythingReplaced() {
        requireDistributionRestedBudget.value = false
        requireSetBudget.value = false
        periodFinished.value = false
        runChangeDayAction()
    }

    // Background tasks
    private fun runChangeDayAction() {
        viewModelScope.launch {
            // One at a time, or the next budget could start twice
            changingDay.withLock {
                spendsRepository.finishSwitch()
                if (spendsRepository.startNextBudget()) {
                    periodFinished.value = false
                    nextBudgetStarted.value = true
                }
            }

            val lastChangeDailyBudgetDate = spendsRepository.getLastChangeDailyBudgetDate().first()
            val finishPeriodDate = spendsRepository.getFinishPeriodDate().first()
            val finishPeriodActualDate = spendsRepository.getFinishPeriodActualDate().first()
            val dailyBudget = spendsRepository.getDailyBudget().first()
            val spentFromDailyBudget = spendsRepository.getSpentFromDailyBudget().first()
            val restedBudgetDistributionMethod =
                spendsRepository.getRestedBudgetDistributionMethod().first()

            val finishDayNotReached = if (finishPeriodActualDate === null) {
                finishPeriodDate !== null
                        && countDaysToToday(finishPeriodDate) > 0
            } else {
                countDaysToToday(finishPeriodActualDate) > 0
            }

            val finishTimeReached = if (finishPeriodActualDate === null) {
                finishPeriodDate !== null
                        && finishPeriodDate.time <= timeNow().time
            } else {
                finishPeriodActualDate.time <= timeNow().time
            }

            when {
                lastChangeDailyBudgetDate !== null
                        && !isToday(lastChangeDailyBudgetDate)
                        && finishDayNotReached -> {
                    if (dailyBudget - spentFromDailyBudget > BigDecimal.ZERO) {
                        when (restedBudgetDistributionMethod) {
                            RestedBudgetDistributionMethod.ASK -> {
                                requireDistributionRestedBudget.value = true
                            }

                            RestedBudgetDistributionMethod.REST -> {
                                val whatBudgetForDay =
                                    spendsRepository.whatBudgetForDay(applyTodaySpends = true)
                                setDailyBudget(whatBudgetForDay)
                            }

                            RestedBudgetDistributionMethod.ADD_TODAY -> {
                                val notSpent = spendsRepository.howMuchNotSpent(
                                    excludeSkippedPart = true,
                                )

                                setDailyBudget(notSpent)
                            }
                        }
                    } else {
                        val whatBudgetForDay =
                            spendsRepository.whatBudgetForDay(applyTodaySpends = true)
                        setDailyBudget(whatBudgetForDay)
                    }
                }

                lastChangeDailyBudgetDate === null -> {
                    requireSetBudget.value = true
                }

                finishTimeReached -> {
                    spendsRepository.giveBackBuffer()
                    periodFinished.value = true
                }
            }

            // Bug fix https://github.com/danilkinkin/buckwheat/issues/28
            if (dailyBudget - spentFromDailyBudget > BigDecimal.ZERO) {
                hideOverspendingWarn(false)
            }
        }
    }

    private fun runScheduledDetectChangeDayTask() {
        var currentDay = timeNow()

        viewModelScope.launch {
            while (true) {
                delay(5000L)

                if (isToday(currentDay)) continue

                currentDay = timeNow()
                runChangeDayAction()
            }
        }
    }
}
