package com.danilkinkin.buckwheat

import android.os.Looper
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import org.robolectric.Shadows.shadowOf

/** Waits for the first value of a LiveData that Room fills in the background. */
fun <T> LiveData<T>.await(): T {
    var result: Result<T>? = null
    val observer = Observer<T> { result = Result.success(it) }
    observeForever(observer)

    try {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            result?.let { return it.getOrThrow() }
            Thread.sleep(10)
        }
    } finally {
        // Left watching, it would read the database again after the test closed it
        removeObserver(observer)
    }

    error("LiveData had no value after 5 seconds")
}
