// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.enterswipe

import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.App
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class EnterSwipeWordTest {
    // | marks the cursor; the result is the text the selection end moves over
    private fun rest(marked: String, locale: Locale = Locale.ENGLISH): String {
        val (before, after) = marked.split('|')
        val sp = SpacingAndPunctuations(ApplicationProvider.getApplicationContext<App>().resources, false, locale)
        return after.take(EnterSwipeWord.charsToWordEnd(before, after, sp))
    }

    @Test fun insideAWord() {
        assertEquals("rld", rest("hello wo|rld again"))
        assertEquals("rld", rest("hello wo|rld, again"))
        assertEquals("rld", rest("wo|rld"))
        assertEquals("вет", rest("при|вет мир"))
    }

    @Test fun apostropheAndHyphenBelongToTheWord() {
        assertEquals("'t", rest("don|'t go"))
        assertEquals("t", rest("don'|t go"))
        assertEquals("-mail", rest("e|-mail it"))
    }

    @Test fun outsideAWordNothingMoves() {
        for (text in listOf("hello| world", "hello |world", "hello | world", "hello|, world", "hello|", "|hello", "|", "a -| b"))
            assertEquals("", rest(text), text)
    }

    @Test fun languageWithoutSpaces() {
        assertEquals("日", rest("今|日は晴れ", Locale.JAPANESE))
        assertEquals("", rest("今日|は晴れ", Locale.JAPANESE))
    }
}
