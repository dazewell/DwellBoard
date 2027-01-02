// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.wordsteps

import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.compat.CompatBreakIterator
import helium314.keyboard.latin.App
import helium314.keyboard.latin.common.stepsToCharCount
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class WordStepIteratorTest {
    private fun iterator(locale: Locale = Locale.ROOT) = WordStepIterator.forSwipe(
        SpacingAndPunctuations(ApplicationProvider.getApplicationContext<App>().resources, false, locale))

    // negative steps grow a selection back from the cursor, as delete and enter swipe do
    @Test fun selectsWholeWordsBackwards() {
        val it = iterator()
        assertEquals(-3, stepsToCharCount("hello yes", -1, it))
        assertEquals(-9, stepsToCharCount("hello yes", -2, it))
        assertEquals(-9, stepsToCharCount("hello yes", -3, it))
        assertEquals(-4, stepsToCharCount("hello yes ", -1, it))
        assertEquals(-10, stepsToCharCount("hello yes ", -2, it))
        assertEquals(-1, stepsToCharCount("a   b", -1, it))
        assertEquals(-5, stepsToCharCount("a   b", -2, it))
        assertEquals(-2, stepsToCharCount("  ", -1, it))
        assertEquals(-4, stepsToCharCount("word\u00A0word", -1, it))
        assertEquals(-9, stepsToCharCount("word\u00A0word", -2, it))
    }

    @Test fun punctuationGoesWithTheWordBefore() {
        val it = iterator()
        assertEquals(-5, stepsToCharCount("hello, world", -1, it))
        assertEquals(-12, stepsToCharCount("hello, world", -2, it))
        assertEquals(-6, stepsToCharCount("hello.", -1, it))
        assertEquals(-1, stepsToCharCount("a (b", -1, it))
        assertEquals(-4, stepsToCharCount("a (b", -2, it))
    }

    // the ICU iterator for languages without spaces answers 0 when asked past the end
    @Test fun staysAtTheEndPastTheLastStep() {
        val it = WordStepIterator(CompatBreakIterator.getWordInstance(Locale.JAPANESE))
        assertEquals(5, stepsToCharCount("今日は晴れ", 5, it))
        assertEquals(5, stepsToCharCount("今日は晴れ", 8, it))
        assertEquals(0, stepsToCharCount("", 2, it))
        assertEquals(0, stepsToCharCount("", -2, it))
        assertEquals(0, stepsToCharCount("", 2, iterator()))
        assertEquals(0, stepsToCharCount("", -2, iterator()))
    }

    // languages without spaces leave the words to the ICU iterator
    @Test fun wordEndsFromTheIcuIterator() {
        val it = WordStepIterator(CompatBreakIterator.getWordInstance(Locale.ENGLISH), atWordEnds = true)
        it.text = "hello world"
        assertEquals(listOf(5, 5, 6, 11), listOf(2, 5, 6, 8).map { offset -> it.endOfWordAround(offset) })
        assertEquals(listOf(5, 11), listOf(0, 5).map { offset -> it.following(offset) })
        assertEquals(5, it.preceding(11))
    }

    @Test fun sentenceEndsFromTheIcuIterator() {
        val it = WordStepIterator(CompatBreakIterator.getWordInstance(Locale.JAPANESE), atWordEnds = true) { c -> c == '。' }
        for (text in listOf("晴れ。「雨」", "晴れ。“雨”")) {
            it.text = text
            assertEquals(3, it.following(2), text)
            assertEquals(2, it.preceding(3), text)
        }
    }

    // the word iterator splits text outside the subtype's script into single letters
    @Test fun wholeWordsInAnotherScript() {
        val ru = iterator(Locale("ru"))
        assertEquals(-5, stepsToCharCount("hello world", -1, ru))
        assertEquals(-11, stepsToCharCount("hello world", -2, ru))
        assertEquals(-3, stepsToCharCount("привет мир", -1, ru))
        val en = iterator(Locale.ENGLISH)
        assertEquals(-3, stepsToCharCount("привет мир", -1, en))
        assertEquals(-10, stepsToCharCount("привет мир", -2, en))
        assertEquals(6, stepsToCharCount("hello world", 1, ru))
        assertEquals(-5, stepsToCharCount("don't", -1, ru))
        assertEquals(-6, stepsToCharCount("e-mail", -1, ru))
    }

    // positive steps shrink the selection again, landing on the same word starts
    @Test fun shrinksToWordStarts() {
        val it = iterator()
        assertEquals(6, stepsToCharCount("hello yes", 1, it))
        assertEquals(9, stepsToCharCount("hello yes", 2, it))
        assertEquals(7, stepsToCharCount("hello, world", 1, it))
    }
}
