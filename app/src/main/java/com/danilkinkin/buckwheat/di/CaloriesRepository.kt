package com.danilkinkin.buckwheat.di

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.lifecycle.LiveData
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.dao.TransactionDao
import com.danilkinkin.buckwheat.data.entities.Calories
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

/** Calories for a day. Missing when they aren't being counted. */
val calorieTargetStoreKey = intPreferencesKey("calorieTarget")

/** Up to here is a very low calorie diet, which is only for people whose doctor is keeping an eye on it. */
const val VERY_LOW_CALORIES = 800
const val MOST_CALORIES = 99_999

class CaloriesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionDao: TransactionDao,
    private val getCurrentDateUseCase: GetCurrentDateUseCase,
) {
    fun getTarget() = context.budgetDataStore.data.map { it[calorieTargetStoreKey] }

    /** Null stops counting. What was logged stays. */
    suspend fun setTarget(target: Int?) {
        require(target == null || target in VERY_LOW_CALORIES + 1..MOST_CALORIES)

        context.budgetDataStore.edit {
            if (target == null) it.remove(calorieTargetStoreKey) else it[calorieTargetStoreKey] = target
        }
    }

    /** The last month, oldest first. */
    fun getLastMonth(): LiveData<List<Calories>> = transactionDao.getCaloriesSince(
        getCurrentDateUseCase().toLocalDate().minusDays(30).toDate().time
    )

    suspend fun log(amount: BigDecimal, note: String) = withContext(Dispatchers.IO) {
        val value = amount.setScale(0, RoundingMode.HALF_UP).min(MOST_CALORIES.toBigDecimal()).toInt()

        if (value > 0) transactionDao.insertCalories(Calories(value, note.trim(), getCurrentDateUseCase()))
    }

    suspend fun remove(calories: Calories) = withContext(Dispatchers.IO) {
        transactionDao.deleteCalories(calories.uid)
    }

    suspend fun undoRemove(calories: Calories) = withContext(Dispatchers.IO) {
        transactionDao.insertCalories(calories)
    }
}
