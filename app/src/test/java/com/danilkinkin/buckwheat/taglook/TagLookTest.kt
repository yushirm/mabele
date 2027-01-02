package com.danilkinkin.buckwheat.taglook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TagLookTest {
    private val lunch = TagLook("Lunch", "\uD83C\uDF54", 2)
    private val taxi = TagLook("Taxi", color = 0)

    @Test
    fun keepsTheLastEmoji() {
        assertEquals("", lastEmoji(""))
        assertEquals("", lastEmoji("  "))
        assertEquals("\uD83C\uDF54", lastEmoji("\uD83C\uDF54"))
        // Typed after the old one
        assertEquals("\uD83D\uDE95", lastEmoji("\uD83C\uDF54\uD83D\uDE95"))
        // The flag of South Africa is two characters, and one emoji
        assertEquals("\uD83C\uDDFF\uD83C\uDDE6", lastEmoji("\uD83C\uDF54\uD83C\uDDFF\uD83C\uDDE6"))
    }

    @Test
    fun oneLookForEachTag() {
        val red = lunch.copy(tag = "lunch", color = 6)

        assertEquals(listOf(taxi, red), listOf(lunch, taxi).with(red))
        assertEquals(red, listOf(taxi, red).of(" LUNCH "))
        // Nothing special any more
        assertEquals(listOf(taxi), listOf(lunch, taxi).with(TagLook("Lunch")))
    }

    @Test
    fun goesAlongWithANewName() {
        assertEquals(listOf(taxi, lunch.copy(tag = "Food")), listOf(lunch, taxi).renamed("lunch", "Food"))
        // The tag it became has its own
        assertEquals(listOf(taxi), listOf(lunch, taxi).renamed("Lunch", "Taxi"))
        assertEquals(listOf(lunch), listOf(lunch).renamed("Petrol", "Fuel"))
    }

    @Test
    fun canBeWrittenAndRead() {
        assertEquals(listOf(lunch, taxi), readTagLooks(writeTagLooks(listOf(lunch, taxi))))
        assertNull(writeTagLooks(emptyList()))
        assertThrows(Exception::class.java) { readTagLooks("""[{"tag":"Lunch","emoji":"","color":-1}]""") }
    }
}
