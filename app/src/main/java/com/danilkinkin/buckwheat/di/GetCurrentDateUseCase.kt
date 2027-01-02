package com.danilkinkin.buckwheat.di

import java.util.Date
import javax.inject.Inject
import com.danilkinkin.buckwheat.util.timeNow

open class GetCurrentDateUseCase @Inject constructor() {
    open operator fun invoke(): Date {
        return timeNow()
    }
}