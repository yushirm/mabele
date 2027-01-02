package com.danilkinkin.buckwheat.base

import androidx.compose.ui.window.DialogProperties

/**
 * For a dialog with a text field and more, together with Modifier.imePadding(). Without these two, its
 * buttons end up under the phone's keyboard once it's too high to fit above it.
 */
val TYPING_DIALOG = DialogProperties(decorFitsSystemWindows = false)
