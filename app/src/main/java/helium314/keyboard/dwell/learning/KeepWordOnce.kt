// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.event.Event
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.inputlogic.SpaceState
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.suggestions.SuggestedWordInfo

object KeepWordOnce {
    // WordComposer deactivates commit types other than manual picks and automatic decisions.
    const val COMMIT_TYPE = 4
    const val SPACE_STATE = 6

    @JvmStatic
    fun isAtTextEnd(connection: RichInputConnection): Boolean =
        connection.getTextAfterCursor(1, 0)?.isEmpty() == true

    // Cursor right after the inserted space. Only read while the space state is SPACE_STATE, and every
    // reset of that state happens on the input thread, so a stale value is never compared.
    private var keptSpaceEnd = -1

    @JvmStatic
    fun stateAfterKeep(insertedSpace: Boolean, settings: SettingsValues, connection: RichInputConnection): Int {
        if (!insertedSpace) return if (settings.mAutospaceAfterSuggestion) SpaceState.PHANTOM else SpaceState.NONE
        keptSpaceEnd = connection.expectedSelectionStart
        return SPACE_STATE
    }

    @JvmStatic
    fun prepareForInput(state: Int, settings: SettingsValues, connection: RichInputConnection,
                        composer: WordComposer, event: Event, textInput: Boolean): Int {
        if (state != SPACE_STATE) return state
        // Combiners and glides may already have started the next word. Its existing separator belongs to the text.
        // A paste or other expected cursor move keeps the state, but a space before the new cursor is not ours.
        if (event.isConsumed || composer.isComposingWord || connection.hasSelection()
            || connection.expectedSelectionStart != keptSpaceEnd
            || connection.getCodePointBeforeCursor() != ' '.code) return SpaceState.NONE
        if (event.keyCode == KeyCode.SHIFT && settings.mShiftRemovesAutospace && isTextShift()) {
            connection.removeTrailingSpace()
            return SpaceState.NONE
        }
        // Shift+Enter is functional but types a line break, which must not keep the space in front of it.
        if (!textInput && event.isFunctionalKeyEvent && event.keyCode != KeyCode.SHIFT_ENTER) return state
        // Inside the next input's batch: replay the visible space through the normal suggestion-spacing rules.
        connection.removeTrailingSpace()
        return SpaceState.PHANTOM
    }

    // Upstream applies shift-removes-autospace only to alphabet and d-pad Shift (#1256).
    private fun isTextShift(): Boolean {
        val element = KeyboardSwitcher.getInstance().keyboard?.mId?.element ?: return true
        return element.isAlphabet || element == KeyboardElement.DPAD
    }

    @JvmStatic
    fun canKeep(info: SuggestedWordInfo, composer: WordComposer, connection: RichInputConnection): Boolean =
        info.isKindOf(SuggestedWordInfo.KIND_TYPED) && info.word.isNotEmpty() && info.wordToReplace == null &&
            composer.isComposingWord && !composer.isBatchMode && !composer.isCursorFrontOrMiddleOfComposingWord &&
            info.word == composer.typedWord && connection.expectedSelectionStart >= 0 &&
            connection.expectedSelectionStart == connection.expectedSelectionEnd
}
