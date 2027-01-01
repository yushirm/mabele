package com.danilkinkin.buckwheat.base

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State

/**
 * Goes from 0 to 1 over and over. Stands still on a phone with animations turned off, where a loop of
 * our own would keep starting again without a pause.
 */
@Composable
fun rememberWave(durationMillis: Int = 4000): State<Float> = rememberInfiniteTransition(label = "wave").animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(durationMillis, easing = LinearEasing)),
    label = "wave",
)
