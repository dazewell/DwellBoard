// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.wordslide

import helium314.keyboard.dwell.wordsteps.WordStepIterator
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.settings.SpacingAndPunctuations

/**
 * After a hold selected a word, sliding the same finger grows the selection by whole words, to
 * the left or to the right. The held word always stays selected: sliding back shrinks to it, and
 * further on grows to the other side. To the right, the signs that end a sentence are a step of
 * their own. A later slide on space goes on with a [HeldSelection].
 */
class HoldWordSlide {
    private var active = false
    private var startX: Int? = null
    // the word the hold selected, as positions in the text field
    private var word: Pair<Int, Int>? = null

    /** A hold just sent [holdCode]. */
    fun onHold(holdCode: Int) {
        active = selectsWords(holdCode)
        startX = null
        word = null
    }

    /** Goes on with the [HeldSelection] in a new touch that went down at [x]. */
    fun resume(x: Int) {
        active = true
        startX = x
        word = HeldSelection.word
    }

    fun stop() {
        active = false
    }

    /** Returns whether the move belongs to this slide. Every word takes two steps of [stepPx]. */
    fun onMove(x: Int, stepPx: Int, listener: KeyboardActionListener): Boolean {
        if (!active) return false
        // the finger may have drifted during the hold, so count from the first move after it
        val from = startX ?: x.also { startX = it }
        val wordPx = 2 * stepPx
        val steps = (x - from) / wordPx
        // while the text field has not reported the selection yet, keep the travel for the next move
        if (steps != 0 && listener.onSlideWordSelection(this, steps)) startX = from + steps * wordPx
        return true
    }

    /** The selection after [steps] words, forwards in the text if positive. Null if it can't be told. */
    fun target(connection: RichInputConnection, sp: SpacingAndPunctuations, steps: Int): Pair<Int, Int>? {
        if (!connection.hasSelection()) return null
        val start = connection.expectedSelectionStart
        val end = connection.expectedSelectionEnd
        val (wordStart, wordEnd) = word ?: (start to end)
        if (start > wordStart || end < wordEnd) return null // something else changed the selection
        val before = connection.getTextBeforeCursor(CONTEXT, 0) ?: return null
        val selected = connection.getSelectedText(0) ?: return null
        val after = connection.getTextAfterCursor(CONTEXT, 0) ?: return null
        if (selected.length != end - start) return null // the text field has not reported its selection yet
        word = wordStart to wordEnd
        val offset = start - before.length
        val (newStart, newEnd) = slide("$before$selected$after", start - offset, end - offset,
            wordStart - offset, wordEnd - offset, steps, sp)
        return newStart + offset to newEnd + offset
    }

    companion object {
        private const val CONTEXT = 1000 // where the text is cut off counts as a word end, so read well past a long URL

        /** Whether a hold that sent [holdCode] leaves a selection that slides can grow. */
        fun selectsWords(holdCode: Int) =
            holdCode == KeyCode.CLIPBOARD_SELECT_WORD || holdCode == KeyCode.DWELL_EXPAND_SELECTION

        /** Moves the selection [start]..[end] in [text] by [steps] words around the word [wordStart]..[wordEnd]. */
        fun slide(
            text: String, start: Int, end: Int, wordStart: Int, wordEnd: Int, steps: Int, sp: SpacingAndPunctuations,
        ): Pair<Int, Int> {
            val starts = WordStepIterator.forSwipe(sp)
            val ends = WordStepIterator.forSwipe(sp, atWordEnds = true)
            var newStart = start
            var newEnd = end
            repeat(kotlin.math.abs(steps)) {
                // both may share one underlying iterator, so set the text before each use
                if (steps < 0 && newEnd > wordEnd) {
                    ends.text = text
                    newEnd = ends.preceding(newEnd).coerceAtLeast(wordEnd)
                } else if (steps < 0) {
                    starts.text = text
                    newStart = starts.preceding(newStart).coerceAtLeast(0)
                } else if (newStart < wordStart) {
                    starts.text = text
                    newStart = starts.following(newStart).let { if (it == -1) wordStart else it.coerceAtMost(wordStart) }
                } else {
                    ends.text = text
                    newEnd = ends.following(newEnd).let { if (it == -1) text.length else it }
                }
            }
            return newStart to newEnd
        }
    }
}
