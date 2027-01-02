package com.danilkinkin.buckwheat.budgets

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.di.bankAccountStoreKey
import com.danilkinkin.buckwheat.di.billsStoreKey
import com.danilkinkin.buckwheat.di.budgetStoreKey
import com.danilkinkin.buckwheat.di.bufferStoreKey
import com.danilkinkin.buckwheat.di.currencyStoreKey
import com.danilkinkin.buckwheat.di.dailyBudgetStoreKey
import com.danilkinkin.buckwheat.di.finishPeriodActualDateStoreKey
import com.danilkinkin.buckwheat.di.finishPeriodDateStoreKey
import com.danilkinkin.buckwheat.di.hideOverspendingWarnStoreKey
import com.danilkinkin.buckwheat.di.justTrackStoreKey
import com.danilkinkin.buckwheat.di.lastChangeDailyBudgetDateStoreKey
import com.danilkinkin.buckwheat.di.noSpendTargetStoreKey
import com.danilkinkin.buckwheat.di.repeatStoreKey
import com.danilkinkin.buckwheat.di.repeatWithRestStoreKey
import com.danilkinkin.buckwheat.di.spentFromDailyBudgetStoreKey
import com.danilkinkin.buckwheat.di.spentStoreKey
import com.danilkinkin.buckwheat.di.startPeriodDateStoreKey
import com.danilkinkin.buckwheat.di.swappedStoreKey
import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.writeList
import org.json.JSONObject
import java.math.BigDecimal
import java.util.Date

// Everything in the DataStore that's about one budget. The rest, like limits and goals, is for all of them.
private val MONEY = listOf(budgetStoreKey, spentStoreKey, dailyBudgetStoreKey, spentFromDailyBudgetStoreKey)
private val TEXTS = MONEY + listOf(
    currencyStoreKey, repeatStoreKey, billsStoreKey, bufferStoreKey, bankAccountStoreKey, noSpendTargetStoreKey,
    swappedStoreKey,
)
private val DATES = listOf(
    lastChangeDailyBudgetDateStoreKey, startPeriodDateStoreKey, finishPeriodDateStoreKey, finishPeriodActualDateStoreKey,
)
private val FLAGS = listOf(hideOverspendingWarnStoreKey, repeatWithRestStoreKey, justTrackStoreKey)

/**
 * A budget that's waiting while another one is used. Its figures are here and not in the DataStore's own
 * keys, and its transactions have a negative period id: [rowsId].
 */
data class ParkedBudget(
    /** Never changes, and starts at 1. */
    val id: Int,
    /** Empty for the first one, as long as it has no name. */
    val name: String,
    val values: Map<Preferences.Key<*>, Any>,
) {
    val rowsId get() = -id

    private fun money(key: Preferences.Key<String>) = (values[key] as String?)?.toBigDecimal() ?: BigDecimal.ZERO

    val left: BigDecimal get() = money(budgetStoreKey) - money(spentStoreKey) - money(spentFromDailyBudgetStoreKey)
    val currency get() = values[currencyStoreKey] as String?
    val finish get() = (values[finishPeriodDateStoreKey] as Long?)?.let { Date(it) }
    val isJustTracking get() = values[justTrackStoreKey] == true

    /** To search, export and add up like the ones that are over. Null when it was never set up. */
    fun asPastBudget(rows: List<Transaction>): PastBudget? = PastBudget(
        period = BudgetPeriod(
            amount = money(budgetStoreKey),
            currency = currency,
            startDate = Date(values[startPeriodDateStoreKey] as Long? ?: return null),
            finishDate = finish ?: return null,
            actualFinishDate = (values[finishPeriodActualDateStoreKey] as Long?)?.let { Date(it) },
            uid = rowsId,
        ),
        transactions = rows.filter { it.periodId == rowsId },
    )
}

/** What's in the DataStore about the budget that's used now. */
fun valuesOf(store: Preferences): Map<Preferences.Key<*>, Any> =
    store.asMap().filterKeys { it in TEXTS || it in DATES || it in FLAGS }

/** Puts other values in their place. What the other budget doesn't have goes. */
fun MutablePreferences.putValues(values: Map<Preferences.Key<*>, Any>) {
    (TEXTS + DATES + FLAGS).forEach { remove(it) }
    values.forEach { (key, value) ->
        @Suppress("UNCHECKED_CAST")
        this[key as Preferences.Key<Any>] = value
    }
}

fun writeParked(budgets: List<ParkedBudget>): String? = writeList(budgets) {
    put("id", it.id).put("name", it.name)
    put("values", JSONObject().apply { it.values.forEach { (key, value) -> put(key.name, value) } })
}

/** Fails on anything that isn't a budget that works. */
fun readParked(text: String?): List<ParkedBudget> = readList(text) {
    val json = getJSONObject("values")
    val values = mutableMapOf<Preferences.Key<*>, Any>()

    TEXTS.filter { json.has(it.name) }.forEach { values[it] = json.getString(it.name) }
    DATES.filter { json.has(it.name) }.forEach { values[it] = json.getLong(it.name) }
    FLAGS.filter { json.has(it.name) }.forEach { values[it] = json.getBoolean(it.name) }
    MONEY.forEach { (values[it] as String?)?.toBigDecimal() }

    ParkedBudget(getInt("id").also { require(it > 0) }, getString("name"), values)
}.also { budgets -> require(budgets.distinctBy { it.id }.size == budgets.size) }
