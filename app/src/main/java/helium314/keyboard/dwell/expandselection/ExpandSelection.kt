// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.expandselection

import helium314.keyboard.dwell.nearestword.NearestWord
import helium314.keyboard.dwell.wordslide.HeldSelection
import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import helium314.keyboard.latin.utils.TextAtCursor

/**
 * Selects the closest word like Select word, then grows the selection each time it runs: the
 * sentence, the line, the paragraph up to the next blank line, all text. Inside quotes or brackets
 * it first grows to the text between them, then takes the quotes or brackets too.
 */
object ExpandSelection {
    private const val CONTEXT = 5000 // read on each side of the selection

    @JvmStatic
    fun run(connection: RichInputConnection, sp: SpacingAndPunctuations) {
        if (!connection.hasSelection()) {
            connection.selectWord(sp)
            return
        }
        val start = connection.expectedSelectionStart
        val end = connection.expectedSelectionEnd
        // the hold on space just forgot the last selection, but this one stays if it can't grow
        HeldSelection.onSelectWord(start, end)
        if (end - start > CONTEXT) return selectAll(connection, start)
        // a slide reads the text right after it selects, when some editors still answer for the old selection
        if (!connection.resetCachesUponCursorMoveAndReturnSuccess(start, end, false)) return
        val before = connection.getTextBeforeCursor(CONTEXT, 0) ?: return
        val selected = connection.getSelectedText(0) ?: return
        val after = connection.getTextAfterCursor(CONTEXT, 0) ?: return
        val offset = start - before.length
        if (offset < 0 || selected.length != end - start) return
        val cutBefore = offset > 0
        val cutAfter = after.length >= CONTEXT
        val next = next("$before$selected$after", start - offset, end - offset, sp, cutBefore, cutAfter)
        if (next != null) {
            HeldSelection.onSelectWord(next.first + offset, next.second + offset)
            connection.selectRange(next.first + offset, next.second + offset)
        } else if (cutBefore || cutAfter) selectAll(connection, start)
    }

    private fun selectAll(connection: RichInputConnection, start: Int) {
        // with everything selected already, RichInputConnection.selectAll would unselect
        if (start > 0 || connection.hasTextAfterCursor()) connection.selectAll()
    }

    /**
     * The next larger selection after [start]..[end] in [text], or null if there is none. [cutBefore]
     * and [cutAfter] tell that the text field has more text there, so that end of [text] is no real end.
     */
    fun next(
        text: String, start: Int, end: Int, sp: SpacingAndPunctuations, cutBefore: Boolean = false, cutAfter: Boolean = false,
    ): Pair<Int, Int>? {
        val block = Range(0, text.length).split(BLANK_LINES.findAll(text).map { it.range.first to it.range.last + 1 }, start, end)
        val pairs = pairs(text, block)
        val candidates = sequence {
            yield(NearestWord.find(TextAtCursor(text, start), sp).let { Range(it.start, it.end) })
            val enclosing = pairs.filter { it.start < start && end < it.end }.sortedByDescending { it.start }
            for (scope in enclosing.map { Range(it.start + 1, it.end - 1) } + block) {
                val inner = pairs.filter { it.start >= scope.start && it.end <= scope.end }
                val newLines = (scope.start..<scope.end).asSequence().filter { text[it] == '\n' }.map { it to it + 1 }
                val line = scope.split(newLines.filterNot { inner.cutBy(it.first) }, start, end)
                val sentenceEnds = sentenceEnds(text, line, inner, sp).map { it to it }
                yield(line.split(sentenceEnds.filterNot { inner.cutBy(it.first) }, start, end))
                yield(line)
                yield(scope)
                if (scope !== block) yield(Range(scope.start - 1, scope.end + 1))
            }
            yield(Range(0, text.length))
        }
        return candidates
            .filterNot { cutBefore && it.start == 0 || cutAfter && it.end == text.length }
            .map { it.trim(text, start, end) }
            .firstOrNull { it.start <= start && end <= it.end && it.end - it.start > end - start }
            ?.let { it.start to it.end }
    }

    private class Range(val start: Int, val end: Int) {
        /** The part around [from]..[to] when this range is split at [gaps], which are in text order. */
        fun split(gaps: Sequence<Pair<Int, Int>>, from: Int, to: Int): Range {
            var partStart = start
            for ((gapStart, gapEnd) in gaps) {
                if (gapEnd <= from) partStart = gapEnd
                else if (gapStart >= to) return Range(partStart, gapStart)
            }
            return Range(partStart, end)
        }

        /** Without the spaces around it, except those already selected in [from]..[to]. */
        fun trim(text: String, from: Int, to: Int): Range {
            var s = start
            var e = end
            while (s < e && s != from && text[s].isWhitespace()) s++
            while (e > s && e != to && text[e - 1].isWhitespace()) e--
            return Range(s, e)
        }
    }

    private fun List<Range>.cutBy(position: Int) = any { it.start < position && position < it.end }

    /**
     * Where sentences end in [line]. BreakIterator would do most of this, but to it an emoji ends
     * nothing. Here it does like a period, and one after a finished sentence belongs to that one.
     */
    private fun sentenceEnds(text: String, line: Range, pairs: List<Range>, sp: SpacingAndPunctuations) = sequence {
        var i = line.start
        while (i < line.end) {
            var pos = i
            var next = i // pos, or the end of the spaces after it
            var hasEmoji = false
            var closed = false // by a quote or bracket after the last emoji or period
            while (pos < line.end) {
                val emojiEnd = emojiEnd(text, next)?.takeIf { it <= line.end }
                if (emojiEnd != null) {
                    pos = emojiEnd
                    hasEmoji = true
                    closed = false
                } else if (isTerminator(text[pos], sp)) {
                    pos++
                    closed = false
                } else if (pos > i && text[pos] in CLOSING && pairs.none { it.start == pos }) {
                    pos++
                    closed = closed || pairs.any { it.end == pos }
                } else break
                next = skipSpaces(text, pos, line.end)
            }
            if (pos == i) {
                i++
                continue
            }
            val last = text.substring(i, pos).trimEnd { it in CLOSING }.last()
            i = pos
            val spaced = next > pos || next == line.end || hasEmoji || last in WIDE_TERMINATORS
            // "e.g. this", "wait... what", "“Stop!” he said" and "yes 🎉, but" go on
            val goesOn = next < line.end && (text[next].isLowerCase() && (closed || !hasEmoji && (last == '.' || last == '…'))
                    || next == pos && text[next] in ",;:")
            if (spaced && !goesOn) yield(pos)
        }
    }

    /** The end of the emoji at [start]. Looks closer only at what may be one, as this runs for every character. */
    private fun emojiEnd(text: String, start: Int): Int? {
        val c = text.getOrNull(start) ?: return null
        val isKeycap = text.getOrNull(start + 1).let { it == '\uFE0F' || it == '\u20E3' }
        // © and ™ count as emojis too but are used like letters
        if (c in "©®™" || !isKeycap && (c < '\u2300' || c.isLetterOrDigit())) return null
        return NearestWord.emojiStartingAt(text, start)?.second
    }

    internal fun isTerminator(c: Char, sp: SpacingAndPunctuations) =
        c == '…' || c in WIDE_TERMINATORS || sp.isSentenceTerminator(c.code)

    private fun skipSpaces(text: String, from: Int, end: Int): Int {
        var i = from
        while (i < end && text[i].isWhitespace()) i++
        return i
    }

    /**
     * Quotes and brackets that belong together, including both signs. Looked up in one [block] only,
     * so a stray one can't pair up with another far away.
     */
    private fun pairs(text: String, block: Range): List<Range> {
        val open = ArrayList<Int>()
        val pairs = ArrayList<Range>()
        for (i in block.start..<block.end) {
            if (isSmiley(text, i)) continue
            val match = if (canClose(text, i)) open.indexOfLast { text[i] in PAIRS.getValue(text[it]) } else -1
            if (match >= 0) {
                pairs += Range(open[match], i + 1)
                open.subList(match, open.size).clear()
            } else if (canOpen(text, i)) open += i
        }
        return pairs
    }

    // an apostrophe has letters on both sides, and the inch sign in 5" comes after a digit
    private fun canOpen(text: String, i: Int) = text[i] in PAIRS && (text[i] !in STRAIGHT_QUOTES
            || (i == 0 || !text[i - 1].isLetterOrDigit()) && i + 1 < text.length && !text[i + 1].isWhitespace())

    private fun canClose(text: String, i: Int) = (text[i] !in STRAIGHT_QUOTES && text[i] != '’')
            || i > 0 && !text[i - 1].isWhitespace() && (i + 1 == text.length || !text[i + 1].isLetterOrDigit())

    /** Whether the bracket at [i] is the mouth of :) or ;-( and not a bracket as in "note:(this)". */
    private fun isSmiley(text: String, i: Int): Boolean {
        if (text[i] != '(' && text[i] != ')') return false
        val eyes = if (i > 0 && text[i - 1] == '-') i - 2 else i - 1
        return eyes >= 0 && text[eyes] in ":;=" && (i + 1 == text.length || !text[i + 1].isLetterOrDigit())
    }

    // not SpacingAndPunctuations.mPairSymbols, where * and < count too, and each sign has a single partner
    private val PAIRS = mapOf(
        '(' to ")", '[' to "]", '{' to "}", '"' to "\"", '\'' to "'", '`' to "`",
        '“' to "”", '„' to "“”", '‘' to "’", '‚' to "‘’", '«' to "»", '‹' to "›",
        '「' to "」", '『' to "』", '（' to "）", '【' to "】", '《' to "》",
    )
    private const val STRAIGHT_QUOTES = "\"'`"
    internal const val CLOSING = ")]}\"'`”“’‘»›」』）】》"
    internal const val WIDE_TERMINATORS = "。！？"
    private val BLANK_LINES = Regex("\\n\\s*\\n")
}
