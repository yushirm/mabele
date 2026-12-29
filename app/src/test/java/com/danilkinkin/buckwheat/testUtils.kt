package com.danilkinkin.buckwheat

import android.os.Looper
import androidx.lifecycle.LiveData
import org.robolectric.Shadows.shadowOf

/** Waits for the first value of a LiveData that Room fills in the background. */
fun <T> LiveData<T>.await(): T {
    var result: Result<T>? = null
    observeForever { result = Result.success(it) }

    repeat(500) {
        shadowOf(Looper.getMainLooper()).idle()
        result?.let { return it.getOrThrow() }
        Thread.sleep(10)
    }

    error("LiveData had no value after 5 seconds")
}
