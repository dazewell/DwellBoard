// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.event.Event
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

    @JvmStatic
    fun prepareForInput(state: Int, settings: SettingsValues, connection: RichInputConnection,
                        composer: WordComposer, event: Event, textInput: Boolean): Int {
        if (state != SPACE_STATE) return state
        // Combiners and glides may already have started the next word. Its existing separator belongs to the text.
        if (event.isConsumed || composer.isComposingWord || connection.hasSelection()
            || connection.getCodePointBeforeCursor() != ' '.code) return SpaceState.NONE
        if (event.keyCode == KeyCode.SHIFT && settings.mShiftRemovesAutospace) {
            connection.removeTrailingSpace()
            return SpaceState.NONE
        }
        if (!textInput && event.isFunctionalKeyEvent) return state
        // Inside the next input's batch: replay the visible space through the normal suggestion-spacing rules.
        connection.removeTrailingSpace()
        return SpaceState.PHANTOM
    }

    @JvmStatic
    fun canKeep(info: SuggestedWordInfo, composer: WordComposer, connection: RichInputConnection): Boolean =
        info.isKindOf(SuggestedWordInfo.KIND_TYPED) && info.word.isNotEmpty() && info.wordToReplace == null &&
            composer.isComposingWord && !composer.isBatchMode && !composer.isCursorFrontOrMiddleOfComposingWord &&
            info.word == composer.typedWord && connection.expectedSelectionStart >= 0 &&
            connection.expectedSelectionStart == connection.expectedSelectionEnd
}
