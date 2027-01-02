package com.danilkinkin.buckwheat.groups

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.util.Date

@RunWith(RobolectricTestRunner::class)
class TagGroupTest {
    private val food = TagGroup("Food", listOf("Lunch", "Groceries"))
    private val going = TagGroup("Going places", listOf("Petrol", "Taxi"))

    private fun spend(amount: Int, tag: String) =
        Transaction(TransactionType.SPENT, BigDecimal(amount), Date(0), tag)

    @Test
    fun addsUpWithTheRestAtTheEnd() {
        val spends = listOf(
            spend(30, "Lunch"), spend(200, "groceries "), spend(300, "Petrol"), spend(50, "Gift"), spend(5, ""),
        )

        assertEquals(
            listOf(
                GroupTotal("Going places", BigDecimal(300)),
                // 30 + 200
                GroupTotal("Food", BigDecimal(230)),
                // 50 + 5
                GroupTotal(null, BigDecimal(55)),
            ),
            totalsOf(listOf(food, going), spends),
        )
    }

    @Test
    fun saysNothingWhenThereIsNothingToSay() {
        assertEquals(emptyList<GroupTotal>(), totalsOf(emptyList(), listOf(spend(30, "Lunch"))))
        assertEquals(emptyList<GroupTotal>(), totalsOf(listOf(food), listOf(spend(30, "Gift"))))
        // No rest, and a group without spends isn't in it
        assertEquals(
            listOf(GroupTotal("Food", BigDecimal(30))), totalsOf(listOf(food, going), listOf(spend(30, "Lunch"))),
        )
    }

    @Test
    fun aTagIsInOneGroup() {
        val fun_ = TagGroup("Fun", listOf("lunch", "Cinema"))

        assertEquals(listOf(food.copy(tags = listOf("Groceries")), fun_), listOf(food).with(fun_))
        // Nothing left of it
        assertEquals(
            listOf(TagGroup("All", listOf("Petrol", "Taxi"))),
            listOf(going).with(TagGroup("All", listOf("Petrol", "Taxi"))),
        )
        // Changing one doesn't leave the old one behind
        assertEquals(listOf(going, food.copy(name = "Eating")), listOf(food, going).with(food.copy(name = "Eating"), old = food))
    }

    @Test
    fun goesAlongWithANewName() {
        assertEquals(listOf(food.copy(tags = listOf("Snacks", "Groceries"))), listOf(food).renamed("lunch", "Snacks"))
        // Only other letters
        assertEquals(listOf(food.copy(tags = listOf("LUNCH", "Groceries"))), listOf(food).renamed("Lunch", "LUNCH"))
        // Became one that has a group already
        assertEquals(
            listOf(food, going.copy(tags = listOf("Petrol"))), listOf(food, going).renamed("Taxi", "Lunch"),
        )
        // The same group
        assertEquals(listOf(food.copy(tags = listOf("Groceries"))), listOf(food).renamed("Lunch", "Groceries"))
    }

    @Test
    fun canBeWrittenAndRead() {
        assertEquals(listOf(food, going), readGroups(writeGroups(listOf(food, going))))
        assertNull(writeGroups(emptyList()))
        assertEquals(emptyList<TagGroup>(), readGroups(null))
        assertThrows(Exception::class.java) { readGroups("""[{"name":"Food","tags":[]}]""") }
    }
}
