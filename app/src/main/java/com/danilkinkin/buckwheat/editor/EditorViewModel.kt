package com.danilkinkin.buckwheat.editor

import androidx.lifecycle.*
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.util.join
import com.danilkinkin.buckwheat.util.timeNow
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

    /** The amount is something eaten, and has nothing to do with money. */
    val isCalories = MutableLiveData(false)

    /** The amount is what came back for [editedTransaction], not what it cost. */
    val isRefund = MutableLiveData(false)

    /** The day a new spend is for. Null means today. */
    val spendDay = MutableLiveData<LocalDate?>(null)

    /** See [Transaction]. */
    val isSpread = MutableLiveData(false)
    val note = MutableLiveData("")
    val photo = MutableLiveData<String?>(null)

    var editedTransaction: Transaction? = null
    var currentDate: Date = timeNow()
    var currentSpent: BigDecimal = BigDecimal.ZERO
    var currentComment = MutableLiveData("")
    var rawSpentValue = MutableLiveData("")

    /** The amounts before the one being typed, when adding up. */
    val addends = MutableLiveData<List<BigDecimal>>(emptyList())

    fun startEditingSpent(transaction: Transaction) {
        editedTransaction = transaction
        addends.value = emptyList()
        currentSpent = transaction.value
        isRefund.value = false
        isMoneyIn.value = transaction.type == TransactionType.MONEY_IN
        isCalories.value = false
        currentDate = transaction.date
        currentComment.value = transaction.comment
        isSpread.value = transaction.isSpread
        note.value = transaction.note
        photo.value = transaction.photo
        rawSpentValue.value = tryConvertStringToNumber(transaction.value.toString()).join(third = false)

        stage.value = EditStage.EDIT_SPENT
        mode.value = EditMode.EDIT
    }

    fun startCreatingSpent() {
        currentSpent = BigDecimal.ZERO

        stage.value = EditStage.CREATING_SPENT
    }

    /** [value] is what's being typed. The amounts it's added to are counted here. */
    fun modifyEditingSpent(value: BigDecimal) {
        currentSpent = addends.value!!.fold(value) { sum, it -> sum + it }

        stage.value = EditStage.EDIT_SPENT
    }

    /** Keeps the typed amount, and starts the next one. */
    fun plus() {
        val typed = tryConvertStringToNumber(rawSpentValue.value!!).join().toBigDecimal()
        if (typed.signum() == 0) return

        addends.value = addends.value!! + typed
        rawSpentValue.value = ""
        modifyEditingSpent(BigDecimal.ZERO)
    }

    /** For the delete key, when nothing is typed after a plus. Returns false when there's no sum. */
    fun takeBackPlus(): Boolean {
        val last = addends.value!!.lastOrNull() ?: return false
        if (rawSpentValue.value != "") return false

        addends.value = addends.value!!.dropLast(1)
        rawSpentValue.value = tryConvertStringToNumber(last.toPlainString()).join(third = false)
        modifyEditingSpent(last)

        return true
    }

    /** Starts from the whole amount, both ways, so half a refund can't be saved as the new price. */
    fun setRefund(on: Boolean) {
        val spend = editedTransaction ?: return

        isRefund.value = on
        addends.value = emptyList()
        rawSpentValue.value = tryConvertStringToNumber(spend.value.toString()).join(third = false)
        modifyEditingSpent(spend.value)
    }

    /** Fills in a spend that's bought often. It isn't saved yet, so a wrong tap costs nothing. */
    fun fillIn(usual: UsualSpend) {
        addends.value = emptyList()
        // 25.00 would show as 25.0
        rawSpentValue.value =
            tryConvertStringToNumber(usual.value.stripTrailingZeros().toPlainString()).join(third = false)
        currentComment.value = usual.comment
        modifyEditingSpent(usual.value)
    }

    /** When a new spend happened: the chosen day, at the time it is now. */
    fun dateOfNewSpend(): Date = spendDay.value
        ?.atTime(LocalTime.now())
        ?.let { Date.from(it.atZone(ZoneId.systemDefault()).toInstant()) }
        ?: timeNow()

    /** Clears the amount, but keeps the day and the kind of entry: fixing a typo must not turn money in into a spend. */
    fun clearAmount() {
        val keepMoneyIn = isMoneyIn.value
        val keepCalories = isCalories.value
        val keepDay = spendDay.value
        val (keepSpread, keepNote, keepPhoto) = Triple(isSpread.value, note.value, photo.value)

        resetEditingSpent()
        isMoneyIn.value = keepMoneyIn
        isCalories.value = keepCalories
        spendDay.value = keepDay
        isSpread.value = keepSpread
        note.value = keepNote
        photo.value = keepPhoto
    }

    fun resetEditingSpent() {
        // The amount goes first, or for a moment the money in would count as a spend
        addends.value = emptyList()
        currentSpent = BigDecimal.ZERO
        isMoneyIn.value = false
        isCalories.value = false
        isRefund.value = false
        spendDay.value = null
        currentDate = timeNow()
        isSpread.value = false
        note.value = ""
        photo.value = null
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