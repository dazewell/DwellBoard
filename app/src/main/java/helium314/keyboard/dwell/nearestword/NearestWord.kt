// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.nearestword

import helium314.keyboard.compat.CompatBreakIterator
import helium314.keyboard.dwell.wordsteps.WordStepIterator
import helium314.keyboard.latin.common.WordBreakIterator
import helium314.keyboard.latin.common.isEmoji
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import helium314.keyboard.latin.utils.TextAtCursor

/**
 * Select word's target: the word at the cursor, or else the closest word on either side, so
 * "hello |" or "hello, |world" still selects something. A tie goes to the word before, the one
 * just typed. An emoji counts as a word of its own, as it does for word swipes.
 */
object NearestWord {
    @JvmStatic
    fun find(text: TextAtCursor, spacingAndPunctuations: SpacingAndPunctuations): TextAtCursor.WordAtCursor {
        // before the word iterator, which takes the emoji in "great.😀" for a part of a web address
        touchedEmoji(text.text, text.cursorPosition)?.let { return text.WordAtCursor(it.first, it.second) }
        val iterator = WordBreakIterator.getForSpacingAndPunctuations(spacingAndPunctuations)
        val atCursor = text.getWordAtCursor(iterator)
        val joinLetters = spacingAndPunctuations.mCurrentLanguageHasSpaces
        val touched = if (joinLetters) wholeWord(text.text, atCursor.start, atCursor.end) else atCursor.start to atCursor.end
        val (start, end) = touched.takeIf { it.first < it.second }
            ?: bounds(text.text, text.cursorPosition, iterator, joinLetters) ?: return atCursor
        return text.WordAtCursor(start, end)
    }

    /** Bounds of the closest word or emoji to [cursor], or null when the text has none. */
    fun bounds(text: CharSequence, cursor: Int, iterator: WordBreakIterator, joinLetters: Boolean = false): Pair<Int, Int>? {
        var before = cursor
        var emojiBefore = emojiEndingAt(text, before)
        while (before > 0 && emojiBefore == null && !isWordChar(Character.codePointBefore(text, before))) {
            before -= Character.charCount(Character.codePointBefore(text, before))
            emojiBefore = emojiEndingAt(text, before)
        }
        var after = cursor
        var emojiAfter = emojiStartingAt(text, after)
        while (after < text.length && emojiAfter == null && !isWordChar(Character.codePointAt(text, after))) {
            after += Character.charCount(Character.codePointAt(text, after))
            emojiAfter = emojiStartingAt(text, after)
        }
        iterator.text = text // only now, the emoji lookup may use the same underlying iterator
        val left = emojiBefore ?: if (before > 0) wordAt(iterator, before, joinLetters) else null
        val right = emojiAfter ?: if (after < text.length) wordAt(iterator, after, joinLetters) else null
        if (left == null) return right
        if (right == null) return left
        return if (cursor - before <= after - cursor) left else right
    }

    /** The emoji at [cursor], unless the cursor touches a letter or digit, where the word wins. */
    private fun touchedEmoji(text: CharSequence, cursor: Int): Pair<Int, Int>? {
        // looked up before the letter check, because a keycap emoji starts with a digit
        val before = emojiEndingAt(text, cursor)
        val after = emojiStartingAt(text, cursor)
        // a word can end in accents or vowel signs, as in Hindi
        var letterEnd = cursor
        while (letterEnd > 0 && isMark(Character.codePointBefore(text, letterEnd)))
            letterEnd -= Character.charCount(Character.codePointBefore(text, letterEnd))
        if (before == null && letterEnd > 0 && isWordChar(Character.codePointBefore(text, letterEnd))) return null
        if (after == null && cursor < text.length && isWordChar(Character.codePointAt(text, cursor))) return null
        return before ?: after
    }

    private fun emojiEndingAt(text: CharSequence, end: Int): Pair<Int, Int>? {
        if (end <= 0) return null
        val graphemes = CompatBreakIterator.graphemeInstance
        graphemes.text = text
        return emojiOrNull(text, graphemes.preceding(end), end)
    }

    fun emojiStartingAt(text: CharSequence, start: Int): Pair<Int, Int>? {
        if (start >= text.length) return null
        val graphemes = CompatBreakIterator.graphemeInstance
        graphemes.text = text
        return emojiOrNull(text, start, graphemes.following(start))
    }

    private fun emojiOrNull(text: CharSequence, start: Int, end: Int): Pair<Int, Int>? =
        if (start in 0..<end && isEmoji(text.substring(start, end))) start to end else null

    private fun wordAt(iterator: WordBreakIterator, offset: Int, joinLetters: Boolean): Pair<Int, Int>? =
        iterator.getTouchedWordBounds(offset)
            .let { if (joinLetters) wholeWord(iterator.text, it.first, it.second) else it }
            .takeIf { it.first < it.second }

    /**
     * The word iterator only knows letters of the subtype's script: with a Russian layout it finds no
     * word in "Great". So this takes [from]..[to], or the letter touching it if empty, to the ends of the word.
     * The digit and marks of a keycap emoji would count as letters, so an emoji ends the word.
     */
    private fun wholeWord(text: CharSequence, from: Int, to: Int): Pair<Int, Int> {
        var start = from
        var end = to
        if (start == end) {
            if (start > 0 && WordStepIterator.isWordChar(Character.codePointBefore(text, start)) && emojiEndingAt(text, start) == null)
                start -= Character.charCount(Character.codePointBefore(text, start))
            else if (end < text.length && WordStepIterator.isWordChar(Character.codePointAt(text, end)) && emojiStartingAt(text, end) == null)
                end += Character.charCount(Character.codePointAt(text, end))
            else return from to to
        }
        while (WordStepIterator.isInsideWord(text, start) && emojiEndingAt(text, start) == null)
            start -= Character.charCount(Character.codePointBefore(text, start))
        while (WordStepIterator.isInsideWord(text, end) && emojiStartingAt(text, end) == null)
            end += Character.charCount(Character.codePointAt(text, end))
        return start to end
    }

    private fun isWordChar(codePoint: Int) = Character.isLetterOrDigit(codePoint)

    private fun isMark(codePoint: Int) = when (Character.getType(codePoint).toByte()) {
        Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
        else -> false
    }
}
