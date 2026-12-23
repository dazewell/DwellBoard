// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.wordslide

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HeldSelectionTest {
    @AfterTest fun clear() = HeldSelection.clear()

    private fun hold(start: Int, end: Int) = HeldSelection.hold { HeldSelection.onSelectWord(start, end) }

    @Test fun aHeldWordCountsOnceTheFieldHasIt() {
        hold(4, 7)
        assertFalse(HeldSelection.isSelected(5, 5))
        assertTrue(HeldSelection.isSelected(4, 7))
    }

    @Test fun slidingKeepsTheWord() {
        hold(4, 7)
        HeldSelection.onSlide(0, 7)
        assertTrue(HeldSelection.isSelected(0, 7))
        assertFalse(HeldSelection.isSelected(4, 7))
        assertEquals(4 to 7, HeldSelection.word)
    }

    @Test fun otherSelectionsDoNotCount() {
        HeldSelection.onSelectWord(4, 7) // toolbar key
        assertFalse(HeldSelection.isSelected(4, 7))
        HeldSelection.onSlide(0, 7) // after a hold on enter
        assertFalse(HeldSelection.isSelected(0, 7))
        hold(4, 7)
        HeldSelection.onSelectWord(4, 7)
        assertFalse(HeldSelection.isSelected(4, 7))
    }

    @Test fun aHoldThatFindsNoWordForgetsTheLastOne() {
        hold(4, 7)
        hold(9, 9)
        assertFalse(HeldSelection.isSelected(9, 9))
        hold(4, 7)
        HeldSelection.hold { } // no text field
        assertNull(HeldSelection.word)
    }
}
