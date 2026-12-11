// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.nearestword

import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.App
import helium314.keyboard.latin.common.WordBreakIterator
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class NearestWordTest {
    private val iterator get() = WordBreakIterator.getForSpacingAndPunctuations(
        SpacingAndPunctuations(ApplicationProvider.getApplicationContext<App>().resources, false, Locale.ROOT))

    // | marks the cursor; the result is the selected text
    private fun nearest(marked: String): String? {
        val cursor = marked.indexOf('|')
        val text = marked.removeRange(cursor, cursor + 1)
        val (start, end) = NearestWord.bounds(text, cursor, iterator) ?: return null
        return text.substring(start, end)
    }

    @Test fun takesTheWordBeforeAfterASpace() = assertEquals("hello", nearest("hello |"))
    @Test fun takesTheWordAfterAtTheStart() = assertEquals("hello", nearest("| hello"))
    @Test fun skipsPunctuation() = assertEquals("hello", nearest("hello, |"))
    @Test fun closerSideWins() = assertEquals("world", nearest("hello   | world"))
    @Test fun tieGoesToTheWordBefore() = assertEquals("hello", nearest("hello | world"))
    @Test fun noWordAtAll() = assertNull(nearest("  |  "))
    @Test fun emptyText() = assertNull(nearest("|"))
}
