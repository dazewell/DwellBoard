// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.expandselection

import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.App
import helium314.keyboard.latin.settings.SpacingAndPunctuations
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class ExpandSelectionTest {
    private fun sp() =
        SpacingAndPunctuations(ApplicationProvider.getApplicationContext<App>().resources, false, Locale.ENGLISH)

    // | marks both ends of the selection to start from; the result is every selection after it
    private fun expand(marked: String, cutBefore: Boolean = false, cutAfter: Boolean = false): List<String> {
        val text = marked.replace("|", "")
        val start = marked.indexOf('|')
        val end = marked.lastIndexOf('|') - 1
        return generateSequence(start to end) { ExpandSelection.next(text, it.first, it.second, sp(), cutBefore, cutAfter) }
            .drop(1).map { text.substring(it.first, it.second) }.toList()
    }

    private fun check(marked: String, vararg expected: String) = assertEquals(expected.toList(), expand(marked))

    @Test fun sentenceThenLineThenParagraphThenAll() = check(
        "First one. The |second| one!\nNext line.\n\nLast paragraph.\n",
        "The second one!",
        "First one. The second one!",
        "First one. The second one!\nNext line.",
        "First one. The second one!\nNext line.\n\nLast paragraph.",
    )

    @Test fun stepsThatAddNothingAreSkipped() {
        check("|hello|")
        check("|hello| ")
        check("|hello| world", "hello world")
    }

    @Test fun partOfAWordGrowsToTheWord() = check("say h|ell|o now", "hello", "say hello now")

    @Test fun spacesAlreadySelectedDoNotStopIt() {
        check("One |two |", "One two ")
        check("One| two| three", "One two three")
        check("Hello |world. |Bye.", "Hello world. Bye.")
    }

    @Test fun severalWordsGrowToTheirSentences() =
        check("One. T|wo. Th|ree. Four.", "Two. Three.", "One. Two. Three. Four.")

    @Test fun insideQuotesThenWithThem() {
        for ((open, close) in listOf("\"" to "\"", "'" to "'", "“" to "”", "„" to "“", "„" to "”", "‘" to "’", "«" to "»", "`" to "`"))
            check("say ${open}hello |big| world${close} now",
                "hello big world", "${open}hello big world${close}", "say ${open}hello big world${close} now")
    }

    @Test fun insideBracketsThenWithThem() {
        for ((open, close) in listOf("(" to ")", "[" to "]", "{" to "}"))
            check("say $open|hello|$close now", "${open}hello$close", "say ${open}hello$close now")
    }

    @Test fun nestedPairsGrowFromTheInside() = check("a (b \"|c| d\" e) f",
        "c d", "\"c d\"", "b \"c d\" e", "(b \"c d\" e)", "a (b \"c d\" e) f")

    @Test fun sentencesInsideQuotesDoNotSplitTheSentenceAround() {
        check("He said \"Hi there. Go |away|.\" Then he left.",
            "Go away.", "Hi there. Go away.", "\"Hi there. Go away.\"",
            "He said \"Hi there. Go away.\"", "He said \"Hi there. Go away.\" Then he left.")
        check("Well. “|Stop|!” he said. Bye.",
            "Stop!", "“Stop!”", "“Stop!” he said.", "Well. “Stop!” he said. Bye.")
    }

    @Test fun apostrophesAreNoQuotes() {
        check("I don't |know| what's up", "I don't know what's up")
        check("‘I don’t |know|’ ok", "I don’t know", "‘I don’t know’", "‘I don’t know’ ok")
        check("a 5\" |or| 6\" one", "a 5\" or 6\" one")
    }

    @Test fun strayBracketsAndSmileysAreIgnored() {
        check("1) buy (|milk| today", "1) buy (milk today")
        check(":( |sad| but fine :)", ":( sad but fine :)")
        check("(so |sad| :) )", "so sad :)", "(so sad :) )")
        check("(open\n\n|word|)", "word)", "(open\n\nword)")
    }

    @Test fun dotsThatEndNoSentence() {
        check("Wait... |what| is it", "Wait... what is it")
        check("See example.com |now| please", "See example.com now please")
        check("Pay 3.50 |now| please", "Pay 3.50 now please")
    }

    @Test fun questionsEndASentence() {
        check("really? |yes| sure", "yes sure", "really? yes sure")
        check("Did he say \"go!\"? yes |he| did", "yes he did", "Did he say \"go!\"? yes he did")
    }

    @Test fun emojiEndsASentenceLikeADot() {
        check("Hi. Good |job| 🎉 see you. Next.", "Good job 🎉", "Hi. Good job 🎉 see you. Next.")
        check("Good job |🎉| see you.", "Good job 🎉", "Good job 🎉 see you.")
        check("Good job 🎉 |see| you.", "see you.", "Good job 🎉 see you.")
        check("Good |job|🎉see you", "Good job🎉", "Good job🎉see you")
        check("Good |job| 1️⃣ see you", "Good job 1️⃣", "Good job 1️⃣ see you")
        check("Hi. He said \"see |you| soon\" 🎉 today.",
            "see you soon", "\"see you soon\"", "He said \"see you soon\" 🎉", "Hi. He said \"see you soon\" 🎉 today.")
    }

    @Test fun emojisAndPunctuationInARowStayTogether() {
        check("Good |job| 🎉👍🏽 ❤️ see you", "Good job 🎉👍🏽 ❤️", "Good job 🎉👍🏽 ❤️ see you")
        check("Good |job| 🎉! see you", "Good job 🎉!", "Good job 🎉! see you")
        check("Good |job|. 🎉 see you", "Good job. 🎉", "Good job. 🎉 see you")
        check("Good |job| 🎉\"see you\"", "Good job 🎉", "Good job 🎉\"see you\"")
    }

    @Test fun emojiInsideQuotesDoesNotSplitTheSentenceAround() = check("He said \"see |you| 🎉\" today. Bye.",
        "see you 🎉", "\"see you 🎉\"", "He said \"see you 🎉\" today.", "He said \"see you 🎉\" today. Bye.")

    @Test fun signsUsedLikeLettersEndNoSentence() {
        check("Buy |Lego|™ now © 2026", "Buy Lego™ now © 2026")
        check("Buy |Lego|™\uFE0F now ©\uFE0F 2026", "Buy Lego™\uFE0F now ©\uFE0F 2026")
    }

    @Test fun commaAfterAnEmojiGoesOn() {
        check("Good |job| 🎉, see you", "Good job 🎉, see you")
        check("Love |it| ❤️: see you", "Love it ❤️: see you")
    }

    @Test fun colonEndsNoSentence() = check("Note: buy |milk| today", "Note: buy milk today")

    @Test fun emojiAfterASentenceBelongsToIt() {
        check("Good |job|! 🎉👍🏽 Next one.", "Good job! 🎉👍🏽", "Good job! 🎉👍🏽 Next one.")
        check("Good |job|.🎉 Next one.", "Good job.🎉", "Good job.🎉 Next one.")
        check("Good job. 🎉 |Next| one.", "Next one.", "Good job. 🎉 Next one.")
    }

    @Test fun otherScripts() {
        check("Привет. Как |дела|? Хорошо.", "Как дела?", "Привет. Как дела? Хорошо.")
        check("你好。|我很好|。再见。", "我很好。", "你好。我很好。再见。")
    }

    @Test fun sentenceInAnotherScriptThanTheLayout() {
        val text = "Is it done? Yes. Great!"
        val ru = SpacingAndPunctuations(ApplicationProvider.getApplicationContext<App>().resources, false, Locale("ru"))
        fun grow(word: String) = text.indexOf(word).let { ExpandSelection.next(text, it, it + word.length, ru) }
            ?.let { text.substring(it.first, it.second) }
        assertEquals("Is it done?", grow("done"))
        assertEquals("Yes.", grow("Yes"))
        assertEquals("Great!", grow("Great"))
    }

    @Test fun whereTheTextIsCutOffIsNoEnd() {
        assertEquals(listOf("The second one."), expand("st one. The |second| one. Thi", cutBefore = true, cutAfter = true))
        assertEquals(emptyList(), expand("some |long| text", cutBefore = true))
        assertEquals(emptyList(), expand("some |long| text", cutAfter = true))
    }
}
