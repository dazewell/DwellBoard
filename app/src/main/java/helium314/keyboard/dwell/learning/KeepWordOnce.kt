// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.suggestions.SuggestedWordInfo

object KeepWordOnce {
    // WordComposer deactivates commit types other than manual picks and automatic decisions.
    const val COMMIT_TYPE = 4

    @JvmStatic
    fun spaceFollows(connection: RichInputConnection): Boolean =
        connection.getTextAfterCursor(1, 0)?.firstOrNull() == ' '

    @JvmStatic
    fun finishWithSpace(connection: RichInputConnection, spaceAlreadyThere: Boolean) {
        // A resumed word can already have its separator. Preserve it and place the cursor after it.
        if (spaceAlreadyThere) {
            val afterSpace = connection.expectedSelectionStart + 1
            connection.setSelection(afterSpace, afterSpace)
            // A failed cache reload can report false after the editor has moved. Do not insert at an uncertain cursor.
            return
        }
        connection.commitCodePoint(' '.code)
    }

    @JvmStatic
    fun canKeep(info: SuggestedWordInfo, composer: WordComposer, connection: RichInputConnection): Boolean =
        info.isKindOf(SuggestedWordInfo.KIND_TYPED) && info.word.isNotEmpty() && info.wordToReplace == null &&
            composer.isComposingWord && !composer.isBatchMode && !composer.isCursorFrontOrMiddleOfComposingWord &&
            info.word == composer.typedWord && connection.expectedSelectionStart >= 0 &&
            connection.expectedSelectionStart == connection.expectedSelectionEnd
}
