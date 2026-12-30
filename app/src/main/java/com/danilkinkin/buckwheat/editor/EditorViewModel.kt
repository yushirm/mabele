package com.danilkinkin.buckwheat.editor

import androidx.lifecycle.*
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.util.join
import com.danilkinkin.buckwheat.util.tryConvertStringToNumber
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import javax.inject.Inject

enum class EditMode { ADD, EDIT }
enum class EditStage { IDLE, CREATING_SPENT, EDIT_SPENT, COMMITTING_SPENT }

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    var mode = MutableLiveData(EditMode.ADD)
    var stage = MutableLiveData(EditStage.IDLE)
    val isMoneyIn = MutableLiveData(false)

    /** The amount is what came back for [editedTransaction], not what it cost. */
    val isRefund = MutableLiveData(false)

    /** The day a new spend is for. Null means today. */
    val spendDay = MutableLiveData<LocalDate?>(null)

    var editedTransaction: Transaction? = null
    var currentDate: Date = Date()
    var currentSpent: BigDecimal = BigDecimal.ZERO
    var currentComment = MutableLiveData("")
    var rawSpentValue = MutableLiveData("")

    fun startEditingSpent(transaction: Transaction) {
        editedTransaction = transaction
        currentSpent = transaction.value
        isRefund.value = false
        isMoneyIn.value = transaction.type == TransactionType.MONEY_IN
        currentDate = transaction.date
        currentComment.value = transaction.comment
        rawSpentValue.value = tryConvertStringToNumber(transaction.value.toString()).join(third = false)

        stage.value = EditStage.EDIT_SPENT
        mode.value = EditMode.EDIT
    }

    fun startCreatingSpent() {
        currentSpent = BigDecimal.ZERO

        stage.value = EditStage.CREATING_SPENT
    }

    fun modifyEditingSpent(value: BigDecimal) {
        currentSpent = value

        stage.value = EditStage.EDIT_SPENT
    }

    /** Starts from the whole amount, both ways, so half a refund can't be saved as the new price. */
    fun setRefund(on: Boolean) {
        val spend = editedTransaction ?: return

        isRefund.value = on
        rawSpentValue.value = tryConvertStringToNumber(spend.value.toString()).join(third = false)
        modifyEditingSpent(spend.value)
    }

    /** Fills in a spend that's bought often. It isn't saved yet, so a wrong tap costs nothing. */
    fun fillIn(usual: UsualSpend) {
        rawSpentValue.value = tryConvertStringToNumber(usual.value.toString()).join(third = false)
        currentComment.value = usual.comment
        modifyEditingSpent(usual.value)
    }

    /** When a new spend happened: the chosen day, at the time it is now. */
    fun dateOfNewSpend(): Date = spendDay.value
        ?.atTime(LocalTime.now())
        ?.let { Date.from(it.atZone(ZoneId.systemDefault()).toInstant()) }
        ?: Date()

    /** Clears the amount, but keeps the day and the kind of entry: fixing a typo must not turn money in into a spend. */
    fun clearAmount() {
        val keepMoneyIn = isMoneyIn.value
        val keepDay = spendDay.value

        resetEditingSpent()
        isMoneyIn.value = keepMoneyIn
        spendDay.value = keepDay
    }

    fun resetEditingSpent() {
        // The amount goes first, or for a moment the money in would count as a spend
        currentSpent = BigDecimal.ZERO
        isMoneyIn.value = false
        isRefund.value = false
        spendDay.value = null
        currentDate = Date()
        currentComment.value = ""
        rawSpentValue.value = ""

        stage.value = EditStage.IDLE
        mode.value = EditMode.ADD
        editedTransaction = null
    }

    fun canCommitEditingSpent(): Boolean {
        if (stage.value !== EditStage.EDIT_SPENT) return false

        val formatSpent = currentSpent
            .setScale(2, RoundingMode.HALF_EVEN)
            .stripTrailingZeros()
            .toPlainString()

        return formatSpent != "0"
    }
}