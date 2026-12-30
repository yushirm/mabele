package com.danilkinkin.buckwheat.calories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.data.entities.Calories
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.di.CaloriesRepository
import com.danilkinkin.buckwheat.util.toLocalDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import javax.inject.Inject

fun List<Calories>.on(day: LocalDate) = filter { it.date.toLocalDate() == day }

fun List<Calories>.total() = sumOf { it.value }

/** The same thing logged at least three times, the most common first. */
fun usualCalories(logged: List<Calories>): List<UsualSpend> = logged
    .filter { it.note.isNotEmpty() }
    .groupingBy { UsualSpend(it.value.toBigDecimal(), it.note) }
    .eachCount()
    .filterValues { it >= 3 }
    .entries
    .sortedByDescending { it.value }
    .take(3)
    .map { it.key }

@HiltViewModel
class CaloriesViewModel @Inject constructor(
    private val caloriesRepository: CaloriesRepository,
) : ViewModel() {
    val target = caloriesRepository.getTarget().asLiveData()
    val lastMonth = caloriesRepository.getLastMonth()

    fun setTarget(target: Int?) {
        viewModelScope.launch { caloriesRepository.setTarget(target) }
    }

    fun log(amount: BigDecimal, note: String) {
        viewModelScope.launch { caloriesRepository.log(amount, note) }
    }

    fun remove(calories: Calories) {
        viewModelScope.launch { caloriesRepository.remove(calories) }
    }

    fun undoRemove(calories: Calories) {
        viewModelScope.launch { caloriesRepository.undoRemove(calories) }
    }
}
