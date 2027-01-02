package com.danilkinkin.buckwheat.analytics

import org.junit.Assert.assertEquals
import org.junit.Test

class SummaryCardsTest {
    @Test
    fun everythingUnlessSomethingIsPicked() {
        assertEquals(ALL_CARDS, readCards(null))
        assertEquals(ALL_CARDS, readCards(""))
        assertEquals(ALL_CARDS, readCards(writeCards(ALL_CARDS)))
    }

    @Test
    fun keepsOrderAndWhatIsHidden() {
        val picked = ALL_CARDS.moved(SummaryCard.CHART, by = -20)
            .map { if (it.card == SummaryCard.HABITS) it.copy(isShown = false) else it }

        assertEquals(PickedCard(SummaryCard.CHART), picked.first())
        assertEquals(ALL_CARDS.size, picked.size)
        assertEquals(picked, readCards(writeCards(picked)))
    }

    @Test
    fun knowsWhatToDoWithOtherVersions() {
        // One that isn't there any more, one twice, and the rest is new
        val cards = readCards("CHART,-SOMETHING,-PACE,CHART")

        assertEquals(listOf(PickedCard(SummaryCard.CHART), PickedCard(SummaryCard.PACE, isShown = false)), cards.take(2))
        assertEquals(SummaryCard.entries.toSet(), cards.map { it.card }.toSet())
        assertEquals(SummaryCard.entries.size, cards.size)
    }

    @Test
    fun movesOneAtATime() {
        val cards = ALL_CARDS.take(3)
        val (first, second, third) = cards

        assertEquals(listOf(second, first, third), cards.moved(first.card, by = 1))
        assertEquals(listOf(first, third, second), cards.moved(third.card, by = -1))
        // Can't go further than the end
        assertEquals(cards, cards.moved(third.card, by = 1))
    }
}
