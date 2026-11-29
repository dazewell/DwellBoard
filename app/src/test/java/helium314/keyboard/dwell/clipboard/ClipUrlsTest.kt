// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.clipboard

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipUrlsTest {
    private fun links(text: String, max: Int = 3) = ClipUrls.linksIn(text, max)

    @Test fun findsLinkInText() =
        assertEquals(listOf("https://x.com/a"), links("look at https://x.com/a now"))

    @Test fun clipThatIsOnlyALinkGivesNothing() {
        assertEquals(emptyList<String>(), links("https://x.com/a"))
        assertEquals(emptyList<String>(), links("  www.x.com/a \n"))
    }

    @Test fun wwwWithoutScheme() = assertEquals(listOf("www.x.com"), links("go to www.x.com please"))

    @Test fun bareDomainIsNotALink() = assertEquals(emptyList<String>(), links("open report.pdf or x.com/a e.g. now"))

    @Test fun trailingPunctuationIsDropped() =
        assertEquals(listOf("https://x.com/a", "https://y.org"), links("see https://x.com/a, and https://y.org!"))

    @Test fun unbalancedBracketIsDropped() =
        assertEquals(listOf("https://x.com/a"), links("(see https://x.com/a)."))

    @Test fun balancedBracketIsKept() =
        assertEquals(listOf("https://en.wikipedia.org/wiki/A_(film)"), links("film: https://en.wikipedia.org/wiki/A_(film)."))

    @Test fun closingQuotesAreDropped() {
        assertEquals(listOf("https://x.com/a"), links("ссылка «https://x.com/a» тут"))
        assertEquals(listOf("https://x.com/a"), links("he said “https://x.com/a” twice"))
        assertEquals(listOf("https://x.com/a"), links("siehe „https://x.com/a“ hier"))
    }

    @Test fun cjkPunctuationIsDropped() {
        assertEquals(listOf("https://x.com/a"), links("見て https://x.com/a。"))
        assertEquals(listOf("https://x.com/a"), links("（https://x.com/a）を見て"))
    }

    @Test fun noBreakSpaceEndsALink() =
        assertEquals(listOf("https://x.com/a"), links("https://x.com/a — текст"))

    @Test fun manyUnopenedBracketsAreDropped() =
        assertEquals(listOf("https://x.com/a"), links("see https://x.com/a" + ")".repeat(3000) + " ok"))

    @Test fun markdownWrappersAreDropped() {
        assertEquals(listOf("https://x.com/a"), links("see [https://x.com/a](https://x.com/a) now"))
        assertEquals(listOf("https://x.com/a", "https://y.com"), links("[docs](https://x.com/a) and **https://y.com**"))
        assertEquals(listOf("https://x.com/install.sh"), links("run `curl https://x.com/install.sh`"))
        assertEquals(listOf("https://x.com/a_b"), links("see _https://x.com/a_b_ now"))
        assertEquals(listOf("https://x.com/a_"), links("see https://x.com/a_ now"))
    }

    @Test fun gluedLinksAreSplit() =
        assertEquals(listOf("https://a.com", "https://b.com"), links("links: https://a.com,https://b.com"))

    @Test fun linkInsideALinkStaysWhole() {
        assertEquals(listOf("https://x.com/?u=https://y.com/b"), links("go https://x.com/?u=https://y.com/b now"))
        assertEquals(listOf("https://web.archive.org/web/1/https://y.com"), links("old https://web.archive.org/web/1/https://y.com copy"))
    }

    @Test fun emailIsNotALink() =
        assertEquals(emptyList<String>(), links("mail user@www.example.com or user@x.com"))

    @Test fun schemeAloneIsNotALink() = assertEquals(emptyList<String>(), links("type http:// or www. here"))

    @Test fun duplicatesAndMax() {
        assertEquals(listOf("https://a.com", "https://b.com"), links("https://a.com https://a.com https://b.com https://c.com", 2))
    }

    @Test fun linkTouchingTheScanLimitIsDropped() {
        val text = "x".repeat(ClipUrls.SCAN_LIMIT - 20) + " https://x.com/" + "a".repeat(100)
        assertEquals(emptyList<String>(), links(text))
    }

    @Test fun overlongLinkIsDropped() {
        val text = "see https://x.com/" + "a".repeat(ClipUrls.MAX_URL_LENGTH) + " ok"
        assertEquals(emptyList<String>(), links(text))
    }

    @Test fun display() {
        assertEquals("x.com/a", ClipUrls.display("https://www.x.com/a"))
        assertEquals("x.com", ClipUrls.display("www.x.com"))
    }
}
