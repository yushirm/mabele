package com.danilkinkin.buckwheat.whatsnew

import com.danilkinkin.buckwheat.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {
    @Test
    fun tellsItAfterAnUpdate() {
        // Never heard of it, with a budget from an older version
        assertTrue(hasNews(seen = null, hasBudget = true, now = 75))
        // Everything is new for someone who just started
        assertFalse(hasNews(seen = null, hasBudget = false, now = 75))
        assertTrue(hasNews(seen = 74, hasBudget = true, now = 75))
        assertFalse(hasNews(seen = 75, hasBudget = true, now = 75))
        // An update without anything to tell
        assertFalse(hasNews(seen = NEWS.first().versionCode, hasBudget = true, now = NEWS.first().versionCode + 1))
    }

    @Test
    fun theNewestComesFirstAndNothingIsFromTheFuture() {
        assertEquals(NEWS.sortedByDescending { it.versionCode }, NEWS)
        assertEquals(NEWS.size, NEWS.map { it.versionCode }.toSet().size)
        assertTrue(NEWS.first().versionCode <= BuildConfig.VERSION_CODE)
        assertTrue(NEWS.all { it.points.isNotEmpty() })
    }
}
