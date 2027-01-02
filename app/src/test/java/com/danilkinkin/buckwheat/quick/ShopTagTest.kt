package com.danilkinkin.buckwheat.quick

import com.danilkinkin.buckwheat.ai.statementInstructions
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.share.readSaid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class ShopTagTest {
    private val shops = listOf(
        ShopTag("woolworths", "Groceries"),
        ShopTag("Woolworths Cafe", "Lunch"),
        ShopTag("ENGEN", "Fuel"),
    )

    @Test
    fun theLongestTextWins() {
        assertEquals("Groceries", shops.tagFor("R120.00 paid at WOOLWORTHS BEREA"))
        assertEquals("Lunch", shops.tagFor("R60.00 paid at WOOLWORTHS CAFE BEREA"))
        assertNull(shops.tagFor("R60.00 paid at SPAR"))
    }

    @Test
    fun aTextHasOneTag() {
        val changed = shops.with(ShopTag("engen", "Car"))

        assertEquals(3, changed.size)
        assertEquals("Car", changed.tagFor("Engen Essenwood"))
    }

    @Test
    fun worksForWhatYouSay() {
        // The shop wins from a tag that's in the text too
        assertEquals("Fuel", readSaid("500 at engen for the car", listOf("Car"), shops)?.tag)
        assertEquals("Car", readSaid("500 for the car", listOf("Car"), shops)?.tag)
    }

    @Test
    fun tellsTheAI() {
        val day = LocalDate.of(2027, 1, 4)

        assertTrue(
            statementInstructions("ZAR", listOf("Lunch"), day, day, shops)
                .contains("These always have the same tag: woolworths is Groceries; Woolworths Cafe is Lunch; ENGEN is Fuel.")
        )
        assertFalse(statementInstructions("ZAR", listOf("Lunch"), day, day).contains("always have the same tag"))
    }

    @Test
    fun isStoredAsText() {
        assertEquals(shops, readShopTags(writeShopTags(shops)))
        assertNull(writeShopTags(emptyList()))
        assertThrows(Exception::class.java) { readShopTags(writeShopTags(listOf(ShopTag(" ", "All")))) }

        val favourites = listOf(UsualSpend(BigDecimal("25.00"), "Coffee"))
        assertEquals(favourites, readFavourites(writeFavourites(favourites)))
        assertThrows(Exception::class.java) { readFavourites("[{\"value\":\"0\",\"tag\":\"\"}]") }
    }

    @Test
    fun theSameFavourite() {
        assertTrue(UsualSpend(BigDecimal("45"), "Lunch").isSameAs(UsualSpend(BigDecimal("45.00"), "lunch ")))
        assertFalse(UsualSpend(BigDecimal("45"), "Lunch").isSameAs(UsualSpend(BigDecimal("46"), "Lunch")))
    }
}
