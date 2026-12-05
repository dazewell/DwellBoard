// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.holdaction

import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings

/** The "Hold Enter" setting, as PointerTracker and Key see it. */
object HoldEnter {
    /**
     * Enter only gets a long press from its popup keys, and password, number, email and some
     * other fields give it none. A direct action needs the long press there too; Popup keeps
     * upstream's behaviour of no long press at all.
     */
    @JvmStatic
    fun enablesLongPress(code: Int): Boolean = isEnter(code) && action() != HoldAction.POPUP

    /**
     * The key code a long press on [code] should send, [HoldAction.NO_ACTION] when the hold is
     * used up, or [HoldAction.SHOW_POPUP] for the key's usual long press.
     */
    @JvmStatic
    fun resolve(code: Int, listener: KeyboardActionListener): Int {
        if (!isEnter(code)) return HoldAction.SHOW_POPUP
        val action = action()
        return HoldAction.code(action, HoldAction.isSmart(action) && listener.hasSelection())
    }

    // null only before settings are first loaded, e.g. in a test building a keyboard
    private fun action(): HoldAction = Settings.getValues()?.mHoldEnter ?: HoldAction.POPUP

    private fun isEnter(code: Int) = code == Constants.CODE_ENTER || code == KeyCode.SHIFT_ENTER
}
