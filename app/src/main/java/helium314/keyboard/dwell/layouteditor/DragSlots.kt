// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.layouteditor

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// Window coordinates work across independently scrolling rows and in the popup sheet.
internal class DragSlots {
    private val bounds = mutableMapOf<Slot, Rect>()
    private var source by mutableStateOf<Slot?>(null)
    private var target by mutableStateOf<Slot?>(null)

    private fun clear() {
        source = null
        target = null
    }

    @Composable
    fun Item(slot: Slot, move: ((Slot) -> Unit)?, content: @Composable () -> Unit) {
        DisposableEffect(slot) { onDispose { bounds.remove(slot) } }
        val latestMove by rememberUpdatedState(move)
        var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        val border = if (target == slot) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
            else Modifier
        Box(Modifier.onGloballyPositioned {
            origin = it.positionInWindow()
            bounds[slot] = it.boundsInWindow()
        }.then(if (move == null) Modifier else Modifier.pointerInput(slot) {
            detectDragGesturesAfterLongPress(
                onDragStart = { source = slot },
                onDragCancel = { clear() },
                onDragEnd = {
                    val drop = target
                    clear()
                    if (drop != null && drop != slot) latestMove?.invoke(drop)
                },
                onDrag = { change, _ ->
                    change.consume()
                    val point = origin + change.position
                    target = bounds.entries.firstOrNull { it.value.contains(point) }?.key
                }
            )
        }).then(border).padding(2.dp).alpha(if (source == slot) 0.45f else 1f)) {
            content()
        }
    }
}
