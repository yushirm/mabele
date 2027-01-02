package com.danilkinkin.buckwheat.shop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal

// JSON comes with Android
@RunWith(RobolectricTestRunner::class)
class BasketTest {
    private val milk = BasketItem("Milk", BigDecimal("18.50"))
    private val bread = BasketItem("Bread", BigDecimal("15.00"))
    private val unknown = BasketItem("", BigDecimal("15.00"))

    @Test
    fun addsUp() {
        // 2 * 18.50 + 15
        assertEquals(BigDecimal("52.00"), listOf(milk.copy(count = 2), bread).total())
        assertEquals(0, emptyList<BasketItem>().total().signum())
    }

    @Test
    fun theSameThingGoesOnTop() {
        val basket = listOf(milk, bread).with(BasketItem("milk", BigDecimal("18.5")))

        assertEquals(listOf(milk.copy(count = 2), bread), basket)
        // Another price is something else
        assertEquals(3, listOf(milk, bread).with(milk.copy(price = BigDecimal("20.00"))).size)
        // Two things without a name can be different things
        assertEquals(listOf(unknown, unknown), listOf(unknown).with(unknown))
    }

    @Test
    fun takesThingsOut() {
        assertEquals(listOf(milk.copy(count = 3), bread), listOf(milk, bread).withCount(0, 3))
        assertEquals(listOf(bread), listOf(milk, bread).withCount(0, 0))
        // Gone already, because of a second tap
        assertEquals(listOf(milk), listOf(milk).withCount(1, 0))
    }

    @Test
    fun isStoredAsText() {
        val basket = listOf(milk.copy(count = 4), unknown, BasketItem("Koo \"beans\"", BigDecimal("12.99")))

        assertEquals(basket, readBasket(writeBasket(basket)))
        assertEquals(emptyList<BasketItem>(), readBasket(null))
        assertNull(writeBasket(emptyList()))
        assertThrows(Exception::class.java) { readBasket("nope") }
    }
}
