package com.danilkinkin.buckwheat.di

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.danilkinkin.buckwheat.data.dao.TransactionDao
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.Calories
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.UsualSpend

class FakeTransactionDao: TransactionDao {
    private val spends = mutableListOf<Transaction>()

    override fun getAll(): LiveData<List<Transaction>> {
        return MutableLiveData(spends)
    }

    override fun getAll(type: TransactionType): LiveData<List<Transaction>> {
        return MutableLiveData(spends)
    }

    override fun getAll(types: List<TransactionType>): LiveData<List<Transaction>> {
        return MutableLiveData(spends)
    }

    override fun getUsualSpends(since: Long): LiveData<List<UsualSpend>> =
        MutableLiveData(emptyList())

    override fun getById(uid: Int): Transaction? {
        return null
    }

    override fun insert(vararg transaction: Transaction) {
        spends.addAll(transaction)
    }

    override fun insertAll(transactions: List<Transaction>): List<Long> {
        spends.addAll(transactions)
        return transactions.map { 0L }
    }

    override fun deleteAll(uids: List<Int>) {
        spends.removeIf { it.uid in uids }
    }

    override fun update(vararg transaction: Transaction) {

    }

    override fun deleteById(uid: Int) {
        spends.removeIf { it.uid == uid }
    }

    override fun getLast(type: TransactionType): Transaction? = spends.lastOrNull { it.type == type }

    // Past budgets are tested against a real database, in PastBudgetsTest

    override fun getAllNow(type: TransactionType): List<Transaction> = spends.filter { it.type == type }

    override fun count() = 0

    override fun deleteCurrent() {}

    override fun insertPeriod(period: BudgetPeriod) = 0L

    override fun moveCurrentToPeriod(periodId: Int) {}

    override fun getAllFromAllBudgets(): List<Transaction> = spends

    override fun getAllPeriods(): List<BudgetPeriod> = emptyList()

    override fun deleteAllTransactions() = spends.clear()

    override fun deleteAllPeriods() {}

    override fun getPastBudgets(): LiveData<List<PastBudget>> = MutableLiveData(emptyList())

    override fun getTagsFromAllBudgets(): LiveData<List<String>> = MutableLiveData(emptyList())


    override fun countSpendsSince(since: Long) =
        spends.count { it.type == TransactionType.SPENT && it.date.time >= since }

    override fun getCaloriesSince(since: Long): LiveData<List<Calories>> = MutableLiveData(emptyList())

    override fun getAllCalories(): List<Calories> = emptyList()

    override fun insertCalories(vararg calories: Calories) {}

    override fun deleteCalories(uid: Int) {}

    override fun deleteAllCalories() {}

    override fun setTag(uid: Int, tag: String) {}

    override fun deleteTransactionsOf(periodId: Int) {}

    override fun deletePeriod(uid: Int) {}

    override fun getParked(): LiveData<List<Transaction>> = MutableLiveData(emptyList())

    override fun countOf(periodId: Int): Int = 0

    override fun makeCurrent(periodId: Int) {}
}
