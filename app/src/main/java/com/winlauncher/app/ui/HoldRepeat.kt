package com.winlauncher.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * A key that keeps working while held, like a phone keyboard's delete key: one step on touch, then after
 * 400 ms it repeats, first every 110 ms and after a few steps every 50 ms, until the finger lifts.
 * [onStep] gets true for the first step (the touch) and false for each repeat. It drives [source] so the
 * key's pressed look still works.
 */
fun Modifier.holdRepeat(source: MutableInteractionSource, onStep: (first: Boolean) -> Unit): Modifier = composed {
    val scope = rememberCoroutineScope()
    val step by rememberUpdatedState(onStep)
    this
        .semantics { role = Role.Button; onClick { step(true); true } }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val press = PressInteraction.Press(down.position)
                scope.launch { source.emit(press) }
                step(true)
                val repeat: Job = scope.launch {
                    delay(400)
                    var n = 0
                    while (isActive) {
                        step(false)
                        n++
                        delay(if (n < 6) 110L else 50L)
                    }
                }
                val up = waitForUpOrCancellation()
                repeat.cancel()
                up?.consume()
                scope.launch { source.emit(if (up != null) PressInteraction.Release(press) else PressInteraction.Cancel(press)) }
            }
        }
}
