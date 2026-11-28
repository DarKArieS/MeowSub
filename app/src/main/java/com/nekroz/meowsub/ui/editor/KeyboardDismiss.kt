package com.nekroz.meowsub.ui.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager

/** Where a screen's text fields are, so a tap can tell whether it landed on one. */
class TextFieldRegions {
    private val fields = HashMap<Any, LayoutCoordinates>()
    internal var root: LayoutCoordinates? = null

    internal fun put(key: Any, coordinates: LayoutCoordinates) {
        fields[key] = coordinates
    }

    internal fun remove(key: Any) {
        fields.remove(key)
    }

    /** Whether [rootPosition], relative to the screen root, is on one of the text fields. */
    internal fun isOnTextField(rootPosition: Offset): Boolean {
        val root = root?.takeIf { it.isAttached } ?: return true
        val position = root.localToWindow(rootPosition)
        return fields.values.any { it.isAttached && it.boundsInWindow().contains(position) }
    }
}

/** The regions of the screen being shown; null outside one that dismisses the keyboard. */
val LocalTextFieldRegions = staticCompositionLocalOf<TextFieldRegions?> { null }

/** Marks this text field as a place where tapping keeps the keyboard open. */
@Composable
fun Modifier.keepsKeyboardOnTap(): Modifier {
    val regions = LocalTextFieldRegions.current ?: return this
    val key = remember { Any() }
    DisposableEffect(regions, key) { onDispose { regions.remove(key) } }
    return onGloballyPositioned { regions.put(key, it) }
}

/**
 * For a screen's root: clears focus, which closes the on-screen keyboard, when a tap lands
 * anywhere outside the text fields marked with [keepsKeyboardOnTap]. Drags and scrolls (moving
 * past the touch slop) are left alone.
 *
 * It watches the Initial pass and consumes nothing, so the tapped button or row still gets its
 * click; focus is cleared first, so an edited time field commits before that click runs.
 */
@Composable
fun Modifier.dismissKeyboardOnTapOutside(regions: TextFieldRegions): Modifier {
    val focusManager = LocalFocusManager.current
    return onGloballyPositioned { regions.root = it }
        .pointerInput(regions, focusManager) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val slop = viewConfiguration.touchSlop
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if ((change.position - down.position).getDistance() > slop) return@awaitEachGesture
                    if (!change.pressed) break
                }
                if (!regions.isOnTextField(down.position)) focusManager.clearFocus()
            }
        }
}
