// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.holdaction

import android.content.SharedPreferences
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.utils.ToolbarKey

/**
 * What holding a key does instead of opening its popup. Stored by name. Not tied to Enter,
 * so other keys can get the same choice later.
 */
enum class HoldAction {
    POPUP, CLIPBOARD, EMOJI, SELECT_ALL_COPY, SELECT_WORD_COPY, COPY_PASTE, EXPAND_SELECTION,
    SELECT_ALL, COPY, CUT, PASTE, UNDO, NOTHING;

    companion object {
        /** Key code for the popup path, which the hook leaves to the key's own long press. */
        const val SHOW_POPUP = Int.MIN_VALUE
        /** The hold is used up and does nothing. */
        const val NO_ACTION = Int.MIN_VALUE + 1

        /** An absent, stale or wrongly typed stored value is the popup, never a crash. */
        @JvmStatic
        fun read(prefs: SharedPreferences, key: String, default: String): HoldAction =
            fromName(runCatching { prefs.getString(key, default) }.getOrNull())

        fun fromName(name: String?): HoldAction = entries.firstOrNull { it.name == name } ?: POPUP

        /**
         * The key code a hold sends. The smart choices pick by selection, as the keyboard last
         * saw it, so a copy follows a select-all only on the next hold.
         */
        fun code(action: HoldAction, hasSelection: Boolean): Int = when (action) {
            POPUP -> SHOW_POPUP
            NOTHING -> NO_ACTION
            CLIPBOARD -> KeyCode.CLIPBOARD
            EMOJI -> KeyCode.EMOJI
            SELECT_ALL_COPY -> if (hasSelection) KeyCode.CLIPBOARD_COPY else KeyCode.CLIPBOARD_SELECT_ALL
            SELECT_WORD_COPY -> if (hasSelection) KeyCode.CLIPBOARD_COPY else KeyCode.CLIPBOARD_SELECT_WORD
            COPY_PASTE -> if (hasSelection) KeyCode.CLIPBOARD_COPY else KeyCode.CLIPBOARD_PASTE
            EXPAND_SELECTION -> KeyCode.DWELL_EXPAND_SELECTION
            SELECT_ALL -> KeyCode.CLIPBOARD_SELECT_ALL
            COPY -> KeyCode.CLIPBOARD_COPY
            CUT -> KeyCode.CLIPBOARD_CUT
            PASTE -> KeyCode.CLIPBOARD_PASTE
            UNDO -> KeyCode.UNDO
        }

        /** The toolbar key whose icon shows what [code] returned, or null for no icon. */
        fun iconName(holdCode: Int): String? = when (holdCode) {
            KeyCode.CLIPBOARD -> ToolbarKey.CLIPBOARD
            KeyCode.EMOJI -> ToolbarKey.EMOJI
            KeyCode.CLIPBOARD_SELECT_ALL -> ToolbarKey.SELECT_ALL
            KeyCode.CLIPBOARD_SELECT_WORD, KeyCode.DWELL_EXPAND_SELECTION -> ToolbarKey.SELECT_WORD
            KeyCode.CLIPBOARD_COPY -> ToolbarKey.COPY
            KeyCode.CLIPBOARD_CUT -> ToolbarKey.CUT
            KeyCode.CLIPBOARD_PASTE -> ToolbarKey.PASTE
            KeyCode.UNDO -> ToolbarKey.UNDO
            else -> null
        }?.name

        fun isSmart(action: HoldAction) = action == SELECT_ALL_COPY || action == SELECT_WORD_COPY || action == COPY_PASTE
    }
}
