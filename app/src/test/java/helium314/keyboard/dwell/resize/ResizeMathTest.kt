// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.resize

import helium314.keyboard.dwell.resize.ResizeMath.Edge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResizeMathTest {
    // keys from 100,200 to 900,800
    private fun pick(x: Float, y: Float) = ResizeMath.pickEdge(x, y, 100f, 200f, 900f, 800f, 120f)

    @Test fun picksNearestEdge() {
        assertEquals(Edge.TOP, pick(500f, 260f))
        assertEquals(Edge.BOTTOM, pick(500f, 750f))
        assertEquals(Edge.LEFT, pick(150f, 500f))
        assertEquals(Edge.RIGHT, pick(850f, 500f))
    }

    @Test fun middleGrabsNothing() = assertNull(pick(500f, 500f))

    @Test fun outsideGrabsTheEdgeItIsPast() {
        assertEquals(Edge.TOP, pick(500f, 50f))
        assertEquals(Edge.BOTTOM, pick(500f, 900f))
        assertEquals(Edge.LEFT, pick(0f, 500f))
        assertEquals(Edge.RIGHT, pick(1000f, 500f))
    }

    @Test fun cornersGoToTopAndBottom() {
        assertEquals(Edge.TOP, pick(50f, 100f))
        assertEquals(Edge.BOTTOM, pick(950f, 850f))
    }

    @Test fun gripStaysOnAnEdgeThatIsClearOfSystemGestures() {
        assertEquals(150f, ResizeMath.gripPosition(150f, 50f, 500f))
        assertEquals(850f, ResizeMath.gripPosition(850f, 950f, 500f))
    }

    @Test fun gripMovesInwardsFromAnEdgeInTheGestureZone() {
        assertEquals(50f, ResizeMath.gripPosition(0f, 50f, 500f))
        assertEquals(950f, ResizeMath.gripPosition(1000f, 950f, 500f))
    }

    @Test fun gripStopsAtTheMiddle() {
        assertEquals(60f, ResizeMath.gripPosition(0f, 90f, 60f))
        assertEquals(60f, ResizeMath.gripPosition(120f, 30f, 60f))
    }

    @Test fun draggingOutwardsOrInwardsGrowsTheValue() {
        assertEquals(30f, ResizeMath.growth(Edge.TOP, 5f, -30f))
        assertEquals(30f, ResizeMath.growth(Edge.BOTTOM, 5f, -30f))
        assertEquals(30f, ResizeMath.growth(Edge.LEFT, 30f, 5f))
        assertEquals(30f, ResizeMath.growth(Edge.RIGHT, -30f, 5f))
    }

    private val range = 0.3f..1.5f

    @Test fun scaleFollowsTheFinger() =
        assertEquals(1.2f, ResizeMath.scale(1f, 100f, 500f, 1f, range, 10f), 1e-6f)

    @Test fun scaleStaysInRange() {
        assertEquals(1.5f, ResizeMath.scale(1f, 9000f, 500f, 1f, range, 10f))
        assertEquals(0.3f, ResizeMath.scale(1f, -9000f, 500f, 1f, range, 10f))
    }

    @Test fun scaleSnapsToDefault() {
        assertEquals(1f, ResizeMath.scale(1.2f, -95f, 500f, 1f, range, 10f))
        assertEquals(0f, ResizeMath.scale(0.5f, -46f, 100f, 0f, 0f..3f, 10f))
    }

    @Test fun tinyStepsAreSkippedExceptOntoDefaultOrLimit() {
        assertFalse(ResizeMath.isWorthApplying(1.2f, 1.2f, 500f, 1f, range, 2f))
        assertFalse(ResizeMath.isWorthApplying(1.2f, 1.201f, 500f, 1f, range, 2f))
        assertTrue(ResizeMath.isWorthApplying(1.2f, 1.21f, 500f, 1f, range, 2f))
        assertTrue(ResizeMath.isWorthApplying(1.001f, 1f, 500f, 1f, range, 2f))
        assertTrue(ResizeMath.isWorthApplying(1.499f, 1.5f, 500f, 1f, range, 2f))
    }
}
