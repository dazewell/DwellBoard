// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import android.app.Application
import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.dwell.FacilitatorHarness
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.CapsMode
import helium314.keyboard.latin.DictionaryFacilitator
import helium314.keyboard.latin.InputStyle
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.inputlogic.InputLogic
import helium314.keyboard.latin.inputlogic.SpaceState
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

    private fun autospace(enabled: Boolean = true, inputType: Int = InputType.TYPE_CLASS_TEXT, locale: Locale = Locale.ENGLISH) {
        context.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_SUGGESTION, enabled) }
        ShadowInputMethodService.currentInputType = inputType
        Settings.getInstance().loadSettings(context, locale,
            InputAttributes(EditorInfo().apply { this.inputType = inputType }, false, context.packageName))
    }

    private fun type(character: Char) = logic.onCodeInput(Settings.getValues(),
        Event.createEventForCodePointFromUnknownSource(character.code), CapsMode.OFF, ime.mHandler)

    private fun assertSameAsOrdinaryPick(character: Char) = assertSameAsOrdinaryPick { type(character) }

    private fun assertSameAsOrdinaryPick(input: () -> Unit) {
        autospace()
        assertNotNull(pick(compose("wrd"), false))
        input()
        val ordinary = ShadowInputMethodService.text
        reset()
        autospace()
        assertNotNull(pick(compose("wrd"), true))
        assertEquals("wrd ", ShadowInputMethodService.text)
        input()
        assertEquals(ordinary, ShadowInputMethodService.text)
    }

    @Test fun skipCommitsExactSpellingWithoutLearningAndNextPickLearns() {
        val skipped = compose("wrd")
        assertNotNull(pick(skipped, true))
        assertEquals("wrd", ShadowInputMethodService.text)
        assertEquals("", ShadowInputMethodService.composingText)
        assertFalse(composer.isComposingWord)
        Mockito.verify(facilitator, Mockito.never()).addToUserHistory(any(), anyBoolean(), any(), anyLong(), anyBoolean(), anyBoolean())

        logic.mConnection.commitText(" ", 1)
        assertNotNull(pick(compose("blorpy"), false))
        assertEquals("wrd blorpy", ShadowInputMethodService.text)
        verifyLearned("blorpy")
    }

    @Test fun skipCancelsAPendingHistoryWriteForTheTypedWord() {
        assertNotNull(pick(compose("wrd"), true))
        Mockito.verify(facilitator).unlearnFromUserHistory(eq("wrd"), any(), anyLong(),
            eq(DictionaryFacilitator.UnlearnEvent.REJECTION))
    }

    @Test fun ordinaryPickDoesNotCancelHistoryWrites() {
        assertNotNull(pick(compose("wrd"), false))
        Mockito.verify(facilitator, Mockito.never()).unlearnFromUserHistory(any(), any(), anyLong(), any())
    }

    @Test fun skipAddsOneImmediateSpaceWithSuggestionAutospaceEnabled() {
        autospace()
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

    @Test fun everyExistingSuffixKeepsItsTextAndCursor() {
        for (suffix in listOf(" next", ", next", ". next", "\nnext", "\r\nnext")) {
            reset()
            autospace()
            logic.mConnection.commitText("wrd$suffix", 1)
            assertTrue(logic.mConnection.setSelection(0, 3))
            assertNotNull(pick(compose("wrd"), true))
            assertEquals("wrd$suffix", ShadowInputMethodService.text)
            assertEquals(3, ShadowInputMethodService.selectionStart)
            assertEquals(3, ShadowInputMethodService.selectionEnd)
            Mockito.verify(facilitator, Mockito.never()).addToUserHistory(any(), anyBoolean(), any(), anyLong(), anyBoolean(), anyBoolean())
        }
    }

    @Test fun keepingResumedWordPreservesExistingUndoHistory() {
        context.prefs().edit { putBoolean(Settings.PREF_KEYBOARD_UNDO, true) }
        autospace()
        assertTrue(Settings.getValues().mKeyboardUndoEnabled)
        logic.mConnection.commitText("old next", 1)
        assertTrue(logic.mConnection.setSelection(0, 3))
        logic.mConnection.beginBatchEdit()
        val typed = compose("wrd")
        logic.mConnection.endBatchEdit()
        assertNotNull(pick(typed, true))
        assertEquals("wrd next", ShadowInputMethodService.text)
        assertEquals(1, logic.mConnection.performKeyboardUndo(false))
        assertEquals("old next", ShadowInputMethodService.text)
    }

    @Test fun periodAfterSkipMatchesOrdinarySuggestionPick() = assertSameAsOrdinaryPick('.')

    @Test fun commaAfterSkipMatchesOrdinarySuggestionPick() = assertSameAsOrdinaryPick(',')

    @Test fun explicitSpaceAfterSkipMatchesOrdinarySuggestionPick() = assertSameAsOrdinaryPick(' ')

    @Test fun nextLetterAfterSkipMatchesOrdinarySuggestionPick() = assertSameAsOrdinaryPick('a')

    @Test fun shiftEnterAfterSkipMatchesOrdinarySuggestionPick() = assertSameAsOrdinaryPick {
        logic.onCodeInput(Settings.getValues(), Event.createSoftwareKeypressEvent(KeyCode.SHIFT_ENTER, 0, 0, 0, false),
            CapsMode.OFF, ime.mHandler)
    }

    @Test fun textInputAfterSkipMatchesOrdinarySuggestionPick() {
        fun textInput() = logic.onTextInput(Settings.getValues(),
            Event.createSoftwareTextEvent("abc", KeyCode.MULTIPLE_CODE_POINTS), CapsMode.OFF, ime.mHandler)
        autospace()
        assertNotNull(pick(compose("wrd"), false))
        textInput()
        val ordinary = ShadowInputMethodService.text
        reset()
        autospace()
        assertNotNull(pick(compose("wrd"), true))
        assertEquals("wrd ", ShadowInputMethodService.text)
        textInput()
        assertEquals(ordinary, ShadowInputMethodService.text)
    }

    @Test fun emailFieldDoesNotReceiveAnAutomaticSpace() {
        autospace(inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        assertNotNull(pick(compose("wrd"), true))
        assertEquals("wrd", ShadowInputMethodService.text)
    }

    @Test fun urlPrefixDoesNotReceiveAnAutomaticSpace() {
        autospace()
        logic.mConnection.commitText("https://", 1)
        assertNotNull(pick(compose("wrd"), true))
        assertEquals("https://wrd", ShadowInputMethodService.text)
    }

    @Test fun languageWithoutSpacesDoesNotReceiveAnAutomaticSpace() {
        autospace(locale = Locale.forLanguageTag("th"))
        assertFalse(Settings.getValues().mSpacingAndPunctuations.mCurrentLanguageHasSpaces)
        assertNotNull(pick(compose("wrd"), true))
        assertEquals("wrd", ShadowInputMethodService.text)
    }

    private fun prepare(event: Event): Int {
        logic.mConnection.beginBatchEdit()
        return try {
            KeepWordOnce.prepareForInput(KeepWordOnce.SPACE_STATE, Settings.getValues(),
                logic.mConnection, composer, event, false)
        } finally {
            logic.mConnection.endBatchEdit()
        }
    }

    @Test fun shiftRemovesTheVisibleSpaceOnlyWhenThatOptionIsEnabled() {
        for (removesSpace in listOf(false, true)) {
            reset()
            context.prefs().edit { putBoolean(Settings.PREF_SHIFT_REMOVES_AUTOSPACE, removesSpace) }
            autospace()
            assertNotNull(pick(compose("wrd"), true))
            val shift = Event.createSoftwareKeypressEvent(KeyCode.SHIFT, 0, 0, 0, false)
            assertEquals(if (removesSpace) SpaceState.NONE else KeepWordOnce.SPACE_STATE, prepare(shift))
            assertEquals(if (removesSpace) "wrd" else "wrd ", ShadowInputMethodService.text)
        }
    }

    @Test fun consumedEventRetiresTheVisibleSpaceStateWithoutDeletingTheSeparator() {
        autospace()
        assertNotNull(pick(compose("wrd"), true))
        val consumed = Event.createConsumedEvent(Event.createEventForCodePointFromUnknownSource('a'.code))
        assertEquals(SpaceState.NONE, prepare(consumed))
        assertEquals("wrd ", ShadowInputMethodService.text)
    }

    @Test fun backspaceAfterSkipDeletesOnlyTheSpace() {
        autospace()
        assertNotNull(pick(compose("wrd"), true))
        logic.onCodeInput(Settings.getValues(), Event.createSoftwareKeypressEvent(KeyCode.DELETE, 0, 0, 0, false),
            CapsMode.OFF, ime.mHandler)
        assertEquals("wrd", ShadowInputMethodService.text)
        val state = InputLogic::class.java.getDeclaredField("mSpaceState").apply { isAccessible = true }.getInt(logic)
        assertEquals(SpaceState.NONE, state)
    }

    @Test fun keptSpaceStateDoesNotCollideWithUpstreamSpaceStates() {
        val upstream = SpaceState::class.java.declaredFields
            .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == Int::class.javaPrimitiveType }
            .map { it.getInt(null) }
        assertTrue(upstream.isNotEmpty())
        assertFalse(KeepWordOnce.SPACE_STATE in upstream)
    }

    @Test fun pastedTrailingSpaceIsNotTreatedAsTheKeptSpace() {
        autospace()
        assertNotNull(pick(compose("wrd"), true))
        logic.mConnection.commitText("x ", 1)
        assertEquals(SpaceState.NONE, prepare(Event.createEventForCodePointFromUnknownSource('.'.code)))
        assertEquals("wrd x ", ShadowInputMethodService.text)
    }

    @Test fun existingCompositionAndBatchWordRetireTheVisibleSpaceState() {
        for (batch in listOf(false, true)) {
            reset()
            autospace()
            assertNotNull(pick(compose("wrd"), true))
            if (batch) composer.setBatchInputWord("next") else compose("next")
            val before = ShadowInputMethodService.text
            assertEquals(SpaceState.NONE, prepare(Event.createEventForCodePointFromUnknownSource('a'.code)))
            assertEquals(before, ShadowInputMethodService.text)
        }
    }

    @Test fun completedGlideRetiresTheVisibleSpaceStateWithoutDuplicatingItsSeparator() {
        context.prefs().edit {
            putBoolean(Settings.PREF_AUTOSPACE_AFTER_GESTURE_TYPING, false)
            putBoolean(Settings.PREF_AUTO_CAP, false)
        }
        autospace()
        assertNotNull(pick(compose("wrd"), true))
        val glide = info("next", SuggestedWordInfo.KIND_CORRECTION)
        val suggestions = SuggestedWords(listOf(glide), null, null, true, false, false, InputStyle.TAIL_BATCH, 2)
        logic.onUpdateTailBatchInputCompleted(Settings.getValues(), suggestions, Mockito.mock(KeyboardSwitcher::class.java))
        assertEquals("wrd next", ShadowInputMethodService.text)
        assertEquals("next", ShadowInputMethodService.composingText)
        val state = InputLogic::class.java.getDeclaredField("mSpaceState").apply { isAccessible = true }.getInt(logic)
        assertEquals(SpaceState.NONE, state)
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
