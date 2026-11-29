// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.WordComposer
import helium314.keyboard.latin.suggestions.SuggestedWordInfo

object KeepWordOnce {
    // WordComposer deactivates commit types other than manual picks and automatic decisions.
    const val COMMIT_TYPE = 4

    @JvmStatic
    fun canKeep(info: SuggestedWordInfo, composer: WordComposer, connection: RichInputConnection): Boolean =
        info.isKindOf(SuggestedWordInfo.KIND_TYPED) && info.word.isNotEmpty() && info.wordToReplace == null &&
            composer.isComposingWord && !composer.isBatchMode && !composer.isCursorFrontOrMiddleOfComposingWord &&
            info.word == composer.typedWord && connection.expectedSelectionStart >= 0 &&
            connection.expectedSelectionStart == connection.expectedSelectionEnd
}
