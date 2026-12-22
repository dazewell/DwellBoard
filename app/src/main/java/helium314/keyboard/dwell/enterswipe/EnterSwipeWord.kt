// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.enterswipe

import helium314.keyboard.dwell.wordsteps.WordStepIterator
import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.settings.SpacingAndPunctuations

/**
 * Enter swipe in Words mode only moves the start of the selection. When it starts inside a word,
 * the end has to move to the end of that word, or only the part before the cursor gets selected.
 */
class EnterSwipeWord(private val connection: RichInputConnection) {
    /** Where the cursor was when the swipe began, to put it back when the selection is taken back. */
    var startCursor: Int? = null

    /** The selection end for a move of [steps]. Only the first step to the left can change it. */
    fun end(steps: Int, sp: SpacingAndPunctuations): Int {
        val end = connection.expectedSelectionEnd
        if (steps > 0 || connection.hasSelection()) return end
        startCursor = end
        val before = connection.getTextBeforeCursor(CONTEXT_BEFORE, 0) ?: return end
        val after = connection.getTextAfterCursor(MAX_REST_OF_WORD, 0) ?: return end
        return end + charsToWordEnd(before, after, sp)
    }

    companion object {
        private const val CONTEXT_BEFORE = 50 // only tells whether the cursor is inside a word
        private const val MAX_REST_OF_WORD = 1000 // long enough for a URL, where a cut-off would end the selection

        /** How far the word around the cursor reaches into [after], 0 if the cursor is not inside a word. */
        fun charsToWordEnd(before: CharSequence, after: CharSequence, sp: SpacingAndPunctuations): Int {
            val iterator = WordStepIterator.forSwipe(sp)
            iterator.text = "$before$after"
            return iterator.endOfWordAround(before.length) - before.length
        }
    }
}
