// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import android.app.Application
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.dwell.FacilitatorHarness
import helium314.keyboard.event.Event
import helium314.keyboard.latin.CapsMode
import helium314.keyboard.latin.DictionaryFacilitator
import helium314.keyboard.latin.InputStyle
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.inputlogic.InputLogic
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.suggestions.SuggestedWordInfo
import helium314.keyboard.latin.suggestions.SuggestedWords
import helium314.keyboard.latin.suggestions.SuggestionStripViewAccessor
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodService::class])
class KeepWordOnceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var ime: LatinIME
    private lateinit var facilitator: DictionaryFacilitator
    private lateinit var logic: InputLogic
    private val composer: WordComposer get() = InputLogic::class.java.getDeclaredField("mWordComposer")
        .apply { isAccessible = true }.get(logic) as WordComposer

    @BeforeTest fun reset() {
        ShadowInputMethodService.reset()
        context.prefs().edit {
            clear()
            putBoolean(Settings.PREF_AUTOSPACE_AFTER_SUGGESTION, false)
        }
        FacilitatorHarness.loadSettings(context)
        // Attach a service context without starting its asynchronous dictionaries or keyboard UI.
        ime = Robolectric.buildService(LatinIME::class.java).get()
        facilitator = Mockito.mock(DictionaryFacilitator::class.java)
        Mockito.`when`(facilitator.currentLocale).thenReturn(Locale.ENGLISH)
        logic = InputLogic(ime, Mockito.mock(SuggestionStripViewAccessor::class.java), facilitator)
        logic.mConnection.onStartInput()
        assertTrue(logic.mConnection.resetCachesUponCursorMoveAndReturnSuccess(0, 0, false))
        ShadowSystemClock.advanceBy(Duration.ofMillis(1))
        assertTrue(Settings.getValues().needsToLookupSuggestions())
        assertFalse(logic.mConnection.hasSlowInputConnection())
    }

    private fun compose(word: String): SuggestedWordInfo {
        composer.reset()
        word.codePoints().forEach { code ->
            composer.applyProcessedEvent(composer.processEvent(Event.createEventForCodePointFromUnknownSource(code)))
        }
        assertTrue(logic.mConnection.setComposingText(word, 1))
        val info = info(word)
        logic.mSuggestedWords = SuggestedWords(listOf(info), null, info, false, false, false, InputStyle.TYPING, 1)
        return info
    }

    private fun info(word: String, kind: Int = SuggestedWordInfo.KIND_TYPED) = SuggestedWordInfo(
        word, null, 0, kind, Dictionary.DICTIONARY_USER_TYPED,
        SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE
    )

    private fun pick(info: SuggestedWordInfo, keepOnce: Boolean) = logic.onPickSuggestionManually(
        Settings.getValues(), info, CapsMode.OFF, ime.mHandler, keepOnce
    )

    private fun verifyLearned(word: String) {
        Mockito.verify(facilitator).addToUserHistory(eq(word), anyBoolean(), any(), anyLong(), anyBoolean(), eq(true))
    }

    @Test fun skipCommitsExactSpellingWithoutLearningAndNextPickLearns() {
        val skipped = compose("wrd")
        assertNotNull(pick(skipped, true))
        assertEquals("wrd ", ShadowInputMethodService.text)
        assertEquals("", ShadowInputMethodService.composingText)
        assertFalse(composer.isComposingWord)
        Mockito.verify(facilitator, Mockito.never()).addToUserHistory(any(), anyBoolean(), any(), anyLong(), anyBoolean(), anyBoolean())

        assertNotNull(pick(compose("blorpy"), false))
        assertEquals("wrd blorpy", ShadowInputMethodService.text)
        verifyLearned("blorpy")
    }

    @Test fun skipAddsOneImmediateSpaceWithSuggestionAutospaceEnabled() {
        context.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_SUGGESTION, true) }
        FacilitatorHarness.loadSettings(context)
        assertNotNull(pick(compose("wrd"), true))
        assertEquals("wrd ", ShadowInputMethodService.text)
        assertNotNull(pick(compose("blorpy"), false))
        assertEquals("wrd blorpy", ShadowInputMethodService.text)
        verifyLearned("blorpy")
    }

    @Test fun ordinaryTapStillLearnsTheTypedSpelling() {
        val typed = compose("wrd")
        assertNotNull(logic.onPickSuggestionManually(Settings.getValues(), typed, CapsMode.OFF, ime.mHandler))
        assertEquals("wrd", ShadowInputMethodService.text)
        verifyLearned("wrd")
    }

    @Test fun resumedWordAdvancesOverItsExistingSpaceWithoutDuplicatingIt() {
        logic.mConnection.commitText("wrd next", 1)
        assertTrue(logic.mConnection.setSelection(0, 3))
        assertNotNull(pick(compose("wrd"), true))
        assertEquals("wrd next", ShadowInputMethodService.text)
        assertEquals(4, ShadowInputMethodService.selectionStart)
        assertEquals(4, ShadowInputMethodService.selectionEnd)
        Mockito.verify(facilitator, Mockito.never()).addToUserHistory(any(), anyBoolean(), any(), anyLong(), anyBoolean(), anyBoolean())
    }

    @Test fun rejectedAdvanceDoesNotInsertAtAnUncertainCursor() {
        logic.mConnection.commitText("wrd next", 1)
        assertTrue(logic.mConnection.setSelection(0, 3))
        val typed = compose("wrd")
        ShadowInputMethodService.rejectSelectionAfter = 1
        assertNotNull(pick(typed, true))
        assertEquals("wrd next", ShadowInputMethodService.text)
    }

    @Test fun staleSpellingAndNonTypedCandidatesHaveNoEffects() {
        compose("wrd")
        Mockito.clearInvocations(facilitator)
        assertNull(pick(info("other"), true))
        assertNull(pick(info("wrd", SuggestedWordInfo.KIND_CORRECTION), true))
        assertEquals("wrd", ShadowInputMethodService.text)
        assertEquals("wrd", ShadowInputMethodService.composingText)
        Mockito.verifyNoInteractions(facilitator)
    }

    @Test fun middleCursorSelectionAndBatchInputCannotBeSkipped() {
        val typed = compose("wrd")
        composer.setCursorPositionWithinWord(1)
        assertNull(pick(typed, true))
        composer.setCursorPositionWithinWord(3)
        logic.mConnection.setSelection(0, 3)
        assertNull(pick(typed, true))
        logic.mConnection.setSelection(3, 3)
        composer.setBatchInputWord("wrd")
        assertNull(pick(typed, true))
        assertEquals("wrd", ShadowInputMethodService.text)
        Mockito.verify(facilitator, Mockito.never()).addToUserHistory(any(), anyBoolean(), any(), anyLong(), anyBoolean(), anyBoolean())
    }

    @Test fun allWordPopupMarkersHaveASeparatingSpace() {
        assertEquals("💡 wrd", context.getString(R.string.dwell_learned_word_popup, "wrd"))
        assertEquals("🚫 wrd", context.getString(R.string.dwell_blocked_word_popup, "wrd"))
        assertEquals("↷ wrd", context.getString(R.string.dwell_skipped_word_popup, "wrd"))
    }
}
