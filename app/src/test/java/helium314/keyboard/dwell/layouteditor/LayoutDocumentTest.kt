// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.layouteditor

import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.ShadowProximityInfo
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.utils.LayoutType
import helium314.keyboard.latin.utils.LayoutType.Companion.folder
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import kotlinx.serialization.json.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.*

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class, ShadowProximityInfo::class])
class LayoutDocumentTest {
    private val ctx = Robolectric.setupService(LatinIME::class.java)
    private fun language(locale: Locale, name: String) = RichInputMethodSubtype.get(
        SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(locale, name, true))
    private val english = language(Locale.ENGLISH, "qwerty")

    @Test fun bundledSecondaryLayoutsValidateAndPreview() {
        for (type in LayoutType.entries.filterNot { it == LayoutType.MAIN }) {
            for (file in ctx.assets.list(type.folder)!!) {
                val text = ctx.assets.open("${type.folder}/$file").bufferedReader().use { it.readText() }
                val rows = if (text.isLayoutJson()) parseRows(text) else convertSimple(text)
                val draft = rows.render()
                assertEquals(rows, parseRows(draft), file)
                assertTrue(validDraft(ctx, type, draft), file)
                val result = previewRows(ctx, type, draft, english)
                assertTrue(result.isNotEmpty(), file)
                result.forEach { row -> assertEquals(1f, row.sumOf { it.mWidth.toDouble() }.toFloat(), 0.001f, file) }
            }
        }
    }

    @Test fun languageWidthsUseUnsavedDraft() {
        val russian = language(Locale.forLanguageTag("ru"), "russian")
        val text = """[[{"label":"shift","width":-0.12},{"type":"placeholder"},{"label":"delete","width":-0.12}],[{"label":"space"}]]"""
        fun width(language: RichInputMethodSubtype) =
            previewRows(ctx, LayoutType.FUNCTIONAL, text, language).dropLast(1).last().first().mWidth
        val before = width(english)
        assertTrue(before > width(russian))
        assertEquals(before, width(english))
    }

    @Test fun preserveExtensionsAndRejectHiddenErrors() {
        val text = """[[{"$":"variation_selector","default":{"label":"a","extra":[1,true]},"email":{"label":"@"}}]]"""
        val rows = parseRows(text)
        val edited = rows.replace(Slot(0, 0), rows[0][0].patch("uri", keyOf("/"))).render()
        assertEquals(rows[0][0]["default"], parseRows(edited)[0][0]["default"])
        assertTrue(validDraft(ctx, LayoutType.NUMBER, edited))
        assertFalse(validDraft(ctx, LayoutType.NUMBER, edited.replace("@", "")))
        assertFalse(validDraft(ctx, LayoutType.NUMBER, "[[oops"))
    }

    @Test fun hiddenPopupLimitUsesDisplayedLabel() {
        val text = """[[{"$":"variation_selector","default":{"label":"a"},"email":{"label":"b","popup":{"main":{"label":"abcdefghijk"}}}}]]"""
        assertFalse(validDraft(ctx, LayoutType.NUMBER, text))
        assertTrue(validDraft(ctx, LayoutType.NUMBER, text.replace("abcdefghijk", "abc|longer output")))
    }

    @Test fun previewUsesSelectedNumpadInEitherOrientation() {
        for (type in listOf(LayoutType.NUMPAD, LayoutType.NUMPAD_LANDSCAPE)) {
            val keys = previewRows(ctx, type, """[[{"label":"X"}]]""", english).single()
            assertEquals("X", keys.single { !it.isSpacer }.mLabel)
        }
    }

    @Test fun numberRowNeedsOneUsableRow() {
        assertFalse(validDraft(ctx, LayoutType.NUMBER_ROW, """[[{"label":"1"}],[{"label":"2"}]]"""))
        assertFalse(validDraft(ctx, LayoutType.NUMBER_ROW, """[[{"$":"keyboard_state_selector","emojiKeyEnabled":{"label":"1"}}]]"""))
        assertTrue(validDraft(ctx, LayoutType.NUMBER_ROW, """[[{"label":"1"}]]"""))
    }

    @Test fun validateInEditedKeyboardState() {
        val symbols = """[[{"$":"keyboard_state_selector","symbols":{"label":"!"}}]]"""
        assertTrue(validDraft(ctx, LayoutType.SYMBOLS, symbols))
        assertFalse(validDraft(ctx, LayoutType.SYMBOLS, symbols.replace("symbols", "alphabet")))
        assertTrue(validDraft(ctx, LayoutType.FUNCTIONAL, symbols))
        assertFalse(validDraft(ctx, LayoutType.FUNCTIONAL, "[[]]"))
    }

    @Test fun helpCoversEverySelectorAndFlag() {
        val labels = ctx.resources.getStringArray(R.array.dwell_le_flags)
        val help = ctx.resources.getStringArray(R.array.dwell_le_flag_help)
        assertEquals(labels.size, help.size)
        assertTrue(help.all { it.isNotBlank() })
        selectors.keys.forEach {
            assertNotEquals(R.string.dwell_le_help_conditions, selectorHelp(it))
            assertTrue(ctx.getString(selectorHelp(it)).isNotBlank())
        }
    }

    @Test fun moveRespectsGapsAndSeparators() {
        val rows = listOf(listOf(keyOf("a"), placeholder, keyOf("b")), listOf(placeholder), listOf(keyOf("c")))
        assertEquals(1, rows.splitIndex())
        val moved = rows.move(Slot(0, 0), Slot(0, 3))
        assertEquals(listOf(placeholder, keyOf("b"), keyOf("a")), moved[0])
        val across = moved.move(Slot(2, 0), Slot(0, 1))
        assertEquals(placeholder, across.first().first())
        assertEquals(keyOf("c"), across[0][1])
        assertTrue(across.last().isEmpty())
    }

    private fun multiText(points: String) = previewRows(ctx, LayoutType.NUMBER,
        """[[{"$":"multi_text_key","label":"at","codePoints":[$points]}]]""", english)
        .single().single { !it.isSpacer }

    @Test fun multiTextUsesOneCodePointOrAString() {
        assertEquals('@'.code, multiText("64").mCode)
        assertEquals(0x1f600, multiText("128512").mCode)
        assertEquals("ab", multiText("97,98").outputText)
    }

    @Test fun multiTextTreatsKeySpecSyntaxAsLiteralOutput() {
        assertEquals("a\\b", multiText("97,92,98").outputText)
        assertEquals("a|b", multiText("97,124,98").outputText)
        assertEquals("0x41", multiText("48,120,52,49").outputText)
        assertEquals("!code/1", multiText("33,99,111,100,101,47,49").outputText)
        val popup = """[[{"label":"a","popup":{"main":{"$":"multi_text_key","label":"x","codePoints":[97,92,98]}}}]]"""
        val key = previewRows(ctx, LayoutType.NUMBER, popup, english).single().single { !it.isSpacer }
        assertEquals("a\\b", key.mPopupKeys!!.first().mOutputText)
    }

    @Test fun conversionKeepsLiteralAliasesAndNamedKeys() {
        val text = convertSimple("enter enter\ndelete").render()
        val keys = previewRows(ctx, LayoutType.NUMBER, text, english).first().filterNot { it.isSpacer }
        assertEquals("enter", keys.first().mLabel)
        assertEquals("enter", keys.first().mPopupKeys!!.first().mLabel)
        assertEquals("delete_key", keys.last().mIconName)
    }

    @Test fun textConversionPreservesPopupOrder() {
        val rows = convertSimple("a ä á\nb\n\nc")
        assertEquals(2, rows.size)
        assertEquals(JsonArray(listOf(keyOf("ä"), keyOf("á"))), rows[0][0]["popup"]!!.jsonObject["relevant"])
    }
}
