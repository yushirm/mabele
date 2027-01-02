package com.danilkinkin.buckwheat.ai

import android.content.Context
import android.net.Uri
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.quick.tagFor
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.timeNow
import com.danilkinkin.buckwheat.util.toLocalDate
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import javax.inject.Inject

enum class ListProblem { NO_LIST, NO_BUDGET, FAILED }

/** A list that was read, and waits for a yes. */
data class ListToCheck(
    val spends: List<CheckedSpend>,
    val notUnderstood: List<String>,
    /** Before this budget, or after today. */
    val outside: Int,
)

private const val MOST_CHARACTERS = 2_000_000

@HiltViewModel
class AiViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val spendsRepository: SpendsRepository,
) : ViewModel() {
    val toCheck = MutableLiveData<ListToCheck?>(null)

    /** Which of them to add, by their place in the list. */
    val picked = MutableLiveData<Set<Int>>(emptySet())

    fun describe(withEarlier: Boolean, onDone: (String) -> Unit, onProblem: (ListProblem) -> Unit) = run(onProblem) {
        val start = spendsRepository.getStartPeriodDate().first()
        val finish = spendsRepository.getFinishPeriodActualDate().first()
            ?: spendsRepository.getFinishPeriodDate().first()

        if (start == null || finish == null) return@run onProblem(ListProblem.NO_BUDGET)

        onDone(
            describeBudget(
                budget = BudgetForAI(
                    start = start.toLocalDate(),
                    finish = finish.toLocalDate(),
                    currency = spendsRepository.getCurrency().first().value,
                    total = spendsRepository.getBudget().first(),
                    left = spendsRepository.howMuchBudgetRest(),
                    leftToday = spendsRepository.leftToday(),
                    history = spendsRepository.getHistory().asFlow().first(),
                    limits = spendsRepository.getTagLimits().first(),
                    bills = spendsRepository.getSetAside().asFlow().first(),
                    isJustTracking = spendsRepository.isJustTracking().first(),
                    keptBack = spendsRepository.getKept().asFlow().first().total(),
                ),
                earlier = if (withEarlier) spendsRepository.getPastBudgets().asFlow().first() else emptyList(),
                today = dayNow(),
            )
        )
    }

    fun instructions(onDone: (String) -> Unit, onProblem: (ListProblem) -> Unit) = run(onProblem) {
        val start = spendsRepository.getStartPeriodDate().first()
            ?: return@run onProblem(ListProblem.NO_BUDGET)

        onDone(
            statementInstructions(
                currency = spendsRepository.getCurrency().first().value,
                tags = spendsRepository.getAllTags().asFlow().first(),
                shops = spendsRepository.getShopTags().first(),
                start = start.toLocalDate(),
                today = dayNow(),
            )
        )
    }

    fun readFile(uri: Uri, onRead: () -> Unit, onProblem: (ListProblem) -> Unit) = run(onProblem) {
        val text = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)!!.reader().use { reader ->
                val buffer = CharArray(MOST_CHARACTERS)
                var size = 0
                while (size < buffer.size) {
                    val more = reader.read(buffer, size, buffer.size - size)
                    if (more < 0) break
                    size += more
                }
                // Half a list would look like all of it
                check(reader.read() < 0)
                String(buffer, 0, size)
            }
        }
        read(text, onRead, onProblem)
    }

    fun readText(text: String, onRead: () -> Unit, onProblem: (ListProblem) -> Unit) = run(onProblem) {
        read(text, onRead, onProblem)
    }

    private suspend fun read(text: String, onRead: () -> Unit, onProblem: (ListProblem) -> Unit) {
        val list = withContext(Dispatchers.Default) { readSpendList(text) }

        if (list == null || list.spends.isEmpty() && list.notUnderstood.isEmpty()) {
            return onProblem(ListProblem.NO_LIST)
        }
        // Right after opening, today may still have to be worked out
        withTimeoutOrNull(3000) { while (!spendsRepository.isTodayWorkedOut()) delay(100) }
            ?: return onProblem(ListProblem.NO_BUDGET)

        val start = spendsRepository.getStartPeriodDate().first()!!.toLocalDate()
        val tags = spendsRepository.getAllTags().asFlow().first()
        val shops = spendsRepository.getShopTags().first()
        val inside = list.spends.within(start, dayNow()).map { spend ->
            // Coffee and coffee would be two tags
            spend.copy(tag = shops.tagFor(spend.tag) ?: tags.find { it.trim().equals(spend.tag, ignoreCase = true) } ?: spend.tag)
        }
        val checked = checkSpends(
            inside,
            // Bills are on the statement too, and never logged as a spend
            spendsRepository.getHistory().asFlow().first() + spendsRepository.getSetAside().asFlow().first(),
        )

        picked.value = checked.indices.filter { checked[it].isPicked }.toSet()
        toCheck.value = ListToCheck(checked, list.notUnderstood, list.spends.size - inside.size)
        onRead()
    }

    fun pick(index: Int) {
        val now = picked.value.orEmpty()

        picked.value = if (index in now) now - index else now + index
    }

    /** [onAdded] gets how many, and what undoes it. */
    fun add(onAdded: (count: Int, undo: () -> Unit) -> Unit, onProblem: (ListProblem) -> Unit) {
        val list = toCheck.value ?: return
        val spends = list.spends.filterIndexed { index, _ -> index in picked.value.orEmpty() }.map { it.spend }

        if (spends.isEmpty()) return
        // Gone straight away, so a second tap can't add them again
        toCheck.value = null

        run(onProblem) {
            // It may have been open since yesterday
            if (!spendsRepository.isTodayWorkedOut()) {
                toCheck.value = list
                return@run onProblem(ListProblem.NO_BUDGET)
            }

            val added = spendsRepository.addAll(
                spends.mapIndexed { index, it ->
                    Transaction(
                        type = if (it.isMoneyIn) TransactionType.MONEY_IN else TransactionType.SPENT,
                        value = it.amount,
                        date = timeOn(it.date, index),
                        comment = it.tag,
                    )
                }
            )

            onAdded(added.size) { viewModelScope.launch { spendsRepository.removeAll(added) } }
        }
    }

    /** A list has no times. Today it's now, and otherwise it's noon, in the order of the list. */
    private fun timeOn(day: LocalDate, index: Int): Date =
        if (day == dayNow()) timeNow() else
            Date.from(day.atTime(12, 0).plusSeconds(index.toLong()).atZone(ZoneId.systemDefault()).toInstant())

    private fun run(onProblem: (ListProblem) -> Unit, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onProblem(ListProblem.FAILED)
            }
        }
    }
}
