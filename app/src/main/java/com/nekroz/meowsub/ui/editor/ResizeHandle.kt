package com.nekroz.meowsub.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Thin divider between two panels: drag across it to resize them, double-tap to restore the
 * default. [Orientation.Vertical] is a horizontal strip dragged up/down (under the waveform);
 * [Orientation.Horizontal] a vertical strip dragged left/right (beside the video). Compose's
 * minimum touch target still lets a finger grab it a little outside the strip, where no
 * neighbouring control is hit.
 */
@Composable
fun ResizeHandle(
    description: String,
    onDrag: (Float) -> Unit,
    onDragStopped: () -> Unit,
    onReset: () -> Unit,
    orientation: Orientation = Orientation.Vertical,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val vertical = orientation == Orientation.Vertical
    Box(
        modifier
            .then(if (vertical) Modifier.fillMaxWidth().height(8.dp) else Modifier.fillMaxHeight().width(8.dp))
            .background(cs.surfaceContainer)
            .draggable(
                state = rememberDraggableState(onDrag),
                orientation = orientation,
                onDragStopped = { onDragStopped() },
            )
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onReset() }) }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .then(if (vertical) Modifier.size(width = 32.dp, height = 3.dp) else Modifier.size(width = 3.dp, height = 32.dp))
                .background(cs.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(1.5.dp))
        )
    }
}
