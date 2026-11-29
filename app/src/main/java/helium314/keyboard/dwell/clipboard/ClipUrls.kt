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

    // the lookbehind keeps the www. of an email address (user@www.x.com) and of a longer host out
    private val pattern = Regex("""(?<![\w@.])(?:https?://|www\.)[\p{L}\p{N}][^\s<>"]*""", RegexOption.IGNORE_CASE)

    private const val TRAILING = ".,;:!?'\""

    /** Links in [text] in order of appearance, without duplicates. Empty when the text is a single link and nothing else. */
    fun linksIn(text: CharSequence?, max: Int): List<String> {
        if (text.isNullOrEmpty() || max <= 0) return emptyList()
        val cut = text.length > SCAN_LIMIT
        val scanned = if (cut) text.subSequence(0, SCAN_LIMIT) else text
        val trimmedStart = scanned.indexOfFirst { !it.isWhitespace() }
        val trimmedEnd = scanned.indexOfLast { !it.isWhitespace() } + 1
        val found = LinkedHashSet<String>()
        for (match in pattern.findAll(scanned)) {
            // a link running into the cut would be pasted truncated
            if (cut && match.range.last == SCAN_LIMIT - 1) continue
            if (!cut && match.range.first == trimmedStart && match.range.last + 1 == trimmedEnd) return emptyList()
            val url = trimEnd(match.value)
            if (url.length > MAX_URL_LENGTH || !url.any { it.isLetterOrDigit() }) continue
            found.add(url)
            if (found.size == max) break
        }
        return found.toList()
    }

    /** Shorter form for display: no scheme and no leading www. The full link is what gets pasted. */
    fun display(url: String): String =
        url.replaceFirst(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .replaceFirst(Regex("^www\\.", RegexOption.IGNORE_CASE), "")

    // drops sentence punctuation after a link, and a closing bracket that has no opening one inside it,
    // so "(see https://x.com/a)." gives https://x.com/a while https://w.org/A_(b) is kept
    private fun trimEnd(raw: String): String {
        var end = raw.length
        while (end > 0) {
            val c = raw[end - 1]
            val open = when (c) { ')' -> '('; ']' -> '['; '}' -> '{'; else -> null }
            if (c in TRAILING) end--
            else if (open != null && count(raw, end, open) < count(raw, end, c)) end--
            else break
        }
        return raw.substring(0, end)
    }

    private fun count(s: String, end: Int, c: Char): Int {
        var n = 0
        for (i in 0 until end) if (s[i] == c) n++
        return n
    }
}
