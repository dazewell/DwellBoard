// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.wordsteps

import helium314.keyboard.compat.CompatBreakIterator
import helium314.keyboard.dwell.expandselection.ExpandSelection
import helium314.keyboard.latin.common.WordBreakIterator
import helium314.keyboard.latin.common.codePointAt
import helium314.keyboard.latin.common.codePointBefore
import helium314.keyboard.latin.settings.SpacingAndPunctuations

/**
 * Word steps for delete and enter swipe. The word iterator also counts a run of spaces or
 * punctuation as a word, so one step could select " word" and the next "word". Here only the
 * boundaries where a word starts count, so spaces and punctuation go along with the word before them.
 * With [atWordEnds] only those where a word ends count, for a selection that grows forwards. There
 * the end of a sentence counts too, or a step would go from "one" in "one. Two" right to "Two".
 */
class WordStepIterator(
    private val words: CompatBreakIterator,
    // the word iterator only knows letters of the subtype's script, and splits text in any other
    // script into single letters. Where words are separated by spaces, two letters never split.
    private val joinLetters: Boolean = false,
    private val atWordEnds: Boolean = false,
    private val isTerminator: (Char) -> Boolean = { false },
) : CompatBreakIterator {
    override var text: CharSequence
        get() = words.text
        set(value) {
            words.text = value
            index = 0
        }
    private var index = 0

    override fun current() = index

    override fun first(): Int {
        index = 0
        return index
    }

    override fun last(): Int {
        index = text.length
        return index
    }

    // stepsToCharCount keeps stepping after -1, and the ICU word iterator turns -1 back into 0
    override fun following(offset: Int): Int {
        if (offset < 0) {
            index = -1
            return index
        }
        var i = words.following(offset)
        while (i != -1 && !isStop(i)) i = words.following(i)
        index = i
        return index
    }

    override fun preceding(offset: Int): Int {
        if (offset < 0) {
            index = -1
            return index
        }
        var i = words.preceding(offset)
        while (i != -1 && !isStop(i)) i = words.preceding(i)
        index = i
        return index
    }

    override fun isBoundary(offset: Int) = words.isBoundary(offset) && isStop(offset)

    /** The end of the word [offset] is inside of, or [offset] itself when it is not inside a word. */
    fun endOfWordAround(offset: Int): Int {
        if (offset <= 0 || offset >= text.length) return offset
        if (!joinLetters) {
            if (!isWordChar(text.codePointAt(offset)) || words.isBoundary(offset)) return offset
            return words.following(offset).let { if (it == -1) text.length else it }
        }
        var i = offset
        while (i < text.length && isInsideWord(text, i)) i += Character.charCount(text.codePointAt(i))
        return i
    }

    // the ends of the text are where the caller's selection stops, so they always count
    private fun isStop(offset: Int): Boolean {
        if (offset <= 0 || offset >= text.length) return true
        // the character that has to belong to the word: the one after its start, or before its end
        val cp = if (atWordEnds) text.codePointBefore(offset) else text.codePointAt(offset)
        // isSpaceChar adds no-break spaces, which web editors write for doubled and trailing spaces
        if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) return false
        if (isPunctuation(cp) && !(atWordEnds && (endsWithConnector(offset, cp) || endsSentence(offset)))) return false
        return !joinLetters || !isInsideWord(text, offset)
    }

    // the word iterator counts a closing apostrophe or hyphen as part of the word, as in dogs', and then
    // has no boundary before it
    private fun endsWithConnector(offset: Int, connector: Int): Boolean {
        val connectorStart = offset - Character.charCount(connector)
        return connector in connectors && connectorStart > 0
            && isWordChar(text.codePointBefore(connectorStart)) && !words.isBoundary(connectorStart)
    }

    // after the last of the signs in "what?!" or "(yes.)", but not in "3.14", "a.m.," or "example.com"
    private fun endsSentence(offset: Int): Boolean {
        if (isTerminator(text[offset]) || isClosing(offset)) return false
        var end = offset
        while (end > 0 && isClosing(end - 1)) end--
        if (end == 0 || !isTerminator(text[end - 1])) return false
        val next = text.codePointAt(offset)
        return text[end - 1] in ExpandSelection.WIDE_TERMINATORS || !isWordChar(next) && !isPunctuation(next)
    }

    // “ and ‘ open a quote, except in „this“ style
    private fun isClosing(index: Int) = when (val c = text[index]) {
        '“' -> closesLow('„', c, index)
        '‘' -> closesLow('‚', c, index)
        else -> c in ExpandSelection.CLOSING
    }

    private fun closesLow(low: Char, high: Char, index: Int) =
        text.lastIndexOf(low, index - 1) > text.lastIndexOf(high, index - 1)

    private fun isPunctuation(cp: Int) = when (Character.getType(cp).toByte()) {
        Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
        Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
        Character.OTHER_PUNCTUATION -> true
        else -> false
    }

    companion object {
        @JvmStatic
        @JvmOverloads
        fun forSwipe(sp: SpacingAndPunctuations, atWordEnds: Boolean = false) =
            WordStepIterator(WordBreakIterator.getForSpacingAndPunctuations(sp), sp.mCurrentLanguageHasSpaces, atWordEnds) {
                ExpandSelection.isTerminator(it, sp)
            }

        private val connectors = intArrayOf('\''.code, '\u2019'.code, '-'.code)

        /** Between two letters of any script, or next to an apostrophe or hyphen inside a word, as in don't or e-mail. */
        internal fun isInsideWord(text: CharSequence, offset: Int): Boolean {
            if (offset <= 0 || offset >= text.length) return false
            val before = text.codePointBefore(offset)
            val after = text.codePointAt(offset)
            if (isWordChar(before)) {
                if (isWordChar(after)) return true
                val next = offset + Character.charCount(after)
                return after in connectors && next < text.length && isWordChar(text.codePointAt(next))
            }
            val connectorStart = offset - Character.charCount(before)
            return before in connectors && isWordChar(after)
                && connectorStart > 0 && isWordChar(text.codePointBefore(connectorStart))
        }

        internal fun isWordChar(cp: Int) = Character.isLetterOrDigit(cp) || when (Character.getType(cp).toByte()) {
            Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
            else -> false
        }
    }
}
