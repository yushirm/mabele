package com.danilkinkin.buckwheat.editor

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
class EditorViewModelTest {
    private val editor = EditorViewModel(SavedStateHandle())

    /** Every kind and amount the screen gets to see, as it recalculates what's left for today. */
    private fun seenDuring(action: () -> Unit): List<Pair<Boolean, Int>> {
        editor.startCreatingSpent()
        editor.isMoneyIn.value = true
        editor.modifyEditingSpent(BigDecimal(500))

        val seen = mutableListOf<Pair<Boolean, Int>>()
        editor.isMoneyIn.observeForever { seen += it to editor.currentSpent.toInt() }
        action()

        return seen.distinct()
    }

    @Test
    fun moneyInNeverLooksLikeASpendAfterSaving() {
        assertEquals(listOf(true to 500, false to 0), seenDuring { editor.resetEditingSpent() })
    }

    @Test
    fun moneyInNeverLooksLikeASpendWhileClearing() {
        assertEquals(
            listOf(true to 500, false to 0, true to 0),
            seenDuring { editor.clearAmount() },
        )
    }
}
