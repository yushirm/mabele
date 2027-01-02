package com.danilkinkin.buckwheat.shop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class ShoppingListTest {
    private val today = LocalDate.of(2027, 1, 5)

    private fun money(amount: String) = amount.toBigDecimal()

    @Test
    fun everythingIsOnItOnce() {
        val list = emptyList<String>().withThing(" Milk ").withThing("Eggs").withThing("milk").withThing(" ")

        assertEquals(listOf("Milk", "Eggs"), list)
        assertEquals(listOf("Eggs"), list.withoutThing("MILK "))
        assertEquals(list, readThings(writeThings(list)))
        assertNull(writeThings(emptyList()))
    }

    @Test
    fun remembersTheNewestPrice() {
        val before = listOf(
            KnownPrice("Milk", money("28"), LocalDate.of(2026, 12, 1)),
            KnownPrice("Eggs", money("40"), LocalDate.of(2026, 12, 1)),
        )
        val after = before.after(
            // The one without a name can't be found again
            listOf(BasketItem("milk", money("30"), 2), BasketItem("", money("5")), BasketItem("Bread", money("18"))), today,
        )

        assertEquals(KnownPrice("milk", money("30"), today), after.of(" Milk"))
        assertEquals(before[1], after.of("eggs"))
        assertEquals(listOf("milk", "Bread", "Eggs"), after.map { it.name })
        assertNull(after.of(""))
        assertEquals(after, readPrices(writePrices(after)))
    }

    @Test
    fun forgetsTheOldestWhenThereAreTooMany() {
        val many = (1..500).map { KnownPrice("Thing $it", money("1"), today) }
        val after = many.after(listOf(BasketItem("New", money("2"))), today)

        assertEquals(500, after.size)
        assertEquals("New", after.first().name)
        assertNull(after.of("Thing 500"))
    }
}
