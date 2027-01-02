package com.danilkinkin.buckwheat.data.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.Calories
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.UsualSpend

@Dao
interface TransactionDao {
    // Unless the name says otherwise, queries cover the current budget only

    @Query("SELECT * FROM transactions WHERE periodId IS NULL ORDER BY date ASC")
    fun getAll(): LiveData<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE periodId IS NULL AND type = :type ORDER BY date ASC")
    fun getAll(type: TransactionType): LiveData<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE periodId IS NULL AND type IN (:types) ORDER BY date ASC")
    fun getAll(types: List<TransactionType>): LiveData<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE periodId IS NULL AND type = :type ORDER BY date DESC, uid DESC LIMIT 1")
    fun getLast(type: TransactionType): Transaction?

    @Query("SELECT * FROM transactions WHERE periodId IS NULL AND type = :type ORDER BY date ASC")
    fun getAllNow(type: TransactionType): List<Transaction>

    @Query("SELECT COUNT(*) FROM transactions WHERE periodId IS NULL")
    fun count(): Int

    @Query("SELECT * FROM transactions WHERE uid = :uid")
    fun getById(uid: Int): Transaction?

    @Insert
    fun insert(vararg transaction: Transaction)

    @Insert
    fun insertAll(transactions: List<Transaction>): List<Long>

    @Query("DELETE FROM transactions WHERE uid IN (:uids)")
    fun deleteAll(uids: List<Int>)

    @Update(entity = Transaction::class, onConflict = OnConflictStrategy.REPLACE)
    fun update(vararg transaction: Transaction)

    @Query("DELETE FROM transactions WHERE uid = :uid")
    fun deleteById(uid: Int)

    @Query("DELETE FROM transactions WHERE periodId IS NULL")
    fun deleteCurrent()

    /** The same amount with the same tag, at least three times since [since]. */
    @Query(
        """
        SELECT value, comment FROM transactions
        WHERE type = 'SPENT' AND comment != '' AND date >= :since
        GROUP BY value, comment HAVING COUNT(*) >= 3
        ORDER BY COUNT(*) DESC, MAX(date) DESC LIMIT 3
        """
    )
    fun getUsualSpends(since: Long): LiveData<List<UsualSpend>>

    /** Spends of the current budget dated [since] or later. */
    @Query("SELECT COUNT(*) FROM transactions WHERE periodId IS NULL AND type = 'SPENT' AND date >= :since")
    fun countSpendsSince(since: Long): Int

    // Past budgets

    @Insert
    fun insertPeriod(period: BudgetPeriod): Long

    @Query("UPDATE transactions SET periodId = :periodId WHERE periodId IS NULL")
    fun moveCurrentToPeriod(periodId: Int)

    /** Files the current budget's transactions under [period], leaving the current budget empty. */
    @androidx.room.Transaction
    fun closeCurrent(period: BudgetPeriod) {
        moveCurrentToPeriod(insertPeriod(period).toInt())
    }

    @androidx.room.Transaction
    @Query("SELECT * FROM budget_periods ORDER BY startDate DESC, uid DESC")
    fun getPastBudgets(): LiveData<List<PastBudget>>

    @Query("DELETE FROM transactions WHERE periodId = :periodId")
    fun deleteTransactionsOf(periodId: Int)

    @Query("DELETE FROM budget_periods WHERE uid = :uid")
    fun deletePeriod(uid: Int)

    @androidx.room.Transaction
    fun deletePastBudget(uid: Int) {
        deleteTransactionsOf(uid)
        deletePeriod(uid)
    }

    @androidx.room.Transaction
    fun putBackPastBudget(budget: PastBudget) {
        insertPeriod(budget.period)
        insert(*budget.transactions.toTypedArray())
    }

    // More than one budget at a time. See ParkedBudget.

    /** Of every budget that's waiting. */
    @Query("SELECT * FROM transactions WHERE periodId < 0 ORDER BY date ASC")
    fun getParked(): LiveData<List<Transaction>>

    @Query("SELECT COUNT(*) FROM transactions WHERE periodId = :periodId")
    fun countOf(periodId: Int): Int

    @Query("UPDATE transactions SET periodId = NULL WHERE periodId = :periodId")
    fun makeCurrent(periodId: Int)

    /**
     * The rows of the current budget step aside for the ones with [to]. Without [from], the current one
     * has none left. Safe to do again when it's not known whether it was done.
     */
    @androidx.room.Transaction
    fun swapBudgets(from: Int?, to: Int) {
        if (from != null) {
            if (countOf(from) > 0) return
            moveCurrentToPeriod(from)
        }
        makeCurrent(to)
    }

    // Backup

    @Query("SELECT * FROM transactions ORDER BY uid ASC")
    fun getAllFromAllBudgets(): List<Transaction>

    @Query("SELECT * FROM budget_periods ORDER BY uid ASC")
    fun getAllPeriods(): List<BudgetPeriod>

    @Query("DELETE FROM transactions")
    fun deleteAllTransactions()

    @Query("DELETE FROM budget_periods")
    fun deleteAllPeriods()

    /** All or nothing: if anything goes wrong halfway, the old data stays. */
    @androidx.room.Transaction
    fun replaceEverything(
        periods: List<BudgetPeriod>,
        transactions: List<Transaction>,
        calories: List<Calories>,
    ) {
        deleteAllCalories()
        insertCalories(*calories.toTypedArray())
        deleteAllTransactions()
        deleteAllPeriods()
        periods.forEach { insertPeriod(it) }
        insert(*transactions.toTypedArray())
    }

    /** Tags of spends, most used first, from the current and past budgets. */
    @Query("SELECT comment FROM transactions WHERE type = 'SPENT' AND comment != '' GROUP BY comment ORDER BY COUNT(*) DESC")
    fun getTagsFromAllBudgets(): LiveData<List<String>>

    @Query("UPDATE transactions SET comment = :tag WHERE uid = :uid")
    fun setTag(uid: Int, tag: String)

    /** All or nothing, so a tag is never left half renamed. */
    @androidx.room.Transaction
    fun setTags(tags: Map<Int, String>) = tags.forEach { (uid, tag) -> setTag(uid, tag) }

    // Calories

    @Query("SELECT * FROM calories WHERE date >= :since ORDER BY date ASC")
    fun getCaloriesSince(since: Long): LiveData<List<Calories>>

    @Query("SELECT * FROM calories ORDER BY uid ASC")
    fun getAllCalories(): List<Calories>

    @Insert
    fun insertCalories(vararg calories: Calories)

    @Query("DELETE FROM calories WHERE uid = :uid")
    fun deleteCalories(uid: Int)

    @Query("DELETE FROM calories")
    fun deleteAllCalories()
}
