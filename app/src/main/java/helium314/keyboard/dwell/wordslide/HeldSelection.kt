// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.wordslide

import helium314.keyboard.latin.RichInputConnection

/**
 * The selection started by holding space, remembered after the finger lifts so the next touch on
 * space can go on with it. It only counts while the text field still has exactly this selection,
 * so one made or changed any other way is left alone. Main thread only.
 */
object HeldSelection {
    /** The word the hold selected, as positions in the text field. */
    var word: Pair<Int, Int>? = null
        private set
    // what is selected now: the word and whatever slides added to it
    private var range: Pair<Int, Int>? = null
    private var holding = false

    /** Runs [select], keeping the word it selects. */
    fun hold(select: () -> Unit) {
        clear()
        holding = true
        try {
            select()
        } finally {
            holding = false
        }
    }

    /** Select word or expand selection is about to select [start]..[end], for a hold or for the toolbar key. */
    @JvmStatic
    fun onSelectWord(start: Int, end: Int) {
        word = if (holding && start < end) start to end else null
        range = word
    }

    /** A slide changed the selection. It may belong to a hold on another key, which is not kept. */
    fun onSlide(start: Int, end: Int) {
        if (word != null) range = start to end
    }

    fun isSelected(connection: RichInputConnection) =
        isSelected(connection.expectedSelectionStart, connection.expectedSelectionEnd)

    fun isSelected(start: Int, end: Int): Boolean = range?.let { it.first == start && it.second == end } ?: false

    @JvmStatic
    fun clear() {
        word = null
        range = null
    }
}
