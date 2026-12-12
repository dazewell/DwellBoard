// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.resize

import kotlin.math.abs

/** Drag geometry of the resize mode, kept free of Android classes. */
internal object ResizeMath {
    enum class Edge { TOP, BOTTOM, LEFT, RIGHT }

    /**
     * The edge a touch at [x], [y] grabs, or null if all are further away than [reach].
     * Anything outside the frame counts as on the edge it is past, so the strip above the keys
     * grabs the top. Top and bottom win ties, i.e. the corners.
     */
    fun pickEdge(x: Float, y: Float, left: Float, top: Float, right: Float, bottom: Float, reach: Float): Edge? {
        fun distance(edge: Edge) = when (edge) {
            Edge.TOP -> y - top
            Edge.BOTTOM -> bottom - y
            Edge.LEFT -> x - left
            Edge.RIGHT -> right - x
        }.coerceAtLeast(0f)
        return Edge.entries.minBy { distance(it) }.takeIf { distance(it) <= reach }
    }

    /**
     * Where to put the grip for a frame edge at [edge]: on it, or at [limit] if the edge is further out, i.e. where the
     * system takes swipes for itself. Never past the [middle], so grips of opposite edges don't swap on a tiny keyboard.
     */
    fun gripPosition(edge: Float, limit: Float, middle: Float) =
        if (edge < middle) edge.coerceAtLeast(limit).coerceAtMost(middle)
        else edge.coerceAtMost(limit).coerceAtLeast(middle)

    /** How far a finger moved by [dx], [dy] pushes [edge] towards a bigger value: taller keyboard or wider padding. */
    fun growth(edge: Edge, dx: Float, dy: Float) = when (edge) {
        Edge.TOP, Edge.BOTTOM -> -dy
        Edge.LEFT -> dx
        Edge.RIGHT -> -dx
    }

    /**
     * Scale after dragging by [delta] px from [start], where a scale of 1 is [base] px.
     * Within [snap] px of [default] it becomes exactly the default, which a drag would never hit otherwise.
     */
    fun scale(start: Float, delta: Float, base: Float, default: Float, range: ClosedFloatingPointRange<Float>, snap: Float): Float {
        val scale = (start + delta / base).coerceIn(range)
        return if (abs(scale - default) * base <= snap) default else scale
    }

    /** Every applied step rebuilds the keyboard, so skip those under [step] px unless they land on the default or a limit. */
    fun isWorthApplying(old: Float, new: Float, base: Float, default: Float, range: ClosedFloatingPointRange<Float>, step: Float) =
        new != old && (abs(new - old) * base >= step || new == default || new == range.start || new == range.endInclusive)
}
