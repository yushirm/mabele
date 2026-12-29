package com.danilkinkin.buckwheat.di

import com.danilkinkin.buckwheat.util.toDate
import java.time.LocalDateTime
import java.util.Date

class FakeGetCurrentDateUseCase: GetCurrentDateUseCase() {
    // Fixed, so results never depend on when the tests run.
    var value: Date = LocalDateTime.of(2026, 1, 5, 12, 0).toDate()

    override operator fun invoke(): Date {
        return value
    }
}