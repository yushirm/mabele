package com.danilkinkin.buckwheat.analytics

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Date

class SummaryPictureTest {
    private val start = LocalDate.of(2026, 6, 1)

    private fun spend(amount: Int, tag: String = "") =
        Transaction(TransactionType.SPENT, BigDecimal(amount), Date(0), tag)

    private fun picture(spends: List<Transaction>, budget: Int? = 1000, other: Int = 0) =
        summaryInPicture(spends, BigDecimal(other), budget?.let { BigDecimal(it) }, start, start.plusDays(9))

    @Test
    fun tagsAndTheRest() {
        val picture = picture(listOf(spend(100, "Lunch"), spend(50, "lunch "), spend(40, "Taxi"), spend(10)), other = 50)

        // 100 + 50 + 40 + 10, and a bill of 50
        assertEquals(BigDecimal(250), picture.spent)
        assertEquals(25, picture.spentPercent)
        assertEquals(10, picture.days)
        assertEquals(
            listOf(
                PictureTag("lunch", BigDecimal(150), 75), PictureTag("Taxi", BigDecimal(40), 20),
                PictureTag(null, BigDecimal(10), 5),
            ),
            picture.tags,
        )
    }

    @Test
    fun onlyTheBiggestFive() {
        val picture = picture((1..7).map { spend(it * 10, "Tag $it") })

        assertEquals(listOf("Tag 7", "Tag 6", "Tag 5", "Tag 4", "Tag 3", null), picture.tags.map { it.name })
        // 10 + 20
        assertEquals(BigDecimal(30), picture.tags.last().spent)
    }

    @Test
    fun withoutABudgetOrTags() {
        val picture = picture(listOf(spend(10)), budget = null)

        assertNull(picture.spentPercent)
        assertEquals(emptyList<PictureTag>(), picture.tags)
        assertNull(picture(listOf(spend(10)), budget = 0).spentPercent)
    }
}
