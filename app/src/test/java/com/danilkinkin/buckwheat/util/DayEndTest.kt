package com.danilkinkin.buckwheat.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DayEndTest {
    private val friday = LocalDate.of(2026, 6, 5)
    private val atThree = DayEnd(3, friday)

    private fun LocalDate.at(time: String) = LocalDateTime.parse("${this}T$time")

    @Test
    fun midnightChangesNothing() {
        for (time in listOf("00:00", "00:01", "12:00", "23:59:59")) {
            assertEquals(friday.at(time), DayEnd().count(friday.at(time)))
        }
        assertEquals(friday.plusDays(1).at("00:00"), DayEnd().nextDay(friday.at("18:00")))
    }

    @Test
    fun theNightCountsForTheDayBefore() {
        val saturday = friday.plusDays(1)

        assertEquals(friday, atThree.count(saturday.at("00:00")).toLocalDate())
        assertEquals(friday, atThree.count(saturday.at("02:59:59")).toLocalDate())
        assertEquals(saturday.at("03:00"), atThree.count(saturday.at("03:00")))
        assertEquals(friday.at("23:10"), atThree.count(friday.at("23:10")))
    }

    @Test
    fun laterIsStillLater() {
        val saturday = friday.plusDays(1)
        val night = listOf("00:00", "00:01", "01:30", "02:58", "02:59:59").map { atThree.count(saturday.at(it)) }

        assertEquals(night.sorted(), night)
        assertEquals(night.size, night.toSet().size)
        assertEquals(friday.at("23:59"), night.first())
        // Half of three hours is half of 59 seconds
        assertEquals(friday.at("23:59:29.500"), night[2])
        // A budget that ends that day is over a second later
        assertTrue(night.last() < friday.at("23:59:59"))
    }

    @Test
    fun knowsWhenTheNextDayStarts() {
        val saturday = friday.plusDays(1)

        assertEquals(saturday.at("03:00"), atThree.nextDay(friday.at("18:00")))
        assertEquals(saturday.at("03:00"), atThree.nextDay(saturday.at("01:00")))
        assertEquals(saturday.plusDays(1).at("03:00"), atThree.nextDay(saturday.at("03:00")))
    }

    @Test
    fun aDayThatStartedGoesOn() {
        // Turned on at one in the morning. The new day is there already, with its own amount.
        val night = friday.at("01:00")
        val changed = DayEnd().changedTo(3, night)

        assertFalse(changed.isLate(night))
        assertEquals(friday, changed.count(night).toLocalDate())
        // From the next night on
        assertEquals(friday, changed.count(friday.plusDays(1).at("01:00")).toLocalDate())

        // Later than it was, and it's still yesterday: that stays so
        val still = atThree.changedTo(5, friday.at("01:00"))
        assertTrue(still.isLate(friday.at("04:00")))
        // But not when the day had started
        assertFalse(atThree.changedTo(5, friday.at("04:00")).isLate(friday.at("04:00")))
        // During the day it counts for the coming night
        assertTrue(DayEnd().changedTo(3, friday.at("15:00")).isLate(friday.plusDays(1).at("02:00")))
    }
}
