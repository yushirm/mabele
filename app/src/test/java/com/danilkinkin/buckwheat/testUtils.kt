package com.danilkinkin.buckwheat

import android.content.Context
import android.os.Looper
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.data.SpendsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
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

/** Does something slow without blocking the main thread, which a save may be waiting for. */
@OptIn(ExperimentalCoroutinesApi::class)
fun waitFor(block: suspend () -> Unit) {
    val job = CoroutineScope(Dispatchers.IO).async { block() }

    repeat(500) {
        shadowOf(Looper.getMainLooper()).idle()
        if (job.isCompleted) return job.getCompleted()
        Thread.sleep(10)
    }

    error("Still busy after 5 seconds")
}

/** Call after a test that saves. A save still waiting for the main thread would block the next test for good. */
fun finishSaving(context: Context, viewModels: List<SpendsViewModel>) {
    viewModels.forEach { it.viewModelScope.cancel() }
    waitFor { context.budgetDataStore.edit { } }
}
