package com.danilkinkin.buckwheat.backup

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.danilkinkin.buckwheat.bank.BankAccount
import com.danilkinkin.buckwheat.bills.readBills
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.budgets.readParked
import com.danilkinkin.buckwheat.buy.readWishes
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.RestedBudgetDistributionMethod
import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.dao.TransactionDao
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.Calories
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.backupPasswordStoreKey
import com.danilkinkin.buckwheat.di.bankAccountStoreKey
import com.danilkinkin.buckwheat.di.billsStoreKey
import com.danilkinkin.buckwheat.di.binStoreKey
import com.danilkinkin.buckwheat.di.budgetIdStoreKey
import com.danilkinkin.buckwheat.di.budgetNameStoreKey
import com.danilkinkin.buckwheat.di.budgetStoreKey
import com.danilkinkin.buckwheat.di.bufferStoreKey
import com.danilkinkin.buckwheat.di.calorieTargetStoreKey
import com.danilkinkin.buckwheat.di.currencyStoreKey
import com.danilkinkin.buckwheat.di.dailyBudgetStoreKey
import com.danilkinkin.buckwheat.di.debtsStoreKey
import com.danilkinkin.buckwheat.di.favouritesStoreKey
import com.danilkinkin.buckwheat.di.finishPeriodActualDateStoreKey
import com.danilkinkin.buckwheat.di.finishPeriodDateStoreKey
import com.danilkinkin.buckwheat.di.goalsStoreKey
import com.danilkinkin.buckwheat.di.hideOverspendingWarnStoreKey
import com.danilkinkin.buckwheat.di.justTrackStoreKey
import com.danilkinkin.buckwheat.di.lastChangeDailyBudgetDateStoreKey
import com.danilkinkin.buckwheat.di.noSpendTargetStoreKey
import com.danilkinkin.buckwheat.di.parkedStoreKey
import com.danilkinkin.buckwheat.di.pricesStoreKey
import com.danilkinkin.buckwheat.di.repeatStoreKey
import com.danilkinkin.buckwheat.di.repeatWithRestStoreKey
import com.danilkinkin.buckwheat.di.restedBudgetDistributionMethodStoreKey
import com.danilkinkin.buckwheat.di.shopTagsStoreKey
import com.danilkinkin.buckwheat.di.shoppingListStoreKey
import com.danilkinkin.buckwheat.di.spentFromDailyBudgetStoreKey
import com.danilkinkin.buckwheat.di.spentStoreKey
import com.danilkinkin.buckwheat.di.startPeriodDateStoreKey
import com.danilkinkin.buckwheat.di.swappedStoreKey
import com.danilkinkin.buckwheat.di.tagGroupsStoreKey
import com.danilkinkin.buckwheat.di.tagLimitsStoreKey
import com.danilkinkin.buckwheat.di.tagLooksStoreKey
import com.danilkinkin.buckwheat.di.weekLimitsStoreKey
import com.danilkinkin.buckwheat.di.weekendShareStoreKey
import com.danilkinkin.buckwheat.di.wishesStoreKey
import com.danilkinkin.buckwheat.goals.readGoals
import com.danilkinkin.buckwheat.groups.readGroups
import com.danilkinkin.buckwheat.history.readBin
import com.danilkinkin.buckwheat.owed.readDebts
import com.danilkinkin.buckwheat.quick.readFavourites
import com.danilkinkin.buckwheat.quick.readShopTags
import com.danilkinkin.buckwheat.settingsDataStore
import com.danilkinkin.buckwheat.shop.readPrices
import com.danilkinkin.buckwheat.shop.readThings
import com.danilkinkin.buckwheat.taglook.readTagLooks
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Date
import javax.inject.Inject

internal const val APP = "mabele"

/** Raise this when an older app couldn't read the file correctly any more. */
private const val FORMAT = 5

private val MONEY_KEYS =
    listOf(budgetStoreKey, spentStoreKey, dailyBudgetStoreKey, spentFromDailyBudgetStoreKey)
private val TEXT_KEYS =
    listOf(currencyStoreKey, restedBudgetDistributionMethodStoreKey, repeatStoreKey, tagLimitsStoreKey, wishesStoreKey, billsStoreKey, goalsStoreKey, debtsStoreKey,
        shopTagsStoreKey, favouritesStoreKey, weekendShareStoreKey, bufferStoreKey, noSpendTargetStoreKey, bankAccountStoreKey,
        parkedStoreKey, budgetNameStoreKey, shoppingListStoreKey, pricesStoreKey, weekLimitsStoreKey, binStoreKey, tagGroupsStoreKey,
        swappedStoreKey, tagLooksStoreKey)
private val DATE_KEYS =
    listOf(lastChangeDailyBudgetDateStoreKey, startPeriodDateStoreKey, finishPeriodDateStoreKey)
private val OPTIONAL_DATE_KEYS = listOf(finishPeriodActualDateStoreKey)
private val FLAG_KEYS = listOf(hideOverspendingWarnStoreKey, repeatWithRestStoreKey, justTrackStoreKey)

private val COUNT_KEYS = listOf(calorieTargetStoreKey, budgetIdStoreKey)

/** A budget can't work without any one of these. */
private val REQUIRED_KEYS = MONEY_KEYS + DATE_KEYS

/** Everything the app remembers about money and calories. Not the theme and other settings. */
class Backup(
    val savedAt: Date,
    internal val budget: Map<Preferences.Key<*>, Any>,
    internal val periods: List<BudgetPeriod>,
    internal val transactions: List<Transaction>,
    internal val calories: List<Calories>,
) {
    val spendsCount get() = transactions.count { it.type == TransactionType.SPENT }
    val isEmpty get() = transactions.isEmpty() && periods.isEmpty() && calories.isEmpty()

    /** Whether nothing but the time changed. */
    fun hasSameDataAs(other: Backup?) =
        other != null && budget == other.budget && periods == other.periods &&
                transactions == other.transactions && calories == other.calories
}

class NotABackupException(cause: Throwable? = null) : Exception(cause)

class NewerBackupException : Exception()

class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionDao: TransactionDao,
) {
    suspend fun save(uri: Uri, backup: Backup? = null) = withContext(Dispatchers.IO) {
        val open = write(backup ?: current())
        val password = password()
        val text = if (password == null) open else lockBackup(open, password)

        // "wt" empties the file first, or saving over a longer backup would leave its end behind
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
        stream.bufferedWriter().use { it.write(text) }

        // Better to find out now than when it's needed
        load(uri)
    }

    private suspend fun password() = context.settingsDataStore.data.first()[backupPasswordStoreKey]

    /**
     * Reads and checks a backup, without changing anything. A locked one is tried with the password this
     * phone uses itself, unless there's another [password].
     */
    suspend fun load(uri: Uri, password: String? = null): Backup = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri) ?: throw IOException()
        val text = stream.bufferedReader().use { it.readText() }

        read(unlockBackup(text, password ?: password()))
    }

    /** Replaces everything with [backup]. Returns what was there before, so it can be undone. */
    suspend fun restore(backup: Backup): Backup = withContext(Dispatchers.IO + NonCancellable) {
        val before = current()

        try {
            replaceWith(backup)
        } catch (e: Exception) {
            replaceWith(before)
            throw e
        }

        before
    }

    suspend fun current() = Backup(
        savedAt = Date(),
        budget = context.budgetDataStore.data.first().asMap(),
        periods = transactionDao.getAllPeriods(),
        transactions = transactionDao.getAllFromAllBudgets(),
        calories = transactionDao.getAllCalories(),
    )

    private suspend fun replaceWith(backup: Backup) {
        transactionDao.replaceEverything(backup.periods, backup.transactions, backup.calories)

        context.budgetDataStore.edit { store ->
            store.clear()
            backup.budget.forEach { (key, value) ->
                @Suppress("UNCHECKED_CAST")
                store[key as Preferences.Key<Any>] = value
            }
        }
    }

    fun write(backup: Backup): String = JSONObject()
        .put("app", APP)
        .put("format", FORMAT)
        .put("savedAt", backup.savedAt.time)
        .put("budget", JSONObject().apply {
            backup.budget.entries.sortedBy { it.key.name }.forEach { (key, value) -> put(key.name, value) }
        })
        .put("pastBudgets", JSONArray(backup.periods.map {
            JSONObject()
                .put("id", it.uid)
                .put("amount", it.amount.toPlainString())
                .putOpt("currency", it.currency)
                .put("startDate", it.startDate.time)
                .put("finishDate", it.finishDate.time)
                .putOpt("actualFinishDate", it.actualFinishDate?.time)
        }))
        .put("transactions", JSONArray(backup.transactions.map {
            JSONObject()
                .put("id", it.uid)
                .put("type", it.type.name)
                .put("value", it.value.toPlainString())
                .put("refunded", it.refunded.toPlainString())
                .put("date", it.date.time)
                .put("comment", it.comment)
                .putOpt("pastBudget", it.periodId)
                .put("isSpread", it.isSpread)
                .put("note", it.note)
                .putOpt("photo", it.photo)
        }))
        .put("calories", JSONArray(backup.calories.map {
            JSONObject()
                .put("id", it.uid)
                .put("value", it.value)
                .put("note", it.note)
                .put("date", it.date.time)
        }))
        .toString(2)

    /** Checks everything before it's used, because a half right backup would break the app. */
    fun read(text: String): Backup {
        try {
            val json = JSONObject(text)

            if (json.getString("app") != APP) throw NotABackupException()
            if (json.getInt("format") > FORMAT) throw NewerBackupException()

            val periods = json.getJSONArray("pastBudgets").objects().map {
                BudgetPeriod(
                    amount = it.getString("amount").toBigDecimal(),
                    currency = if (it.has("currency")) it.getString("currency") else null,
                    startDate = Date(it.getLong("startDate")),
                    finishDate = Date(it.getLong("finishDate")),
                    actualFinishDate = if (it.has("actualFinishDate")) {
                        Date(it.getLong("actualFinishDate"))
                    } else {
                        null
                    },
                    uid = it.getInt("id"),
                )
            }
            val transactions = json.getJSONArray("transactions").objects().map {
                Transaction(
                    type = TransactionType.valueOf(it.getString("type")),
                    value = it.getString("value").toBigDecimal(),
                    date = Date(it.getLong("date")),
                    comment = it.getString("comment"),
                    periodId = if (it.has("pastBudget")) it.getInt("pastBudget") else null,
                    refunded = it.getString("refunded").toBigDecimal(),
                    // Missing in backups from before these existed
                    isSpread = it.optBoolean("isSpread"),
                    note = it.optString("note"),
                    photo = if (it.has("photo")) it.getString("photo") else null,
                ).apply { uid = it.getInt("id") }
            }
            // Missing in backups from before calories existed
            val calories = json.optJSONArray("calories")?.objects().orEmpty().map {
                Calories(it.getInt("value"), it.getString("note"), Date(it.getLong("date")))
                    .apply { uid = it.getInt("id") }
            }
            val budget = readBudget(json.getJSONObject("budget"))
            val parkedIds = readParked(budget[parkedStoreKey] as String?).map { it.rowsId }
            val periodIds = periods.map { it.uid }.toSet()

            require(periodIds.size == periods.size)
            require(transactions.map { it.uid }.toSet().size == transactions.size)
            require(calories.map { it.uid }.toSet().size == calories.size)
            require(transactions.all { it.periodId == null || it.periodId in periodIds || it.periodId in parkedIds })
            require(budget.isNotEmpty() || transactions.all { it.periodId != null })

            return Backup(Date(json.getLong("savedAt")), budget, periods, transactions, calories)
        } catch (e: NewerBackupException) {
            throw e
        } catch (e: NotABackupException) {
            throw e
        } catch (e: Exception) {
            throw NotABackupException(e)
        }
    }

    private fun readBudget(json: JSONObject): Map<Preferences.Key<*>, Any> {
        val budget = mutableMapOf<Preferences.Key<*>, Any>()

        MONEY_KEYS.filter { json.has(it.name) }.forEach {
            budget[it] = json.getString(it.name).toBigDecimal().toPlainString()
        }
        TEXT_KEYS.filter { json.has(it.name) }.forEach { budget[it] = json.getString(it.name) }
        (DATE_KEYS + OPTIONAL_DATE_KEYS).filter { json.has(it.name) }.forEach {
            budget[it] = json.getLong(it.name)
        }
        FLAG_KEYS.filter { json.has(it.name) }.forEach { budget[it] = json.getBoolean(it.name) }
        COUNT_KEYS.filter { json.has(it.name) }.forEach { budget[it] = json.getInt(it.name).also { count -> require(count > 0) } }

        budget[restedBudgetDistributionMethodStoreKey]?.let {
            RestedBudgetDistributionMethod.valueOf(it as String)
        }
        Repeat.parse(budget[repeatStoreKey] as String?)
        TagLimits.read(budget[tagLimitsStoreKey] as String?)
        TagLimits.read(budget[weekLimitsStoreKey] as String?)
        readThings(budget[shoppingListStoreKey] as String?)
        readBin(budget[binStoreKey] as String?)
        readPrices(budget[pricesStoreKey] as String?)
        readGroups(budget[tagGroupsStoreKey] as String?)
        readTagLooks(budget[tagLooksStoreKey] as String?)
        readThings(budget[swappedStoreKey] as String?)
        readWishes(budget[wishesStoreKey] as String?)
        readBills(budget[billsStoreKey] as String?)
        readGoals(budget[goalsStoreKey] as String?)
        readDebts(budget[debtsStoreKey] as String?)
        readShopTags(budget[shopTagsStoreKey] as String?)
        readFavourites(budget[favouritesStoreKey] as String?)
        DayShares.read(budget[weekendShareStoreKey] as String?)
        (budget[bufferStoreKey] as String?)?.let { require(it.toBigDecimal().signum() > 0) }
        (budget[noSpendTargetStoreKey] as String?)?.let { require(it.toInt() > 0) }
        BankAccount.read(budget[bankAccountStoreKey] as String?)
        // Either there is a budget with everything it needs, or there isn't one
        val present = REQUIRED_KEYS.count { it in budget }
        require(present == 0 || present == REQUIRED_KEYS.size)

        return budget
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
}
