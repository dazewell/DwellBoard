// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.nearestword

import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.App
import helium314.keyboard.latin.common.WordBreakIterator
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import helium314.keyboard.latin.utils.TextAtCursor
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class NearestWordTest {
    private fun sp(urlDetection: Boolean, locale: Locale = Locale.ROOT) =
        SpacingAndPunctuations(ApplicationProvider.getApplicationContext<App>().resources, urlDetection, locale)
    private val iterator get() = WordBreakIterator.getForSpacingAndPunctuations(sp(false))

    // | marks the cursor; the result is the selected text
    private fun nearest(marked: String): String? {
        val cursor = marked.indexOf('|')
        val text = marked.removeRange(cursor, cursor + 1)
        val (start, end) = NearestWord.bounds(text, cursor, iterator) ?: return null
        return text.substring(start, end)
    }

    // the whole action, including the word the cursor touches
    private fun selected(marked: String, urlDetection: Boolean = false, locale: Locale = Locale.ROOT): String {
        val cursor = marked.indexOf('|')
        val text = TextAtCursor(marked.removeRange(cursor, cursor + 1), cursor)
        return NearestWord.find(text, sp(urlDetection, locale)).word.toString()
    }

    @Test fun takesTheWordBeforeAfterASpace() = assertEquals("hello", nearest("hello |"))
    @Test fun takesTheWordAfterAtTheStart() = assertEquals("hello", nearest("| hello"))
    @Test fun skipsPunctuation() = assertEquals("hello", nearest("hello, |"))
    @Test fun closerSideWins() = assertEquals("world", nearest("hello   | world"))
    @Test fun tieGoesToTheWordBefore() = assertEquals("hello", nearest("hello | world"))
    @Test fun noWordAtAll() = assertNull(nearest("  |  "))
    @Test fun emptyText() = assertNull(nearest("|"))

    @Test fun emojiNextToTheCursor() {
        assertEquals("😀", selected("hello 😀|"))
        assertEquals("😀", selected("hello😀|"))
        assertEquals("😀", selected("hello |😀"))
        assertEquals("😀", selected("|😀 hello"))
        assertEquals("😀", selected("great.😀|"))
        assertEquals("😀", selected("great.😀|", urlDetection = true))
        assertEquals("😀", selected("great. 😀|"))
    }

    @Test fun emojiIsTheNearestWord() {
        assertEquals("😀", selected("hello 😀 |"))
        assertEquals("😀", selected("hello 😀 | world"))
        assertEquals("😀", selected("hello   | 😀"))
        assertEquals("hello", selected("hello |  😀"))
    }

    @Test fun oneEmojiOfSeveral() {
        assertEquals("😁", selected("😀😁|"))
        assertEquals("😀", selected("😀|😁"))
    }

    @Test fun wordTouchedByTheCursorWinsOverAnEmoji() {
        assertEquals("hello", selected("hello|😀"))
        assertEquals("hello", selected("😀|hello"))
        assertEquals("hello", selected("😀 hel|lo 😀"))
        assertEquals("cafe\u0301", selected("cafe\u0301|😀"))
        for (locale in listOf(Locale.ENGLISH, Locale("ru"))) {
            assertEquals("hello", selected("hello|1️⃣", locale = locale))
            assertEquals("hello", selected("1️⃣|hello", locale = locale))
            assertEquals("cafe\u0301s", selected("caf|e\u0301s", locale = locale))
        }
    }

    @Test fun wordInAnotherScriptThanTheLayout() {
        val ru = Locale("ru")
        for (marked in listOf("Yes. Great!|", "Yes. Great|!", "Yes. Gr|eat!", "Yes. |Great!", "Yes. Great! |"))
            assertEquals("Great", selected(marked, locale = ru), marked)
        assertEquals("Yes", selected("done? Y|es. Great!", locale = ru))
        assertEquals("don't", selected("I do|n't", locale = ru))
        assertEquals("Привет", selected("При|вет, мир", locale = ru))
        assertEquals("Привет", selected("При|вет, мир", locale = Locale.ENGLISH))
        assertEquals("мир", selected("Привет, мир!|", locale = Locale.ENGLISH))
    }

    @Test fun emojiOfSeveralCodePointsStaysWhole() {
        for (emoji in listOf("❤️", "👍🏽", "👩‍👩‍👧", "🇩🇪", "1️⃣")) {
            assertEquals(emoji, selected("hello $emoji|"))
            assertEquals(emoji, selected("hello |$emoji"))
            assertEquals(emoji, selected("hello $emoji |"))
        }
    }
}
