// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.wordslide

import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.App
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class HoldWordSlideTest {
    private fun sp() =
        SpacingAndPunctuations(ApplicationProvider.getApplicationContext<App>().resources, false, Locale.ENGLISH)

    // [ ] mark the held word, the selection a hold makes; the result is what each move leaves selected
    private fun slide(marked: String, vararg moves: Int): List<String> {
        val wordStart = marked.indexOf('[')
        val wordEnd = marked.indexOf(']') - 1
        val text = marked.replace("[", "").replace("]", "")
        var selection = wordStart to wordEnd
        return moves.map {
            selection = HoldWordSlide.slide(text, selection.first, selection.second, wordStart, wordEnd, it, sp())
            text.substring(selection.first, selection.second)
        }
    }

    @Test fun growsToTheLeft() =
        assertEquals(listOf("two three", "one two three", "one two three"), slide("one two [three] four", -1, -1, -1))

    @Test fun growsToTheRightUpToTheWordEnd() =
        assertEquals(listOf("two three", "two three, four", "two three, four."), slide("one [two] three, four.", 1, 1, 1))

    @Test fun sentenceEndIsAStepOfItsOwn() {
        for (end in listOf(".", "!", "?", "...", "…", "?!", ".\"", "!)"))
            assertEquals(listOf("one$end", "one$end Two", "one$end", "one"), slide("[one]$end Two", 1, 1, -1, -1), end)
        assertEquals(listOf("one.", "one.\nTwo"), slide("[one].\nTwo", 1, 1))
        assertEquals(listOf("eins.“", "eins.“ Zwei"), slide("„[eins].“ Zwei", 1, 1))
        assertEquals(listOf("one!", "one!😀"), slide("[one]!😀 two", 1, 1))
    }

    @Test fun sentenceEndBeforeAComma() {
        assertEquals(listOf("Great!\"", "Great!\", hold", "Great!\"", "Great"),
            slide("Type \"Is it done? Yes. [Great]!\", hold space", 1, 1, -1, -1))
        assertEquals(listOf("one.”", "one.”, two"), slide("“[one].”, two", 1, 1))
        assertEquals(listOf("9 a", "9 a.m", "9 a.m.", "9 a.m., or"), slide("[9] a.m., or", 1, 1, 1, 1))
        val ru = SpacingAndPunctuations(ApplicationProvider.getApplicationContext<App>().resources, false, Locale("ru"))
        assertEquals(0 to 7, HoldWordSlide.slide("Great!\", hold", 0, 5, 0, 5, 1, ru))
    }

    @Test fun otherPunctuationIsNoExtraStep() {
        assertEquals(listOf("one, two", "one, two: three"), slide("[one], two: three", 1, 1))
        for (text in listOf("[is] 3.14 or", "[at] example.com or"))
            assertEquals(emptyList(), slide(text, 1, 1, 1, 1).filter { it.endsWith("3.") || it.endsWith("example.") }, text)
    }

    @Test fun slidingBackKeepsTheHeldWord() =
        assertEquals(listOf("two three", "two", "one two", "two", "two three"), slide("one [two] three", 1, -1, -1, 1, 1))

    @Test fun severalWordsInOneMove() {
        assertEquals(listOf("c d e", "a b c"), slide("a b [c] d e", 2, -4))
        assertEquals(listOf("a b c", "c d"), slide("a b [c] d e", -2, 3))
    }

    @Test fun wordsInAnotherScript() =
        assertEquals(listOf("привет большой", "привет большой мир"), slide("[привет] большой мир", 1, 1))

    @Test fun closingApostropheIsNoExtraWord() {
        assertEquals(listOf("go home'", "go home' and", "go home'", "go"), slide("he said '[go] home' and left", 1, 1, -1, -1))
        assertEquals(listOf("the dogs'", "the dogs' tails"), slide("[the] dogs' tails", 1, 1))
        assertEquals(listOf("I don't", "I don't know"), slide("[I] don't know", 1, 1))
    }

    @Test fun emojiIsAWord() {
        assertEquals(listOf("😀 two", "😀", "one 😀"), slide("one [😀] two", 1, -1, -1))
        assertEquals(listOf("two 😀", "two 😀😁"), slide("one [two] 😀😁", 1, 1))
    }

    private class Listener(var ready: Boolean = true) : KeyboardActionListener.Adapter() {
        val steps = mutableListOf<Int>()
        override fun onSlideWordSelection(slide: HoldWordSlide, steps: Int): Boolean {
            if (ready) this.steps += steps
            return ready
        }
    }

    @Test fun onlyAHoldThatSelectsAWordStartsTheSlide() {
        val slide = HoldWordSlide()
        val listener = Listener()
        assertFalse(slide.onMove(0, 10, listener))
        slide.onHold(KeyCode.CLIPBOARD_COPY)
        assertFalse(slide.onMove(100, 10, listener))
        slide.onHold(KeyCode.CLIPBOARD_SELECT_WORD)
        assertTrue(slide.onMove(100, 10, listener))
        slide.stop()
        assertFalse(slide.onMove(200, 10, listener))
        slide.onHold(KeyCode.DWELL_EXPAND_SELECTION)
        assertTrue(slide.onMove(100, 10, listener))
        assertEquals(emptyList(), listener.steps)
    }

    @Test fun everyWordTakesTheSameTravel() {
        val slide = HoldWordSlide()
        val listener = Listener()
        slide.onHold(KeyCode.CLIPBOARD_SELECT_WORD)
        for (x in listOf(100, 119, 120, 139, 140, 121, 120, 80)) slide.onMove(x, 10, listener)
        assertEquals(listOf(1, 1, -1, -2), listener.steps)
    }

    @Test fun waitsForTheSelectionWithoutLosingTravel() {
        val slide = HoldWordSlide()
        val listener = Listener(ready = false)
        slide.onHold(KeyCode.CLIPBOARD_SELECT_WORD)
        slide.onMove(100, 10, listener)
        slide.onMove(80, 10, listener)
        listener.ready = true
        slide.onMove(79, 10, listener)
        assertEquals(listOf(-1), listener.steps)
    }

    @Test fun aNewTouchGoesOnFromWhereItWentDown() {
        val slide = HoldWordSlide()
        val listener = Listener()
        slide.onHold(KeyCode.CLIPBOARD_SELECT_WORD)
        slide.onMove(100, 10, listener)
        slide.stop()
        slide.resume(300)
        for (x in listOf(310, 320, 279)) assertTrue(slide.onMove(x, 10, listener))
        assertEquals(listOf(1, -2), listener.steps)
    }
}
