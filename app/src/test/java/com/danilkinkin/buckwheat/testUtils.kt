package com.danilkinkin.buckwheat

import android.os.Looper
import androidx.lifecycle.LiveData
import org.robolectric.Shadows.shadowOf

/** Waits for the first value of a LiveData that Room fills in the background. */
fun <T : Any> LiveData<T>.await(): T {
    var result: T? = null
    observeForever { result = it }

    repeat(500) {
        shadowOf(Looper.getMainLooper()).idle()
        result?.let { value -> return value }
        Thread.sleep(10)
    }

    error("LiveData had no value after 5 seconds")
}
