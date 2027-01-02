package com.danilkinkin.buckwheat.util

import android.content.Context
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date

private const val FILE = "day"
private const val HOURS = "endsAt"
private const val FROM = "from"

/** Later than this, it's the next morning. */
const val LATEST_DAY_END = 5

/**
 * When a day ends: at midnight, or [hours] later. [from] is the first night it counts for, so a day that
 * already started never stops again.
 */
data class DayEnd(val hours: Int = 0, val from: LocalDate = LocalDate.MIN) {
    /** Whether it's still yesterday. */
    fun isLate(now: LocalDateTime) = now.hour < hours && now.toLocalDate() >= from

    /**
     * What the app takes [now] for. After midnight that's the last minute of the day before, so everything
     * that asks for the day gets the right one. Later is still later, or the history would be out of order.
     */
    fun count(now: LocalDateTime): LocalDateTime {
        if (!isLate(now)) return now

        val midnight = now.toLocalDate().atStartOfDay()
        // Squeezes the hours into 59 seconds. In thousandths, so two spends still have their own moment.
        val squeezed = Duration.between(midnight, now).toMillis() * 59 / (hours * 60 * 60)

        return midnight.minusMinutes(1).plus(Duration.ofMillis(squeezed))
    }

    /** When the next day starts. */
    fun nextDay(now: LocalDateTime): LocalDateTime =
        if (isLate(now)) now.toLocalDate().atTime(hours, 0) else now.toLocalDate().plusDays(1).atTime(hours, 0)

    /** The same, but ending at [newHours]. */
    fun changedTo(newHours: Int, now: LocalDateTime): DayEnd {
        val today = now.toLocalDate()
        val new = DayEnd(newHours, today)

        return if (new.isLate(now) && !isLate(now)) new.copy(from = today.plusDays(1)) else new
    }
}

/**
 * Kept in memory, because the day is asked for everywhere and can't be waited for. It's in
 * SharedPreferences and not in a DataStore for the same reason: it has to be there before anything else.
 */
object DayClock {
    @Volatile
    var dayEnd = DayEnd()
        private set

    fun load(context: Context) {
        val stored = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val from = stored.getString(FROM, null)

        dayEnd = if (from == null) DayEnd() else
            DayEnd(stored.getInt(HOURS, 0).coerceIn(0, LATEST_DAY_END), LocalDate.parse(from))
    }

    fun set(context: Context, hours: Int) {
        val new = dayEnd.changedTo(hours, LocalDateTime.now())

        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt(HOURS, new.hours)
            .putString(FROM, new.from.toString())
            .apply()
        dayEnd = new
    }
}

/** Now, or the end of yesterday when the day ends later. Use this instead of Date(). */
fun timeNow(): Date {
    val now = LocalDateTime.now()

    return if (!DayClock.dayEnd.isLate(now)) Date() else
        Date.from(DayClock.dayEnd.count(now).atZone(ZoneId.systemDefault()).toInstant())
}

/** The day it is for the app. Use this instead of LocalDate.now(). */
fun dayNow(): LocalDate = DayClock.dayEnd.count(LocalDateTime.now()).toLocalDate()
