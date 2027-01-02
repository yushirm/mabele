package com.danilkinkin.buckwheat.di

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.LiveData
import androidx.lifecycle.asFlow
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.bank.BankAccount
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.billsForNewLastDay
import com.danilkinkin.buckwheat.bills.readBills
import com.danilkinkin.buckwheat.bills.toSetAside
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.bills.writeBills
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.budgets.ParkedBudget
import com.danilkinkin.buckwheat.budgets.putValues
import com.danilkinkin.buckwheat.budgets.readParked
import com.danilkinkin.buckwheat.budgets.valuesOf
import com.danilkinkin.buckwheat.budgets.writeParked
import com.danilkinkin.buckwheat.buy.Wish
import com.danilkinkin.buckwheat.buy.readWishes
import com.danilkinkin.buckwheat.buy.writeWishes
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.NearLimit
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.RestedBudgetDistributionMethod
import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.HISTORY_TYPES
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.TOP_UP_TYPES
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.data.isInWeekOf
import com.danilkinkin.buckwheat.data.spentOn
import com.danilkinkin.buckwheat.details.SlipPhotos
import com.danilkinkin.buckwheat.goals.Goal
import com.danilkinkin.buckwheat.goals.GoalProgress
import com.danilkinkin.buckwheat.goals.progressOf
import com.danilkinkin.buckwheat.goals.readGoals
import com.danilkinkin.buckwheat.goals.writeGoals
import com.danilkinkin.buckwheat.groups.TagGroup
import com.danilkinkin.buckwheat.groups.readGroups
import com.danilkinkin.buckwheat.groups.renamed
import com.danilkinkin.buckwheat.groups.writeGroups
import com.danilkinkin.buckwheat.history.Binned
import com.danilkinkin.buckwheat.history.readBin
import com.danilkinkin.buckwheat.history.stillThere
import com.danilkinkin.buckwheat.history.without
import com.danilkinkin.buckwheat.history.writeBin
import com.danilkinkin.buckwheat.owed.Debt
import com.danilkinkin.buckwheat.owed.PaidBack
import com.danilkinkin.buckwheat.owed.minus
import com.danilkinkin.buckwheat.owed.readDebts
import com.danilkinkin.buckwheat.owed.writeDebts
import com.danilkinkin.buckwheat.quick.ShopTag
import com.danilkinkin.buckwheat.quick.readFavourites
import com.danilkinkin.buckwheat.quick.readShopTags
import com.danilkinkin.buckwheat.quick.writeFavourites
import com.danilkinkin.buckwheat.quick.writeShopTags
import com.danilkinkin.buckwheat.reminder.EndedBudget
import com.danilkinkin.buckwheat.shop.BasketItem
import com.danilkinkin.buckwheat.shop.after
import com.danilkinkin.buckwheat.shop.readPrices
import com.danilkinkin.buckwheat.shop.readThings
import com.danilkinkin.buckwheat.shop.writePrices
import com.danilkinkin.buckwheat.shop.writeThings
import com.danilkinkin.buckwheat.swap.NotASwapFileException
import com.danilkinkin.buckwheat.swap.Swap
import com.danilkinkin.buckwheat.swap.SwapFile
import com.danilkinkin.buckwheat.swap.compare
import com.danilkinkin.buckwheat.swap.keyOf
import com.danilkinkin.buckwheat.swap.readSwap
import com.danilkinkin.buckwheat.swap.since
import com.danilkinkin.buckwheat.swap.writeSwap
import com.danilkinkin.buckwheat.taglook.TagLook
import com.danilkinkin.buckwheat.taglook.readTagLooks
import com.danilkinkin.buckwheat.taglook.renamed
import com.danilkinkin.buckwheat.taglook.with
import com.danilkinkin.buckwheat.taglook.writeTagLooks
import com.danilkinkin.buckwheat.util.DAY
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.dao.TransactionDao
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.errorForReport
import com.danilkinkin.buckwheat.util.countDays
import com.danilkinkin.buckwheat.util.isSameDay
import com.danilkinkin.buckwheat.util.roundToDay
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.lang.Long.min
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import java.util.Date
import javax.inject.Inject
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.withContext
import kotlin.math.abs

val currencyStoreKey = stringPreferencesKey("currency")
val restedBudgetDistributionMethodStoreKey = stringPreferencesKey("restedBudgetDistributionMethod")
/** See [Repeat]. Missing when the budget doesn't start again by itself. */
val repeatStoreKey = stringPreferencesKey("repeat")
val repeatWithRestStoreKey = booleanPreferencesKey("repeatWithRest")
/** Limits per tag, as JSON. Missing when there are none. */
val tagLimitsStoreKey = stringPreferencesKey("tagLimits")

/** What to buy later. Missing when there's nothing. */
val wishesStoreKey = stringPreferencesKey("wishes")

/** Which shop goes with which tag, as JSON. Missing when there are none. */
val shopTagsStoreKey = stringPreferencesKey("shopTags")

/** What's always above the keypad, as JSON. Missing when there's nothing. */
val favouritesStoreKey = stringPreferencesKey("favourites")

/** How much more a Saturday or Sunday gets. Missing when every day gets the same. */
val weekendShareStoreKey = stringPreferencesKey("weekendShare")

/** The budgets that are waiting, as JSON. Missing when there's only one. See [ParkedBudget]. */
val parkedStoreKey = stringPreferencesKey("parked")

/** Which one is used now. Both are missing until there's a second one. */
val budgetIdStoreKey = intPreferencesKey("budgetId")
val budgetNameStoreKey = stringPreferencesKey("budgetName")

/** Between the DataStore and the database, while going from one budget to another: the ids of the rows. */
private val switchingStoreKey = stringPreferencesKey("switching")

/** What was deleted in the last weeks, as JSON. Missing when nothing was. */
val binStoreKey = stringPreferencesKey("bin")

/** What to buy, as JSON. Missing when there's nothing. */
val shoppingListStoreKey = stringPreferencesKey("shoppingList")

/** What things cost last time, as JSON. Missing until something with a name is paid for. */
val pricesStoreKey = stringPreferencesKey("prices")

/** What went from one phone to the other, as JSON. Missing until something is swapped. See [compare]. */
val swappedStoreKey = stringPreferencesKey("swapped")

/** Emoji and colours, as JSON. Missing when every tag is plain. */
val tagLooksStoreKey = stringPreferencesKey("tagLooks")

/** See [com.danilkinkin.buckwheat.groups.TagGroup], as JSON. Missing when there are none. */
val tagGroupsStoreKey = stringPreferencesKey("tagGroups")

/** Limits per tag for a week, like [tagLimitsStoreKey]. */
val weekLimitsStoreKey = stringPreferencesKey("weekLimits")

/** Whether there's no budget, and the app only adds up. See [SpendsRepository.startTracking]. */
val justTrackStoreKey = booleanPreferencesKey("justTrack")

/** See [BankAccount]. Missing when it holds this budget and nothing else. */
val bankAccountStoreKey = stringPreferencesKey("bankAccount")

/** How many days without spending to go for. Missing when it's off. */
val noSpendTargetStoreKey = stringPreferencesKey("noSpendTarget")

/** What every budget keeps back. Missing when nothing is. */
val bufferStoreKey = stringPreferencesKey("buffer")

/** What to save for, as JSON. Missing when there's nothing. */
val goalsStoreKey = stringPreferencesKey("goals")

/** Who owes whom, as JSON. Missing when nobody does. */
val debtsStoreKey = stringPreferencesKey("debts")

/** Bills and subscriptions, as JSON. Missing when there are none. */
val billsStoreKey = stringPreferencesKey("bills")
val hideOverspendingWarnStoreKey = booleanPreferencesKey("hideOverspendingWarn")

val budgetStoreKey = stringPreferencesKey("budget")
val spentStoreKey = stringPreferencesKey("spent")
val dailyBudgetStoreKey = stringPreferencesKey("dailyBudget")
val spentFromDailyBudgetStoreKey = stringPreferencesKey("spentFromDailyBudget")
val lastChangeDailyBudgetDateStoreKey = longPreferencesKey("lastChangeDailyBudgetDate")
val startPeriodDateStoreKey = longPreferencesKey("startPeriodDate")
val finishPeriodDateStoreKey = longPreferencesKey("finishPeriodDate")
val finishPeriodActualDateStoreKey = longPreferencesKey("finishPeriodActualDate")

/** Long enough for a second tap, and for forgetting that you did it already. */
private const val JUST_NOW = 5 * 60 * 1000L

private const val HOUR = 60 * 60 * 1000L

/** The old tags by uid, the old limits, and everything else that had the tag in it. */
data class RenamedTag(
    val tags: Map<Int, String>,
    val limits: TagLimits,
    val shopTags: String?,
    val favourites: String?,
    val weekLimits: TagLimits = TagLimits(),
    val groups: String? = null,
    val looks: String? = null,
)

class SpendsRepository @Inject constructor(
    @ApplicationContext val context: Context,
    private val transactionDao: TransactionDao,
    private val getCurrentDateUseCase: GetCurrentDateUseCase,
) {
    fun getAllTransactions(): LiveData<List<Transaction>> = transactionDao.getAll()
    fun getAllSpends(): LiveData<List<Transaction>> = transactionDao.getAll(TransactionType.SPENT)

    /** Bought often in the last two months. */
    fun getUsualSpends(): LiveData<List<UsualSpend>> = transactionDao.getUsualSpends(
        getCurrentDateUseCase().toLocalDate().minusDays(60).toDate().time
    )

    /** Spends and money in. */
    fun getHistory(): LiveData<List<Transaction>> = transactionDao.getAll(HISTORY_TYPES)

    /** Everything that changed the budget after it started: top-ups, money taken out and money in. */
    fun getTopUps(): LiveData<List<Transaction>> = transactionDao.getAll(TOP_UP_TYPES)

    /** From the current and past budgets, as long as they have the currency of the current one. */
    suspend fun spendsInThisCurrency(): List<Transaction> = withContext(Dispatchers.IO) {
        val others = idsInOtherCurrencies()

        transactionDao.getAllFromAllBudgets()
            .filter { it.type == TransactionType.SPENT && it.periodId !in others }
            .sortedBy { it.date }
    }

    fun getPastBudgets(): LiveData<List<PastBudget>> = transactionDao.getPastBudgets()

    /** Returns everything that was in it, for [putBackPastBudget]. Null when it's gone already. */
    suspend fun deletePastBudget(uid: Int): PastBudget? {
        // Read again, because a tag may have been renamed since it was shown
        val period = transactionDao.getAllPeriods().find { it.uid == uid } ?: return null
        val transactions = transactionDao.getAllFromAllBudgets().filter { it.periodId == uid }

        transactionDao.deletePastBudget(uid)

        return PastBudget(period, transactions)
    }

    suspend fun putBackPastBudget(budget: PastBudget) = transactionDao.putBackPastBudget(budget)

    fun getAllTags(): LiveData<List<String>> = transactionDao.getTagsFromAllBudgets()

    /**
     * Changes a tag on every spend, past budgets included. Lunch and lunch count as the same one.
     * If [to] is a tag already, the two become one. Returns what [undoRename] needs.
     */
    suspend fun renameTag(from: String, to: String): RenamedTag {
        val old = transactionDao.getAllFromAllBudgets()
            .filter { it.type == TransactionType.SPENT && it.comment.trim().equals(from.trim(), ignoreCase = true) }
            .associate { it.uid to it.comment }
        transactionDao.setTags(old.mapValues { to.trim() })

        fun renamed(tag: String) = if (tag.trim().equals(from.trim(), ignoreCase = true)) to.trim() else tag

        return RenamedTag(
            tags = old,
            limits = changeTagLimits { it.renamed(from, to) },
            shopTags = changeText(shopTagsStoreKey) { text ->
                writeShopTags(readShopTags(text).map { it.copy(tag = renamed(it.tag)) })
            },
            favourites = changeText(favouritesStoreKey) { text ->
                writeFavourites(readFavourites(text).map { it.copy(comment = renamed(it.comment)) })
            },
            weekLimits = changeTagLimits(weekLimitsStoreKey) { it.renamed(from, to) },
            groups = changeText(tagGroupsStoreKey) { text ->
                writeGroups(readGroups(text).renamed(from, to))
            },
            looks = changeText(tagLooksStoreKey) { text -> writeTagLooks(readTagLooks(text).renamed(from, to)) },
        )
    }

    suspend fun undoRename(renamed: RenamedTag) {
        transactionDao.setTags(renamed.tags)
        changeTagLimits { renamed.limits }
        changeTagLimits(weekLimitsStoreKey) { renamed.weekLimits }
        changeText(shopTagsStoreKey) { renamed.shopTags }
        changeText(favouritesStoreKey) { renamed.favourites }
        changeText(tagGroupsStoreKey) { renamed.groups }
        changeText(tagLooksStoreKey) { renamed.looks }
    }

    fun getTagLooks() = context.budgetDataStore.data.map { readTagLooks(it[tagLooksStoreKey]) }

    suspend fun setTagLook(look: TagLook) {
        changeText(tagLooksStoreKey) { writeTagLooks(readTagLooks(it).with(look)) }
    }

    fun getTagGroups() = context.budgetDataStore.data.map { readGroups(it[tagGroupsStoreKey]) }

    suspend fun changeTagGroups(change: (List<TagGroup>) -> List<TagGroup>) {
        changeText(tagGroupsStoreKey) { writeGroups(change(readGroups(it))) }
    }

    fun getTagLimits() = context.budgetDataStore.data.map { TagLimits.read(it[tagLimitsStoreKey]) }

    fun getWeekLimits() = context.budgetDataStore.data.map { TagLimits.read(it[weekLimitsStoreKey]) }

    /** From Monday to Sunday, whatever budget the days are in. Null takes it off. */
    suspend fun setWeekLimit(tag: String, limit: BigDecimal?) {
        changeTagLimits(weekLimitsStoreKey) { it.with(tag, limit) }
    }

    // In the shop

    fun getShoppingList() = context.budgetDataStore.data.map { readThings(it[shoppingListStoreKey]) }

    suspend fun changeShoppingList(change: (List<String>) -> List<String>) {
        changeText(shoppingListStoreKey) { writeThings(change(readThings(it))) }
    }

    fun getPrices() = context.budgetDataStore.data.map { readPrices(it[pricesStoreKey]) }

    suspend fun rememberPrices(items: List<BasketItem>) {
        val today = getCurrentDateUseCase().toLocalDate()

        changeText(pricesStoreKey) { writePrices(readPrices(it).after(items, today)) }
    }

    fun getWishes() = context.budgetDataStore.data.map { readWishes(it[wishesStoreKey]) }

    suspend fun addWish(wish: Wish) = changeWishes { it + wish }

    /** Only one of them, if it's in there twice. */
    suspend fun removeWish(wish: Wish) = changeWishes { it - wish }

    private suspend fun changeWishes(change: (List<Wish>) -> List<Wish>) {
        changeText(wishesStoreKey) { writeWishes(change(readWishes(it))) }
    }

    /**
     * Reads and writes in one go, so two changes at once can't undo each other. Null takes it out.
     * Returns what was there before.
     */
    private suspend fun changeText(key: Preferences.Key<String>, change: (String?) -> String?): String? {
        var before: String? = null

        context.budgetDataStore.edit {
            before = it[key]
            val text = change(before)
            if (text == null) it.remove(key) else it[key] = text
        }

        return before
    }

    suspend fun deleteUnusedPhotos() = withContext(Dispatchers.IO) {
        SlipPhotos(context).deleteUnused(
            transactionDao.getAllFromAllBudgets().mapNotNull { it.photo }.toSet() +
                    // They can still come back
                    getBin().first().mapNotNull { it.transaction.photo }
        )
    }

    // Logging faster

    fun getShopTags() = context.budgetDataStore.data.map { readShopTags(it[shopTagsStoreKey]) }

    suspend fun changeShopTags(change: (List<ShopTag>) -> List<ShopTag>) {
        changeText(shopTagsStoreKey) { writeShopTags(change(readShopTags(it))) }
    }

    fun getFavourites() = context.budgetDataStore.data.map { readFavourites(it[favouritesStoreKey]) }

    suspend fun changeFavourites(change: (List<UsualSpend>) -> List<UsualSpend>) {
        changeText(favouritesStoreKey) { writeFavourites(change(readFavourites(it))) }
    }

    /** The newest spend with the same amount and tag, logged within a few minutes of this one. */
    fun findTwin(spend: Transaction): Transaction? = transactionDao.getAllNow(TransactionType.SPENT)
        .filter {
            it.value.compareTo(spend.value) == 0 &&
                    it.comment.trim().equals(spend.comment.trim(), ignoreCase = true) &&
                    abs(it.date.time - spend.date.time) <= JUST_NOW
        }
        .maxByOrNull { it.uid }

    /** What's left of a tag's limit, if this spend is the one that got it past 80%, or past all of it. */
    suspend fun nearLimit(spend: Transaction): NearLimit? {
        val today = getCurrentDateUseCase().toLocalDate()
        // The shortest one first, because that one is the most use today
        val ofTheWeek = getWeekLimits().first()[spend.comment]?.takeIf { isInWeekOf(today, spend) }?.let { limit ->
            val others = idsInOtherCurrencies()
            NearLimit(
                transactionDao.getAllFromAllBudgets()
                    .filter { it.periodId !in others && isInWeekOf(today, it) }
                    .spentOn(spend.comment),
                limit,
                isForWeek = true,
            )
        }
        val ofTheBudget = getTagLimits().first()[spend.comment]?.let {
            NearLimit(transactionDao.getAllNow(TransactionType.SPENT).spentOn(spend.comment), it)
        }

        return listOfNotNull(ofTheWeek, ofTheBudget).firstOrNull { it.isPassedBy(spend.value) }
    }

    // Deleted

    fun getBin() = context.budgetDataStore.data.map { readBin(it[binStoreKey]).stillThere(getCurrentDateUseCase()) }

    /** For what someone deleted, after it's gone. Not for changing a spend, which deletes the old one too. */
    suspend fun putInBin(rows: List<Transaction>) {
        val start = getStartPeriodDate().first()
        val now = getCurrentDateUseCase()
        val uids = rows.map { it.uid }.toSet()

        changeText(binStoreKey) { text ->
            writeBin((readBin(text).without(uids) + rows.map { Binned(it, now, start) }).stillThere(now))
        }
    }

    /** It was put back some other way, like with Undo. */
    suspend fun takeOutOfBin(uids: Set<Int>) {
        changeText(binStoreKey) { writeBin(readBin(it).without(uids)) }
    }

    /** Back into the budget it came from. Returns false when that one is gone or waiting. */
    suspend fun putBack(binned: Binned): Boolean {
        val row = binned.transaction

        if (binned.budgetStart == getStartPeriodDate().first()) {
            addAll(listOf(row))
        } else {
            val period = withContext(Dispatchers.IO) { transactionDao.getAllPeriods() }
                .find { it.startDate == binned.budgetStart } ?: return false
            // What a past budget cost is added up from its rows
            transactionDao.insertAll(listOf(row.copy(periodId = period.uid).also { it.uid = row.uid }))
        }
        takeOutOfBin(setOf(row.uid))

        return true
    }

    // Several at once

    /** Also in past budgets. Returns the old ones, for [putBackTags]. */
    suspend fun setTags(uids: Set<Int>, tag: String): Map<Int, String> {
        val old = transactionDao.getAllFromAllBudgets()
            .filter { it.uid in uids && it.type == TransactionType.SPENT }
            .associate { it.uid to it.comment }

        transactionDao.setTags(old.mapValues { tag.trim() })

        return old
    }

    suspend fun putBackTags(tags: Map<Int, String>) = transactionDao.setTags(tags)

    /** Only from the current budget. Returns what was removed, and [addAll] puts it back. */
    suspend fun removeMany(uids: Set<Int>): List<Transaction> {
        val removed = uids.mapNotNull { transactionDao.getById(it) }.filter { it.periodId == null }

        removeAll(removed.map { it.uid })

        return removed
    }

    // No-spend days

    /** How many days without spending to go for, in every budget. Null when it's off. */
    fun getNoSpendTarget() = context.budgetDataStore.data.map { it[noSpendTargetStoreKey]?.toInt() }

    suspend fun setNoSpendTarget(days: Int?) {
        changeText(noSpendTargetStoreKey) { days?.toString() }
    }

    fun getBankAccount() = context.budgetDataStore.data.map { BankAccount.read(it[bankAccountStoreKey]) }

    suspend fun setBankAccount(account: BankAccount) {
        changeText(bankAccountStoreKey) { account.write() }
    }

    // Goals

    /** How far every goal is, for places outside the app. */
    suspend fun goalsNow(): List<GoalProgress> = withContext(Dispatchers.IO) {
        val currency = getCurrency().first()
        val others = idsInOtherCurrencies()
        val rows = transactionDao.getAllFromAllBudgets().filter { it.periodId !in others }

        getGoals().first().map { progressOf(it, rows, currency, emptyList(), getCurrentDateUseCase().toLocalDate()) }
    }

    fun getGoals() = context.budgetDataStore.data.map { readGoals(it[goalsStoreKey]) }

    suspend fun changeGoals(change: (List<Goal>) -> List<Goal>) {
        changeText(goalsStoreKey) { writeGoals(change(readGoals(it))) }
    }

    /**
     * Sets money aside for a goal. It comes off every day left and not off today, like a bill that
     * was added. Returns what [skipBill] needs to undo it.
     */
    suspend fun putInGoal(goal: Goal, amount: BigDecimal): Int {
        // With a time, so it isn't taken for the bill with the same name that goes off today
        val row = Transaction(TransactionType.BILL, amount, Date(roundToDay(getCurrentDateUseCase()).time + HOUR), goal.name)
        val uid = transactionDao.insertAll(listOf(row)).single().toInt()

        spreadSpending(amount)

        return uid
    }

    // Money between people

    fun getDebts() = context.budgetDataStore.data.map { readDebts(it[debtsStoreKey]) }

    suspend fun changeDebts(change: (List<Debt>) -> List<Debt>) {
        changeText(debtsStoreKey) { writeDebts(change(readDebts(it))) }
    }

    /** Pays back all or a part. With [log], the budget gets the money, or spends it. Null when it's gone already. */
    suspend fun payBack(debt: Debt, amount: BigDecimal, log: Boolean): PaidBack? {
        var wasThere = false
        val after = debt.minus(amount)

        changeDebts { debts ->
            wasThere = debt in debts
            if (wasThere) debts.flatMap { if (it === debts.first { same -> same == debt }) listOfNotNull(after) else listOf(it) }
            else debts
        }
        if (!wasThere) return null

        val logged = if (!log) emptyList() else addAll(
            listOf(
                Transaction(
                    type = if (debt.isMine) TransactionType.SPENT else TransactionType.MONEY_IN,
                    value = amount,
                    date = getCurrentDateUseCase(),
                    comment = context.getString(
                        if (debt.isMine) R.string.owed_note_mine else R.string.owed_note_theirs, debt.person,
                    ),
                )
            )
        )

        return PaidBack(debt, after, logged)
    }

    suspend fun undoPayBack(paid: PaidBack) {
        changeDebts { (if (paid.after == null) it else it - paid.after) + paid.before }
        removeAll(paid.logged)
    }

    // Bills

    fun getBills() = context.budgetDataStore.data.map { readBills(it[billsStoreKey]) }

    /** What the current budget set aside for bills, one for every time a bill goes off. */
    fun getSetAside(): LiveData<List<Transaction>> = transactionDao.getAll(TransactionType.BILL)

    /** What goes off in these days, this budget and what comes after it. */
    suspend fun billsBetween(from: LocalDate, to: LocalDate): List<Transaction> = withContext(Dispatchers.IO) {
        val finish = getFinishPeriodDate().first()?.toLocalDate()?.takeIf { isBudgetRunning() } ?: from.minusDays(1)

        // In this budget, one may be skipped
        transactionDao.getAllNow(TransactionType.BILL).filter { it.date.toLocalDate() in from..minOf(to, finish) } +
                getBills().first().toSetAside(maxOf(from, finish.plusDays(1)), to)
    }

    private suspend fun changeBills(change: (List<Bill>) -> List<Bill>) {
        changeText(billsStoreKey) { writeBills(change(readBills(it))) }
    }

    /**
     * Keeps the bill for this budget and the ones after it. What it costs from today up to the end
     * of this budget is set aside, apart from the days in [except].
     */
    suspend fun addBill(bill: Bill, except: Set<LocalDate> = emptySet()) {
        val today = getCurrentDateUseCase().toLocalDate()

        changeBills { bills ->
            // One that went off once and is over would only keep its name from being used again
            bills.filter { it.next(today) != null && !it.name.equals(bill.name, ignoreCase = true) } + bill
        }

        val finish = getFinishPeriodDate().first()?.toLocalDate()

        if (finish == null || !isBudgetRunning()) return

        setAside(listOf(bill).toSetAside(today, finish).filter { it.date.toLocalDate() !in except })
    }

    /** What already went off stays. Returns what was given back, for [putBackBill]. */
    suspend fun removeBill(bill: Bill): List<Transaction> {
        changeBills { bills -> bills.filter { it.name != bill.name } }

        if (!isBudgetRunning()) return emptyList()

        val today = roundToDay(getCurrentDateUseCase())
        val rows = transactionDao.getAllNow(TransactionType.BILL)
            .filter { it.comment == bill.name && it.date >= today }
            // What was put in a goal with the same name isn't from this bill
            .filter { it.date == roundToDay(it.date) }

        giveBack(rows)

        return rows
    }

    suspend fun putBackBill(bill: Bill, rows: List<Transaction>) {
        changeBills { bills -> bills.filter { it.name != bill.name } + bill }
        setAside(rows)
    }

    /** A time the old one was skipped stays skipped. */
    suspend fun replaceBill(old: Bill, new: Bill) {
        val today = getCurrentDateUseCase().toLocalDate()
        val finish = getFinishPeriodDate().first()?.toLocalDate() ?: today
        val kept = removeBill(old).map { it.date.toLocalDate() }

        addBill(new.after(old, today), except = if (isBudgetRunning()) old.between(today, finish).toSet() - kept.toSet() else emptySet())
    }

    /** It doesn't go off this time, so its money can be spent. [setAside] undoes it. */
    suspend fun skipBill(uid: Int) {
        // Read again, or tapping twice would give the money back twice
        val row = transactionDao.getById(uid) ?: return

        if (row.type == TransactionType.BILL && row.periodId == null) giveBack(listOf(row))
    }

    suspend fun setAside(rows: List<Transaction>) {
        if (rows.isEmpty()) return

        transactionDao.insert(*rows.toTypedArray())
        spreadSpending(rows.total())
    }

    private suspend fun giveBack(rows: List<Transaction>) {
        if (rows.isEmpty()) return

        transactionDao.deleteAll(rows.map { it.uid })
        spreadSpending(rows.total().negate())
    }

    /** For when the daily amount is worked out from it straight after, or doesn't matter any more. */
    private suspend fun changeSetAside(add: List<Transaction>, drop: List<Transaction>) {
        if (add.isEmpty() && drop.isEmpty()) return

        transactionDao.insert(*add.toTypedArray())
        transactionDao.deleteAll(drop.map { it.uid })
        addToSpent(add.total() - drop.total())
    }

    private suspend fun addToSpent(amount: BigDecimal) {
        context.budgetDataStore.edit {
            it[spentStoreKey] = ((it[spentStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO) + amount).toString()
        }
    }

    // Takes it from every day left, today included. Negative gives it back.
    private suspend fun spreadSpending(amount: BigDecimal) {
        val share = shareForToday(amount)

        context.budgetDataStore.edit {
            it[spentStoreKey] =
                ((it[spentStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO) + amount).toString()
            it[dailyBudgetStoreKey] =
                ((it[dailyBudgetStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO) - share).toString()
        }

        if (share.signum() != 0) {
            updateLastValue(TransactionType.SET_DAILY_BUDGET, getDailyBudget().first())
        }
    }

    /** For every budget, until it's changed. Null takes it off. */
    suspend fun setTagLimit(tag: String, limit: BigDecimal?) {
        changeTagLimits { it.with(tag, limit) }
    }

    /** Reads and writes in one go, so two changes at once can't undo each other. Returns the old ones. */
    private suspend fun changeTagLimits(
        key: Preferences.Key<String> = tagLimitsStoreKey,
        change: (TagLimits) -> TagLimits,
    ): TagLimits {
        var before = TagLimits()

        context.budgetDataStore.edit {
            before = TagLimits.read(it[key])
            val text = change(before).write()
            if (text == null) it.remove(key) else it[key] = text
        }

        return before
    }

    fun getBudget() = context.budgetDataStore.data.map {
        (it[budgetStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO).setScale(2)
    }

    fun getSpent() = context.budgetDataStore.data.map {
        (it[spentStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO).setScale(2)
    }

    fun getDailyBudget() = context.budgetDataStore.data.map {
        (it[dailyBudgetStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO).setScale(2)
    }

    fun getSpentFromDailyBudget() = context.budgetDataStore.data.map {
        (it[spentFromDailyBudgetStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO).setScale(2)
    }

    fun getStartPeriodDate() = context.budgetDataStore.data.map {
        it[startPeriodDateStoreKey]?.let { value -> Date(value) } ?: getCurrentDateUseCase()
    }

    fun getFinishPeriodDate() = context.budgetDataStore.data.map {
        it[finishPeriodDateStoreKey]?.let { value -> Date(value) }
    }

    fun getFinishPeriodActualDate() = context.budgetDataStore.data.map {
        it[finishPeriodActualDateStoreKey]?.let { value -> Date(value) }
    }

    fun getLastChangeDailyBudgetDate() = context.budgetDataStore.data.map {
        it[lastChangeDailyBudgetDateStoreKey]?.let { value -> Date(value) }
    }

    fun getCurrency() = context.budgetDataStore.data.map {
        it[currencyStoreKey]?.let { value ->
            ExtendCurrency.getInstance(value)
        } ?: ExtendCurrency(value = null, type = ExtendCurrency.Type.NONE)
    }

    fun getRestedBudgetDistributionMethod() = context.budgetDataStore.data.map { it ->
        it[restedBudgetDistributionMethodStoreKey]?.let {
            RestedBudgetDistributionMethod.valueOf(it)
        } ?: RestedBudgetDistributionMethod.ASK
    }

    fun getHideOverspendingWarn() = context.budgetDataStore.data.map {
        it[hideOverspendingWarnStoreKey] ?: false
    }


    suspend fun changeDisplayCurrency(currency: ExtendCurrency) {
        context.budgetDataStore.edit {
            it[currencyStoreKey] = currency.value ?: ""
        }
    }

    suspend fun changeRestedBudgetDistributionMethod(method: RestedBudgetDistributionMethod) {
        context.budgetDataStore.edit {
            it[restedBudgetDistributionMethodStoreKey] = method.toString()
        }
    }

    suspend fun hideOverspendingWarn(hide: Boolean) {
        context.budgetDataStore.edit {
            it[hideOverspendingWarnStoreKey] = hide
        }
    }

    // Keeps the current budget in history, so a new one can start
    private suspend fun closeCurrentBudget() {
        if (transactionDao.count() == 0) return

        val now = getCurrentDateUseCase()
        val finishDate = getFinishPeriodDate().first() ?: now
        val actualFinishDate = getFinishPeriodActualDate().first()
        val isFinished = actualFinishDate != null || finishDate <= now

        // Still being set up: nothing logged yet and time left, so there's nothing to remember
        if (!isFinished && HISTORY_TYPES.all { transactionDao.getLast(it) == null }) {
            transactionDao.deleteCurrent()
            return
        }

        giveBackBuffer()

        // Those bills are for the next budget
        if (!isFinished) dropBillsAfter(now)

        transactionDao.closeCurrent(
            BudgetPeriod(
                amount = getBudget().first(),
                currency = getCurrency().first().value,
                startDate = getStartPeriodDate().first(),
                finishDate = finishDate,
                actualFinishDate = actualFinishDate ?: now.takeIf { !isFinished },
            )
        )
    }

    private suspend fun dropBillsAfter(day: Date) = changeSetAside(
        add = emptyList(),
        drop = transactionDao.getAllNow(TransactionType.BILL)
            .filter { it.date.toLocalDate() > day.toLocalDate() },
    )

    /** [start] is for when the money came in some days ago. Those days are over, so what's left is for today and on. */
    suspend fun setBudget(newBudget: BigDecimal, newFinishDate: Date, start: LocalDate? = null) {
        val oldFinishDate = getFinishPeriodDate().first()
        val now = getCurrentDateUseCase()
        val isEarlier = start != null && start < now.toLocalDate()

        stopTracking()
        startBudget(newBudget, newFinishDate, if (isEarlier) start!!.toDate() else now)
        if (isEarlier) setDailyBudget(whatBudgetForDay())
        updateRepeatDates(oldFinishDate)
    }

    /**
     * Starts a budget the way it was planned. The bills set themselves aside, like for any new budget, and
     * the [buffer] is what every budget keeps back from now on.
     */
    suspend fun startPayday(amount: BigDecimal, lastDay: Date, buffer: BigDecimal?, goals: List<Pair<Goal, BigDecimal>>) {
        // First, so the new budget starts with it
        changeText(bufferStoreKey) { buffer?.toPlainString() }
        setBudget(amount, lastDay)
        goals.forEach { (goal, forGoal) -> putInGoal(goal, forGoal) }
    }

    // More than one budget

    fun getParked() = context.budgetDataStore.data.map { readParked(it[parkedStoreKey]) }

    /** Empty when it has none. */
    fun getBudgetName() = context.budgetDataStore.data.map { it[budgetNameStoreKey].orEmpty() }

    suspend fun setBudgetName(name: String) {
        changeText(budgetNameStoreKey) { name.trim().ifEmpty { null } }
    }

    /** With their transactions, to search and add up like past ones. */
    fun getParkedBudgets(): Flow<List<PastBudget>> = combine(
        getParked(), transactionDao.getParked().asFlow(),
    ) { parked, rows -> parked.mapNotNull { it.asPastBudget(rows) } }

    /** Starts one next to this one, in the same currency. This one waits, just as it is. */
    suspend fun addBudget(name: String, amount: BigDecimal, lastDay: Date) {
        val currency = context.budgetDataStore.data.first()[currencyStoreKey]
        val ids = getParked().first().map { it.id } + currentBudgetId()

        // Dates and amounts from the start. Screens that are open behind this one can't do without.
        val today = roundToDay(getCurrentDateUseCase()).time
        val values = mutableMapOf<Preferences.Key<*>, Any>(
            Pair(budgetStoreKey, amount.toPlainString()),
            Pair(spentStoreKey, "0"),
            Pair(dailyBudgetStoreKey, "0"),
            Pair(spentFromDailyBudgetStoreKey, "0"),
            Pair(lastChangeDailyBudgetDateStoreKey, today),
            Pair(startPeriodDateStoreKey, today),
            Pair(finishPeriodDateStoreKey, roundToDay(lastDay).time + DAY - 1000),
        )
        if (currency != null) values[currencyStoreKey] = currency

        switchTo(ParkedBudget(ids.max() + 1, name.trim(), values), keepThisOne = true)
        setBudget(amount, lastDay)
    }

    suspend fun goToBudget(id: Int) {
        getParked().first().find { it.id == id }?.let { switchTo(it, keepThisOne = true) }
    }

    /** Files this one under the past budgets, and goes on with another. */
    suspend fun closeAndGoTo(id: Int) {
        val next = getParked().first().find { it.id == id } ?: return

        closeCurrentBudget()
        switchTo(next, keepThisOne = false)
    }

    private suspend fun currentBudgetId() = context.budgetDataStore.data.first()[budgetIdStoreKey] ?: 1

    private suspend fun switchTo(next: ParkedBudget, keepThisOne: Boolean) {
        val id = currentBudgetId()
        // One without anything in it is gone when it's left
        val isKept = keepThisOne && withContext(Dispatchers.IO) { transactionDao.count() } > 0

        context.budgetDataStore.edit {
            val others = readParked(it[parkedStoreKey]).filter { other -> other.id != next.id }
            val parked = if (!isKept) others else
                others + ParkedBudget(id, it[budgetNameStoreKey].orEmpty(), valuesOf(it))

            it.putValues(next.values)
            val text = writeParked(parked.sortedBy { other -> other.id })
            if (text == null) it.remove(parkedStoreKey) else it[parkedStoreKey] = text
            if (next.name.isEmpty()) it.remove(budgetNameStoreKey) else it[budgetNameStoreKey] = next.name
            it[budgetIdStoreKey] = next.id
            it[switchingStoreKey] = "${if (isKept) -id else ""}:${next.rowsId}"
        }
        finishSwitch()
    }

    /**
     * The figures and the transactions are in two places that can't change together. If the app was
     * stopped in between, this does the other half. Call it before anything else looks at the budget.
     */
    suspend fun finishSwitch() {
        val (from, to) = (context.budgetDataStore.data.first()[switchingStoreKey] ?: return).split(":")

        withContext(Dispatchers.IO) { transactionDao.swapBudgets(from.toIntOrNull(), to.toInt()) }
        context.budgetDataStore.edit { it.remove(switchingStoreKey) }
    }

    /** The ids of every budget with another currency, past and waiting. */
    private suspend fun idsInOtherCurrencies(): Set<Int> {
        val currency = getCurrency().first()

        return (transactionDao.getAllPeriods().map { it.uid to it.currency } +
                getParked().first().map { it.rowsId to it.currency })
            .filter { (_, other) -> ExtendCurrency.getInstance(other) != currency }
            .map { (id, _) -> id }
            .toSet()
    }

    fun isJustTracking() = context.budgetDataStore.data.map { it[justTrackStoreKey] ?: false }

    /**
     * A budget of nothing for the rest of the month, that starts again every month. Spends, tags and
     * the past work like in any other, and every day gets nothing. Giving it an amount makes it a real one.
     */
    suspend fun startTracking() {
        val today = getCurrentDateUseCase().toLocalDate()

        // First, because the days are worked out while it starts
        context.budgetDataStore.edit { it[justTrackStoreKey] = true }
        setRepeat(Repeat.Monthly(1))
        startBudget(BigDecimal.ZERO, today.withDayOfMonth(today.lengthOfMonth()).toDate(), getCurrentDateUseCase())
    }

    private suspend fun stopTracking() {
        if (!isJustTracking().first()) return

        context.budgetDataStore.edit {
            it.remove(justTrackStoreKey)
            // Nobody asked for the new budget to start again by itself
            it.remove(repeatStoreKey)
        }
    }

    /** [carriedOver] comes on top of [amount]. It's negative when the last budget was overspent. */
    private suspend fun startBudget(
        amount: BigDecimal,
        newFinishDate: Date,
        startDate: Date,
        carriedOver: BigDecimal = BigDecimal.ZERO,
    ) {
        closeCurrentBudget()

        context.budgetDataStore.edit {
            it[budgetStoreKey] = (amount + carriedOver).toString()
            it[spentStoreKey] = BigDecimal.ZERO.toString()
            it[dailyBudgetStoreKey] = BigDecimal.ZERO.toString()
            it[spentFromDailyBudgetStoreKey] = BigDecimal.ZERO.toString()
            it[lastChangeDailyBudgetDateStoreKey] = roundToDay(startDate).time
            it[startPeriodDateStoreKey] = roundToDay(startDate).time
            it[finishPeriodDateStoreKey] = Date(roundToDay(newFinishDate).time + DAY - 1000).time
            it.remove(finishPeriodActualDateStoreKey)

            Log.d(
                "SpendsRepository",
                "Set budget ["
                        + "budget: ${it[budgetStoreKey]} "
                        + "start date: ${Date(it[startPeriodDateStoreKey]!!)} "
                        + "finish date: ${Date(it[finishPeriodDateStoreKey]!!)}"
                        + "]"
            )
        }

        transactionDao.insert(Transaction(TransactionType.INCOME, amount, startDate))
        if (carriedOver.signum() != 0) {
            transactionDao.insert(
                Transaction(
                    TransactionType.MONEY_IN,
                    carriedOver,
                    startDate,
                    context.getString(
                        if (carriedOver.signum() > 0) R.string.carried_over else R.string.overspent_before
                    ),
                )
            )
        }

        changeSetAside(
            add = getBills().first().toSetAside(startDate.toLocalDate(), newFinishDate.toLocalDate()) +
                    listOfNotNull(
                        getBuffer().first()
                            // There's nothing to keep it from
                            ?.takeIf { !isJustTracking().first() }
                            ?.let { Transaction(TransactionType.KEPT, it, startDate) }
                    ),
            drop = emptyList(),
        )

        setDailyBudget(whatBudgetForDay(day = startDate), startDate)

        hideOverspendingWarn(false)
    }

    // Repeating

    fun getRepeat() = context.budgetDataStore.data.map { Repeat.parse(it[repeatStoreKey]) }

    /** Whether what's left of a budget, or what was overspent, goes to the next one. */
    fun isRepeatWithRest() = context.budgetDataStore.data.map { it[repeatWithRestStoreKey] ?: false }

    suspend fun setRepeat(repeat: Repeat?) {
        context.budgetDataStore.edit {
            if (repeat == null) it.remove(repeatStoreKey) else it[repeatStoreKey] = repeat.toString()
        }
    }

    suspend fun setRepeatWithRest(on: Boolean) {
        context.budgetDataStore.edit { it[repeatWithRestStoreKey] = on }
    }

    // A budget with new dates repeats from those. With the same dates nothing changes, or a budget that
    // starts on the 31st would start on the 28th for good after an edit in February.
    private suspend fun updateRepeatDates(oldFinishDate: Date?) {
        val repeat = getRepeat().first() ?: return

        if (oldFinishDate == getFinishPeriodDate().first()) return

        setRepeat(
            repeat.forDates(
                getStartPeriodDate().first().toLocalDate(),
                getFinishPeriodDate().first()!!.toLocalDate(),
            )
        )
    }

    /** What a repeated budget starts with: this one, without the money that came in along the way. */
    suspend fun amountToRepeat(): BigDecimal = withContext(Dispatchers.IO) {
        getBudget().first() - transactionDao.getAllFromAllBudgets()
            .filter { it.periodId == null && it.type == TransactionType.MONEY_IN }
            .fold(BigDecimal.ZERO) { sum, it -> sum + it.value }
    }

    /**
     * Starts the next budget when this one is over and repeats. It starts on the day it should have,
     * even if the app is opened later. Budgets that came and went unopened are skipped.
     * Returns false when there was nothing to start.
     */
    suspend fun startNextBudget(): Boolean {
        val repeat = getRepeat().first() ?: return false
        val finish = getFinishPeriodDate().first()?.toLocalDate() ?: return false
        val today = getCurrentDateUseCase().toLocalDate()

        if (today <= finish) return false

        giveBackBuffer()
        val amount = amountToRepeat()
        val isTracking = isJustTracking().first()
        val rest = if (isRepeatWithRest().first() && !isTracking) howMuchBudgetRest() else BigDecimal.ZERO

        // Nothing sensible to start with, so it's better to ask
        if (!isTracking && (amount.signum() <= 0 || (amount + rest).signum() <= 0)) return false

        val start = generateSequence(finish.plusDays(1)) { repeat.lastDay(it).plusDays(1) }
            .first { repeat.lastDay(it) >= today }

        startBudget(
            amount = if (isTracking) BigDecimal.ZERO else amount,
            newFinishDate = repeat.lastDay(start).toDate(),
            startDate = if (start == today) getCurrentDateUseCase() else start.toDate(),
            carriedOver = rest,
        )

        return true
    }

    suspend fun changeBudget(newBudget: BigDecimal, newFinishDate: Date) {
        val difference = newBudget - getBudget().first()
        val oldFinishDate = getFinishPeriodDate().first()
        val lastDay = (getFinishPeriodActualDate().first() ?: oldFinishDate)?.toLocalDate()

        stopTracking()
        context.budgetDataStore.edit {
            it[budgetStoreKey] = newBudget.toString()
            it[lastChangeDailyBudgetDateStoreKey] = roundToDay(getCurrentDateUseCase()).time
            it[finishPeriodDateStoreKey] = Date(roundToDay(newFinishDate).time + DAY - 1000).time
            it.remove(finishPeriodActualDateStoreKey)

            Log.d(
                "SpendsRepository",
                "Change budget ["
                        + "budget: ${it[budgetStoreKey]} "
                        + "start date: ${Date(it[startPeriodDateStoreKey]!!)} "
                        + "finish date: ${Date(it[finishPeriodDateStoreKey]!!)}"
                        + "]"
            )
        }

        addTopUp(difference)

        if (lastDay != null) {
            val (add, drop) = billsForNewLastDay(
                bills = getBills().first(),
                setAside = transactionDao.getAllNow(TransactionType.BILL),
                from = lastDay,
                to = newFinishDate.toLocalDate(),
            )
            changeSetAside(add, drop)
        }

        updateDailyBudget(whatBudgetForDay())
        updateRepeatDates(oldFinishDate)
    }

    // Changes on the same day count as one, so correcting a typo leaves nothing behind
    private fun addTopUp(difference: BigDecimal) {
        if (difference.signum() == 0) return

        val now = getCurrentDateUseCase()
        val last = transactionDao.getLast(TransactionType.TOP_UP)

        if (last == null || !isSameDay(last.date, now)) {
            transactionDao.insert(Transaction(TransactionType.TOP_UP, difference, now))
            return
        }

        val total = last.value + difference

        if (total.signum() == 0) {
            transactionDao.deleteById(last.uid)
        } else {
            updateLastValue(TransactionType.TOP_UP, total)
        }
    }

    suspend fun finishBudget(finishDate: Date) {
        // They didn't go off yet, so that money is still there
        dropBillsAfter(finishDate)
        giveBackBuffer()

        context.budgetDataStore.edit {
            it[finishPeriodActualDateStoreKey] = finishDate.time

            Log.d(
                "SpendsRepository",
                "Finish budget ["
                        + "budget: ${it[budgetStoreKey]} "
                        + "start date: ${Date(it[startPeriodDateStoreKey]!!)} "
                        + "actual finish date: ${Date(it[finishPeriodActualDateStoreKey]!!)}"
                        + "finish date: ${Date(it[finishPeriodDateStoreKey]!!)}"
                        + "]"
            )
        }
    }

    suspend fun updateDailyBudget(newDailyBudget: BigDecimal) {
        context.budgetDataStore.edit {
            it[dailyBudgetStoreKey] = newDailyBudget.toString()
            it[lastChangeDailyBudgetDateStoreKey] = roundToDay(getCurrentDateUseCase()).time

            Log.d(
                "SpendsRepository",
                "Update daily budget ["
                        + "daily budget: ${it[dailyBudgetStoreKey]} "
                        + "spent: ${it[spentStoreKey]}"
                        + "]"
            )
        }

        updateLastValue(TransactionType.SET_DAILY_BUDGET, newDailyBudget)
    }

    private fun updateLastValue(type: TransactionType, value: BigDecimal) {
        val transaction = transactionDao.getLast(type) ?: return

        // copy() drops the uid, and without it the update matches nothing
        transactionDao.update(transaction.copy(value = value).also { it.uid = transaction.uid })
    }

    suspend fun setDailyBudget(newDailyBudget: BigDecimal, day: Date = getCurrentDateUseCase()) {
        context.budgetDataStore.edit {
            val spent: BigDecimal = it[spentStoreKey]?.toBigDecimal()!!
            val spentFromDailyBudget: BigDecimal =
                it[spentFromDailyBudgetStoreKey]?.toBigDecimal()!!

            it[dailyBudgetStoreKey] = newDailyBudget.toString()
            it[spentStoreKey] = (spent + spentFromDailyBudget).toString()
            it[lastChangeDailyBudgetDateStoreKey] = roundToDay(day).time
            it[spentFromDailyBudgetStoreKey] = BigDecimal.ZERO.toString()

            Log.d(
                "SpendsRepository",
                "Set daily budget ["
                        + "daily budget: ${it[dailyBudgetStoreKey]} "
                        + "spent: ${it[spentStoreKey]}"
                        + "]"
            )
        }

        transactionDao.insert(
            Transaction(
                TransactionType.SET_DAILY_BUDGET,
                newDailyBudget,
                day,
            )
        )
    }

    suspend fun whatBudgetForDay(
        excludeCurrentDay: Boolean = false,
        applyTodaySpends: Boolean = false,
        notCommittedSpent: BigDecimal = BigDecimal.ZERO,
        day: Date = getCurrentDateUseCase(),
    ): BigDecimal {
        if (isJustTracking().first()) return BigDecimal.ZERO

        val budget = getBudget().first()
        val spent = getSpent().first()
        val dailyBudget = getDailyBudget().first()
        val spentFromDailyBudget = getSpentFromDailyBudget().first()
        val finishPeriodDate =
            getFinishPeriodDate().first() ?: throw Exception("Finish period date is null")


        val restDays =
            countDays(finishPeriodDate, day) - if (excludeCurrentDay) 1 else 0
        var restBudget = budget - spent

        restBudget -= notCommittedSpent

        if (applyTodaySpends) {
            restBudget -= spentFromDailyBudget
        } else if (excludeCurrentDay) {
            restBudget -= dailyBudget
        }

        // The day this is for, and its part of every day from there to the end
        val forDay = day.toLocalDate().plusDays(if (excludeCurrentDay) 1 else 0)
        val shares = getDayShares().first()
        val whatBudgetForDay = (restBudget * shares.of(forDay))
            .divide(
                shares.between(forDay, finishPeriodDate.toLocalDate()).takeIf { it.signum() > 0 } ?: shares.of(forDay),
                2,
                RoundingMode.HALF_EVEN
            )

        Log.d(
            "SpendsRepository",
            "Check what budget for day ["
                    + "date: $day "
                    + "what budget for day: $whatBudgetForDay "
                    + "excludeCurrentDay: $excludeCurrentDay "
                    + "applyTodaySpends: $applyTodaySpends "
                    + "notCommittedSpent: $notCommittedSpent "
                    + "budget: $budget "
                    + "spent: $spent "
                    + "daily budget: $dailyBudget "
                    + "spent from daily budget: $spentFromDailyBudget "
                    + "rest budget: $restBudget "
                    + "rest days: $restDays"
                    + "]"
        )

        return whatBudgetForDay
    }

    suspend fun howMuchBudgetRest(): BigDecimal {
        val budget = getBudget().first()
        val spent = getSpent().first()
        val spentFromDailyBudget = getSpentFromDailyBudget().first()

        return budget - spent - spentFromDailyBudget
    }

    suspend fun howMuchNotSpent(
        excludeSkippedPart: Boolean = false,
    ): BigDecimal {
        val budget = getBudget().first()
        val spent = getSpent().first()
        val dailyBudget = getDailyBudget().first()
        val spentFromDailyBudget = getSpentFromDailyBudget().first()
        val finishPeriodDate =
            getFinishPeriodDate().first() ?: throw Exception("Finish period date is null")
        val lastChangeDailyBudgetDate =
            getLastChangeDailyBudgetDate().first() ?: getStartPeriodDate().first()


        val restDays = countDays(finishPeriodDate, getCurrentDateUseCase()).coerceAtLeast(0)
        val skippedDays = countDays(
            Date(min(getCurrentDateUseCase().time, finishPeriodDate.time)),
            lastChangeDailyBudgetDate
        ) - 1
        val shares = getDayShares().first()
        val today = getCurrentDateUseCase().toLocalDate()
        val finish = finishPeriodDate.toLocalDate()
        val lastDay = lastChangeDailyBudgetDate.toLocalDate()
        // Counted in shares, which are days as long as every day gets the same
        val skippedShares = shares.between(lastDay.plusDays(1), minOf(today, finish))
        // From the last day that was worked out up to yesterday
        val passedShares = shares.between(lastDay, minOf(today, finish).minusDays(1))
        val sharesLeft = shares.between(today, finish)
        val sharesSinceLastDay = shares.between(lastDay.plusDays(1), finish)

        var restBudget = budget - spent

        val howMuchNotSpent = if (restDays == 0) {
            restBudget - spentFromDailyBudget
        } else if (excludeSkippedPart) {
            restBudget
                .minus((dailyBudget * passedShares).divide(shares.of(lastDay), 2, RoundingMode.HALF_EVEN))
                .divide(
                    sharesLeft.coerceAtLeast(BigDecimal.ONE),
                    2,
                    RoundingMode.HALF_EVEN,
                )
                .multiply(skippedShares)
                .setScale(2, RoundingMode.HALF_EVEN)
                .plus(dailyBudget - spentFromDailyBudget)
        } else {
            restBudget
                .minus(dailyBudget)
                .divide(
                    sharesSinceLastDay.coerceAtLeast(BigDecimal.ONE),
                    2,
                    RoundingMode.HALF_EVEN,
                )
                .multiply(skippedShares)
                .setScale(2, RoundingMode.HALF_EVEN)
                .plus(dailyBudget - spentFromDailyBudget)
        }

        Log.d(
            "SpendsRepository",
            "How much not spent check ["
                    + "how much not spent: $howMuchNotSpent "
                    + "rest budget: $restBudget "
                    + "restDays: $restDays "
                    + "skippedDays: $skippedDays "
                    + "lastChangeDailyBudgetDate: $lastChangeDailyBudgetDate "
                    + "getCurrentDateUseCase: ${getCurrentDateUseCase()} "
                    + "dailyBudget: $dailyBudget "
                    + "spentFromDailyBudget: $spentFromDailyBudget "
                    + "]"
        )

        return howMuchNotSpent
    }

    suspend fun nextDayBudget(
        excludeSkippedPart: Boolean = false,
    ): BigDecimal {
        val budget = getBudget().first()
        val spent = getSpent().first()
        val dailyBudget = getDailyBudget().first()
        val spentFromDailyBudget = getSpentFromDailyBudget().first()
        val finishPeriodDate =
            getFinishPeriodDate().first() ?: throw Exception("Finish period date is null")
        val lastChangeDailyBudgetDate =
            getLastChangeDailyBudgetDate().first() ?: getStartPeriodDate().first()


        val restDays = countDays(finishPeriodDate, getCurrentDateUseCase()).coerceAtLeast(0)
        val skippedDays = countDays(
            Date(min(getCurrentDateUseCase().time, finishPeriodDate.time)),
            lastChangeDailyBudgetDate
        ) - 1
        val shares = getDayShares().first()
        val today = getCurrentDateUseCase().toLocalDate()
        val finish = finishPeriodDate.toLocalDate()
        val lastDay = lastChangeDailyBudgetDate.toLocalDate()
        // Counted in shares, which are days as long as every day gets the same
        val skippedShares = shares.between(lastDay.plusDays(1), minOf(today, finish))
        // From the last day that was worked out up to yesterday
        val passedShares = shares.between(lastDay, minOf(today, finish).minusDays(1))
        val sharesLeft = shares.between(today, finish)
        val sharesSinceLastDay = shares.between(lastDay.plusDays(1), finish)

        var restBudget = budget - spent

        val nextDailyBudget = if (restDays == 0) {
            restBudget - spentFromDailyBudget
        } else if (excludeSkippedPart) {
            restBudget
                .minus((dailyBudget * passedShares).divide(shares.of(lastDay), 2, RoundingMode.HALF_EVEN))
                .divide(
                    sharesLeft.coerceAtLeast(BigDecimal.ONE),
                    2,
                    RoundingMode.HALF_EVEN,
                )
                .multiply(shares.of(today))
                .setScale(2, RoundingMode.HALF_EVEN)
        } else {
            restBudget
                .minus(dailyBudget)
                .divide(
                    sharesSinceLastDay.coerceAtLeast(BigDecimal.ONE),
                    2,
                    RoundingMode.HALF_EVEN,
                )
                .multiply(shares.of(today))
                .setScale(2, RoundingMode.HALF_EVEN)
        }

        Log.d(
            "SpendsRepository",
            "Next day budget ["
                    + "next daily budget: $nextDailyBudget "
                    + "rest budget: $restBudget "
                    + "restDays: $restDays "
                    + "skippedDays: $skippedDays "
                    + "lastChangeDailyBudgetDate: $lastChangeDailyBudgetDate "
                    + "getCurrentDateUseCase: ${getCurrentDateUseCase()} "
                    + "dailyBudget: $dailyBudget "
                    + "spentFromDailyBudget: $spentFromDailyBudget "
                    + "]"
        )

        return nextDailyBudget
    }

    /**
     * What [amount] adds to today when it's spread over the days left, today included.
     * Nothing if today's amount isn't worked out yet: that will share it out by itself.
     */
    suspend fun shareForToday(amount: BigDecimal): BigDecimal {
        val now = getCurrentDateUseCase()
        val lastChange = getLastChangeDailyBudgetDate().first() ?: return BigDecimal.ZERO
        val finishDate = getFinishPeriodDate().first() ?: return BigDecimal.ZERO

        if (!isSameDay(lastChange, now) || isJustTracking().first()) return BigDecimal.ZERO

        return shareOf(amount, now.toLocalDate(), finishDate.toLocalDate(), getDayShares().first())
    }

    private fun shareOf(amount: BigDecimal, day: LocalDate, finish: LocalDate, shares: DayShares): BigDecimal =
        (amount * shares.of(day)).divide(
            shares.between(day, finish).takeIf { it.signum() > 0 } ?: shares.of(day),
            2,
            RoundingMode.HALF_EVEN,
        )

    /** What one share of the days after today gets, if nothing more is spent today. */
    suspend fun perShareAfterToday(): BigDecimal {
        val tomorrow = getCurrentDateUseCase().toLocalDate().plusDays(1)
        val finish = getFinishPeriodDate().first()?.toLocalDate() ?: return BigDecimal.ZERO
        val left = getBudget().first() - getSpent().first() - getSpentFromDailyBudget().first()

        return left.divide(
            getDayShares().first().between(tomorrow, finish).coerceAtLeast(BigDecimal.ONE), 2, RoundingMode.HALF_EVEN,
        )
    }

    // Days that aren't the same

    fun getDayShares() = context.budgetDataStore.data.map { DayShares.read(it[weekendShareStoreKey]) }

    /** Works out today again, if there's a budget. */
    suspend fun setWeekendShare(share: BigDecimal) {
        changeText(weekendShareStoreKey) { share.takeIf { it > BigDecimal.ONE }?.toPlainString() }

        val workedOut = getLastChangeDailyBudgetDate().first() ?: return
        if (isBudgetRunning() && isSameDay(workedOut, getCurrentDateUseCase())) updateDailyBudget(whatBudgetForDay())
    }

    // Kept back

    /** What every new budget keeps back. Null when nothing is. */
    fun getBuffer() = context.budgetDataStore.data.map { it[bufferStoreKey]?.toBigDecimal() }

    /** What's left of it in this budget. At most one. */
    fun getKept(): LiveData<List<Transaction>> = transactionDao.getAll(TransactionType.KEPT)

    /** For this budget too, when there is one. What was used already comes back in. */
    suspend fun setBuffer(amount: BigDecimal?) {
        changeText(bufferStoreKey) { amount?.toPlainString() }
        if (!isBudgetRunning() || isJustTracking().first()) return

        val before = transactionDao.getAllNow(TransactionType.KEPT)
        transactionDao.deleteAll(before.map { it.uid })
        if (amount != null) transactionDao.insert(Transaction(TransactionType.KEPT, amount, getCurrentDateUseCase()))
        spreadSpending((amount ?: BigDecimal.ZERO) - before.total())
    }

    /** Gives it to today, because that's when the surprise is. Negative puts it back. */
    suspend fun useBuffer(amount: BigDecimal) {
        val kept = transactionDao.getAllNow(TransactionType.KEPT)
        val left = kept.total() - amount
        if (left.signum() < 0) return

        transactionDao.deleteAll(kept.map { it.uid })
        if (left.signum() > 0) transactionDao.insert(Transaction(TransactionType.KEPT, left, getCurrentDateUseCase()))

        val isWorkedOut = getLastChangeDailyBudgetDate().first()?.let { isSameDay(it, getCurrentDateUseCase()) } == true
        addToSpent(amount.negate())
        // Otherwise it's in what the new day is worked out from
        if (isWorkedOut) {
            context.budgetDataStore.edit {
                it[dailyBudgetStoreKey] = ((it[dailyBudgetStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO) + amount).toString()
            }
            updateLastValue(TransactionType.SET_DAILY_BUDGET, getDailyBudget().first())
        }
    }

    /** At the end of a budget it's just money that's left. Safe to call again. */
    suspend fun giveBackBuffer() = changeSetAside(
        add = emptyList(),
        drop = transactionDao.getAllNow(TransactionType.KEPT),
    )

    // Adds to today's amount instead of working it out again, to keep what was carried over to today
    private suspend fun addToBudget(amount: BigDecimal) {
        val share = shareForToday(amount)

        context.budgetDataStore.edit {
            it[budgetStoreKey] =
                ((it[budgetStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO) + amount).toString()
            it[dailyBudgetStoreKey] =
                ((it[dailyBudgetStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO) + share).toString()
        }

        if (share.signum() != 0) {
            updateLastValue(TransactionType.SET_DAILY_BUDGET, getDailyBudget().first())
        }
    }

    /** Logs a spend, or money in. */
    suspend fun addSpent(newTransaction: Transaction) {
        if (newTransaction.type == TransactionType.MONEY_IN) {
            transactionDao.insert(newTransaction)
            addToBudget(newTransaction.value)
            return
        }

        this.transactionDao.insert(newTransaction)

        val shares = getDayShares().first()

        if (newTransaction.isSpread || isEarlierWhileTracking(newTransaction)) {
            spreadSpending(newTransaction.value)
            return
        }

        context.budgetDataStore.edit {
            try {
                if (isSameDay(newTransaction.date, getCurrentDateUseCase())) {
                    val spentFromDailyBudget = it[spentFromDailyBudgetStoreKey]?.toBigDecimal()!!
                    it[spentFromDailyBudgetStoreKey] =
                        (spentFromDailyBudget + newTransaction.value).toString()
                } else {
                    val finishPeriodDate =
                        it[finishPeriodDateStoreKey]?.let { value -> Date(value) }!!
                    val dailyBudget = it[dailyBudgetStoreKey]?.toBigDecimal()!!
                    val spent = it[spentStoreKey]?.toBigDecimal()!!

                    val spreadDeltaSpentPerRestDays = shareOf(
                        newTransaction.value,
                        getCurrentDateUseCase().toLocalDate(),
                        finishPeriodDate.toLocalDate(),
                        shares,
                    )

                    Log.d(
                        "SpendsRepository",
                        "Add spent for previous day ["
                                + "spent: $spent "
                                + "dailyBudget: $dailyBudget "
                                + "spreadDeltaSpentPerRestDays: $spreadDeltaSpentPerRestDays "
                                + "spentDate: ${newTransaction.date} "
                                + "getCurrentDateUseCase: ${getCurrentDateUseCase()} "
                                + "countDays: ${
                            countDays(
                                finishPeriodDate,
                                getCurrentDateUseCase()
                            )
                        } "
                                + "]"
                    )

                    it[dailyBudgetStoreKey] = (dailyBudget - spreadDeltaSpentPerRestDays).toString()
                    it[spentStoreKey] = (spent + newTransaction.value).toString()
                }
            } catch (e: Exception) {
                context.errorForReport = e.stackTraceToString()
            }
        }
    }

    /**
     * Logs a whole list. What was spent on earlier days is spread in one go, because rounding every
     * spend by itself adds up. Returns what [removeAll] needs to undo it.
     */
    suspend fun addAll(list: List<Transaction>): List<Int> {
        val uids = transactionDao.insertAll(list).map { it.toInt() }

        countIn(list, BigDecimal.ONE)

        return uids
    }

    suspend fun removeAll(uids: List<Int>) {
        // Read again, because one may have been refunded or removed since
        val list = uids.mapNotNull { transactionDao.getById(it) }.filter { it.periodId == null }

        // SQLite takes only so many at a time
        list.map { it.uid }.chunked(500).forEach { transactionDao.deleteAll(it) }
        countIn(list, BigDecimal.ONE.negate())
    }

    private suspend fun countIn(list: List<Transaction>, sign: BigDecimal) {
        fun List<Transaction>.total() = fold(BigDecimal.ZERO) { sum, it -> sum + it.value } * sign

        val (moneyIn, spends) = list.partition { it.type == TransactionType.MONEY_IN }
        val (today, earlier) = spends.partition { !it.isSpread && isSameDay(it.date, getCurrentDateUseCase()) }
        val share = shareForToday(earlier.total())

        if (moneyIn.isNotEmpty()) addToBudget(moneyIn.total())

        context.budgetDataStore.edit {
            fun add(key: Preferences.Key<String>, amount: BigDecimal) {
                it[key] = ((it[key]?.toBigDecimal() ?: BigDecimal.ZERO) + amount).toString()
            }

            add(spentFromDailyBudgetStoreKey, today.total())
            add(spentStoreKey, earlier.total())
            add(dailyBudgetStoreKey, share.negate())
        }

        if (share.signum() != 0) {
            updateLastValue(TransactionType.SET_DAILY_BUDGET, getDailyBudget().first())
        }
    }

    // Two phones

    private suspend fun rememberSwapped(spends: List<Transaction>) {
        val start = getStartPeriodDate().first()

        changeText(swappedStoreKey) { text ->
            writeThings((readThings(text) + spends.map { keyOf(it) }).distinct().since(start))
        }
    }

    /** The spends of this budget, for the other phone. */
    suspend fun writeSwap(): String = withContext(Dispatchers.IO) {
        val spends = transactionDao.getAllNow(TransactionType.SPENT)
        rememberSwapped(spends)

        writeSwap(SwapFile(getCurrency().first().value, spends))
    }

    /** Fails when it isn't one. */
    suspend fun readSwapFile(uri: Uri): SwapFile = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri) ?: throw NotASwapFileException()

        readSwap(stream.bufferedReader().use { it.readText() })
    }

    /** What's in the other phone's file that isn't here. Nothing changes yet. Null when it's in another currency. */
    suspend fun compareSwap(file: SwapFile): Swap? = withContext(Dispatchers.IO) {
        if (file.currency != getCurrency().first().value) return@withContext null

        compare(
            theirs = file.spends,
            mine = transactionDao.getAllNow(TransactionType.SPENT),
            seen = readThings(context.budgetDataStore.data.first()[swappedStoreKey]).toSet(),
            start = getStartPeriodDate().first().toLocalDate(),
            today = getCurrentDateUseCase().toLocalDate(),
        )
    }

    /** Returns the uids of what was added. */
    suspend fun addSwap(swap: Swap): List<Int> = withContext(Dispatchers.IO) {
        val added = swap.new + swap.changed.map { (own, theirs) -> theirs.copy(photo = own.photo) }

        removeAll(swap.changed.map { it.first.uid })
        rememberSwapped(added)
        addAll(added)
    }

    suspend fun undoSwap(swap: Swap, added: List<Int>) = withContext(Dispatchers.IO) {
        removeAll(added)
        addAll(swap.changed.map { it.first.copy() })
        // Or they'd look deleted the next time
        val keys = (swap.new + swap.changed.map { it.second }).map { keyOf(it) }.toSet()
        changeText(swappedStoreKey) { text -> writeThings(readThings(text) - keys) }
        Unit
    }

    /** Starts with the currency of the phone's region. Leaves a currency that was already chosen, or turned off. */
    suspend fun startWithCurrencyOf(locale: Locale) {
        val currency = runCatching { Currency.getInstance(locale) }.getOrNull() ?: return

        context.budgetDataStore.edit {
            if (it[currencyStoreKey] == null) it[currencyStoreKey] = currency.currencyCode
        }
    }

    /** Money back for a spend. It comes off that spend, and off what was spent. */
    suspend fun refundSpent(uid: Int, amount: BigDecimal) {
        if (amount.signum() > 0) changeRefund(uid, amount)
    }

    suspend fun undoRefund(uid: Int, amount: BigDecimal) {
        if (amount.signum() > 0) changeRefund(uid, amount.negate())
    }

    private suspend fun changeRefund(uid: Int, amount: BigDecimal) {
        // Read again, because an earlier refund may have changed it
        val spend = transactionDao.getById(uid) ?: return
        val value = spend.value - amount
        val refunded = spend.refunded + amount

        if (spend.type != TransactionType.SPENT || spend.periodId != null) return
        if (value.signum() < 0 || refunded.signum() < 0) return

        transactionDao.update(
            spend.copy(value = value, refunded = refunded).also { it.uid = spend.uid }
        )

        // Bought today, so today never lost the money
        if (!spend.isSpread && isSameDay(spend.date, getCurrentDateUseCase())) {
            context.budgetDataStore.edit {
                it[spentFromDailyBudgetStoreKey] =
                    ((it[spentFromDailyBudgetStoreKey]?.toBigDecimal() ?: BigDecimal.ZERO) - amount).toString()
            }
            return
        }

        // Bought earlier, so it's spread over the days left
        spreadSpending(amount.negate())
    }

    /** Removes a spend, or money in. */
    suspend fun removeSpent(transactionForRemove: Transaction) {
        if (transactionForRemove.type == TransactionType.MONEY_IN) {
            transactionDao.deleteById(transactionForRemove.uid)
            addToBudget(transactionForRemove.value.negate())
            return
        }

        this.transactionDao.deleteById(transactionForRemove.uid)

        val shares = getDayShares().first()

        if (transactionForRemove.isSpread || isEarlierWhileTracking(transactionForRemove)) {
            spreadSpending(transactionForRemove.value.negate())
            return
        }

        context.budgetDataStore.edit {
            if (isSameDay(transactionForRemove.date, getCurrentDateUseCase())) {
                val spentFromDailyBudget = it[spentFromDailyBudgetStoreKey]?.toBigDecimal()!!

                it[spentFromDailyBudgetStoreKey] =
                    (spentFromDailyBudget - transactionForRemove.value).toString()
            } else {
                val finishPeriodDate = it[finishPeriodDateStoreKey]?.let { value -> Date(value) }!!
                val dailyBudget = it[dailyBudgetStoreKey]?.toBigDecimal()!!
                val spent = it[spentStoreKey]?.toBigDecimal()!!

                val restDays = countDays(finishPeriodDate, getCurrentDateUseCase())
                val spreadDeltaSpentPerRestDays = shareOf(
                    transactionForRemove.value,
                    getCurrentDateUseCase().toLocalDate(),
                    finishPeriodDate.toLocalDate(),
                    shares,
                )

                Log.d(
                    "SpendsRepository",
                    "Remove spent from previous day { "
                            + transactionForRemove
                            + " } ["
                            + "spent: $spent "
                            + "dailyBudget: $dailyBudget "
                            + "spreadDeltaSpentPerRestDays: $spreadDeltaSpentPerRestDays "
                            + "spentDate: ${transactionForRemove.date} "
                            + "getCurrentDateUseCase: ${getCurrentDateUseCase()} "
                            + "countDays: $restDays "
                            + "]"
                )

                it[dailyBudgetStoreKey] = (dailyBudget + spreadDeltaSpentPerRestDays).toString()
                it[spentStoreKey] = (spent - transactionForRemove.value).toString()
            }
        }
    }

    // There's no daily amount to take it off, and this knows that
    private suspend fun isEarlierWhileTracking(spend: Transaction) =
        isJustTracking().first() && !isSameDay(spend.date, getCurrentDateUseCase())

    /** The budget that had [day] as its last day, also when the next one started already. Null without one. */
    suspend fun endedOn(day: LocalDate): EndedBudget? = withContext(Dispatchers.IO) {
        val isCurrent = getFinishPeriodDate().first()?.toLocalDate() == day && !isJustTracking().first() &&
                // Finished by hand, and then it's no news
                getFinishPeriodActualDate().first() == null
        val rows = transactionDao.getAllFromAllBudgets()

        if (isCurrent) return@withContext EndedBudget(
            budget = getBudget().first(), rows = rows.filter { it.periodId == null }, currency = getCurrency().first(),
        )

        transactionDao.getAllPeriods().lastOrNull { it.actualFinishDate == null && it.finishDate.toLocalDate() == day }
            ?.let { period ->
                EndedBudget(period.amount, rows.filter { it.periodId == period.uid }, ExtendCurrency.getInstance(period.currency))
            }
            ?.takeIf { it.budget.signum() > 0 }
    }

    private suspend fun isBudgetRunning(): Boolean {
        val now = getCurrentDateUseCase()
        val finish = getFinishPeriodActualDate().first() ?: getFinishPeriodDate().first()

        return finish != null && finish > now
    }

    /**
     * What's left of today's amount, negative when it's overspent. For places outside the app, where
     * a new day isn't worked out. Null when there's no answer until the app is opened.
     */
    suspend fun leftToday(): BigDecimal? {
        if (!isTodayWorkedOut() || isJustTracking().first()) return null

        return getDailyBudget().first() - getSpentFromDailyBudget().first()
    }

    /** Whether something can be logged without opening the app. */
    suspend fun isTodayWorkedOut(): Boolean {
        val workedOut = getLastChangeDailyBudgetDate().first() ?: return false

        return isBudgetRunning() && isSameDay(workedOut, getCurrentDateUseCase())
    }

    /** Null when there's a budget, and when a new day has started without opening the app. */
    suspend fun trackedToday(): BigDecimal? =
        if (isTodayWorkedOut() && isJustTracking().first()) getSpentFromDailyBudget().first() else null

    /** Whether there's a budget running or about to start again, and no spend with today's date. */
    suspend fun nothingSpentToday(): Boolean {
        val isStartingAgain = getRepeat().first() != null &&
                getFinishPeriodDate().first()?.let { it <= getCurrentDateUseCase() } == true

        if (!isBudgetRunning() && !isStartingAgain) return false

        val today = roundToDay(getCurrentDateUseCase()).time

        return withContext(Dispatchers.IO) { transactionDao.countSpendsSince(today) } == 0
    }
}
