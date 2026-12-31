package com.danilkinkin.buckwheat.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer

/** Whether each of these has had a value, null included. Also keeps them from going stale. */
@Composable
fun isLoaded(vararg data: LiveData<*>): Boolean {
    var isLoaded by remember { mutableStateOf(data.all { it.isInitialized }) }

    DisposableEffect(Unit) {
        val observer = Observer<Any?> { isLoaded = data.all { it.isInitialized } }
        data.forEach { it.observeForever(observer) }

        onDispose { data.forEach { it.removeObserver(observer) } }
    }

    return isLoaded
}
