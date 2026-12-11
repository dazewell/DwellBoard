// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.nearestword

import helium314.keyboard.latin.common.WordBreakIterator
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import helium314.keyboard.latin.utils.TextAtCursor

/**
 * Select word's target: the word at the cursor, or else the closest word on either side, so
 * "hello |" or "hello, |world" still selects something. A tie goes to the word before, the one
 * just typed.
 */
object NearestWord {
    @JvmStatic
    fun find(text: TextAtCursor, spacingAndPunctuations: SpacingAndPunctuations): TextAtCursor.WordAtCursor {
        val iterator = WordBreakIterator.getForSpacingAndPunctuations(spacingAndPunctuations)
        val atCursor = text.getWordAtCursor(iterator)
        if (atCursor.start < atCursor.end) return atCursor
        val (start, end) = bounds(text.text, text.cursorPosition, iterator) ?: return atCursor
        return text.WordAtCursor(start, end)
    }

    /** Bounds of the closest word to [cursor], or null when the text has none. */
    fun bounds(text: CharSequence, cursor: Int, iterator: WordBreakIterator): Pair<Int, Int>? {
        iterator.text = text
        var before = cursor
        while (before > 0 && !isWordChar(Character.codePointBefore(text, before)))
            before -= Character.charCount(Character.codePointBefore(text, before))
        var after = cursor
        while (after < text.length && !isWordChar(Character.codePointAt(text, after)))
            after += Character.charCount(Character.codePointAt(text, after))
        val left = if (before > 0) wordAt(iterator, before) else null
        val right = if (after < text.length) wordAt(iterator, after) else null
        if (left == null) return right
        if (right == null) return left
        return if (cursor - before <= after - cursor) left else right
    }

    private fun wordAt(iterator: WordBreakIterator, offset: Int): Pair<Int, Int>? =
        iterator.getTouchedWordBounds(offset).takeIf { it.first < it.second }

    private fun isWordChar(codePoint: Int) = Character.isLetterOrDigit(codePoint)
}
