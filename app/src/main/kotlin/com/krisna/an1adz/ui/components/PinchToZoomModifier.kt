package com.krisna.an1adz.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs

fun Modifier.twoFingerPinchToZoom(
    onZoomChange: (Float) -> Unit,
    onDoubleTap: (() -> Unit)? = null
): Modifier = composed {
    val currentOnZoomChange by rememberUpdatedState(onZoomChange)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)

    val pinchModifier = this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent()
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount >= 2) {
                    val zoom = event.calculateZoom()
                    if (abs(zoom - 1f) > 0.002f) {
                        currentOnZoomChange(zoom)
                    }
                    event.changes.forEach { change ->
                        if (change.positionChanged()) {
                            change.consume()
                        }
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }

    if (currentOnDoubleTap != null) {
        pinchModifier.pointerInput(Unit) {
            detectTapGestures(
                onDoubleTap = {
                    currentOnDoubleTap?.invoke()
                }
            )
        }
    } else {
        pinchModifier
    }
}
