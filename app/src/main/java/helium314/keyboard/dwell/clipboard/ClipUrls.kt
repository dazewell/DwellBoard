// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.clipboard

/**
 * Finds links in clipboard text so they can be offered on their own. Only http(s):// and www. count:
 * bare domains would also match file names and abbreviations like "e.g.".
 *
 * Pure and bounded: only the first [SCAN_LIMIT] chars are scanned, and the pattern has no nested
 * quantifiers, so a huge clip costs a single linear pass.
 */
object ClipUrls {
    const val SCAN_LIMIT = 5000
    const val MAX_URL_LENGTH = 2048

    // The lookbehind keeps the www. of an email address (user@www.x.com) and of a longer host out. CJK
    // punctuation ends a link, as CJK text often has no space after it. Classes are spelled out so the
    // JVM (tests) and ICU (device) agree on what counts as a letter or a space.
    private val pattern = Regex("""(?<![\p{L}\p{N}@.])(?:https?://|www\.)[\p{L}\p{N}][^\s\p{Z}<>"（）「」『』【】。，、！？：；]*""",
        RegexOption.IGNORE_CASE)

    // where a match holds two links: Markdown [link](link), or a second link glued on with a comma or
    // similar. A scheme after = / or : is part of the first link (?u=https://..., web.archive.org/web/1/https://...).
    private val joint = Regex("""]\(|(?<=[^=/:])(?=https?://)""", RegexOption.IGNORE_CASE)

    private const val TRAILING = ".,;:!?'\"…`*~"
    private const val OPENERS = "([{"
    private const val CLOSERS = ")]}"

    /** Links in [text] in order of appearance, without duplicates. Empty when the text is a single link and nothing else. */
    fun linksIn(text: CharSequence?, max: Int): List<String> {
        if (text.isNullOrEmpty() || max <= 0) return emptyList()
        val cut = text.length > SCAN_LIMIT
        val scanned = if (cut) text.subSequence(0, SCAN_LIMIT) else text
        val trimmedStart = scanned.indexOfFirst { !it.isWhitespace() }
        val trimmedEnd = scanned.indexOfLast { !it.isWhitespace() } + 1
        val found = LinkedHashSet<String>()
        var from = 0
        while (found.size < max) {
            val match = pattern.find(scanned, from) ?: break
            val first = match.range.first
            val raw = joint.find(match.value, 1)?.let { match.value.substring(0, it.range.first) } ?: match.value
            val end = first + raw.length
            from = end // a link split off at a joint is found by the next search
            // a link running into the cut would be pasted truncated
            if (cut && end == SCAN_LIMIT) continue
            if (!cut && first == trimmedStart && end == trimmedEnd) return emptyList()
            val url = trimEnd(raw, if (first > 0) scanned[first - 1] else ' ')
            if (url.length > MAX_URL_LENGTH) continue
            found.add(url)
        }
        return found.toList()
    }

    /** Shorter form for display: no scheme and no leading www. The full link is what gets pasted. */
    fun display(url: String): String =
        url.replaceFirst(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .replaceFirst(Regex("^www\\.", RegexOption.IGNORE_CASE), "")

    // drops sentence punctuation and closing quotes after a link, and a closing bracket that has no opening
    // one inside it, so "(see https://x.com/a)." gives https://x.com/a while https://w.org/A_(b) is kept
    // [before] is the char in front of the link: a trailing _ is only dropped when it closes _italics_
    private fun trimEnd(raw: String, before: Char): String {
        val unopened = IntArray(CLOSERS.length) // per bracket kind: closing minus opening ones
        for (c in raw) {
            OPENERS.indexOf(c).let { if (it >= 0) unopened[it]-- }
            CLOSERS.indexOf(c).let { if (it >= 0) unopened[it]++ }
        }
        var end = raw.length
        while (end > 0) {
            val c = raw[end - 1]
            val bracket = CLOSERS.indexOf(c)
            if (c in TRAILING || isQuote(c) || (c == '_' && before == '_')) end--
            else if (bracket >= 0 && unopened[bracket] > 0) { unopened[bracket]--; end-- }
            else break
        }
        return raw.substring(0, end)
    }

    // both kinds, as German closes with “ and a link never ends in a quote mark
    private fun isQuote(c: Char): Boolean {
        val type = Character.getType(c)
        return type == Character.FINAL_QUOTE_PUNCTUATION.toInt() || type == Character.INITIAL_QUOTE_PUNCTUATION.toInt()
    }
}
