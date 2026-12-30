package com.danilkinkin.buckwheat.base

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Sheets don't have the activity's launcher by themselves, so it's handed over. */
@Composable
fun <T> WithResultsFrom(
    owner: ActivityResultRegistryOwner,
    content: @Composable () -> T,
): T {
    var result: T? = null

    CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        result = content()
    }

    return result!!
}
