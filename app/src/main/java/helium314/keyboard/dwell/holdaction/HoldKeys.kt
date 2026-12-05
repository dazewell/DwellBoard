// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.holdaction

import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings

/** Hold actions as PointerTracker and Key see them. Only Enter has a setting so far. */
object HoldKeys {
    /**
     * Whether holding the key runs a chosen action instead of its own long press. Key then
     * enables a long press even without popup keys (password, number, email and some other
     * fields give Enter none), and KeyboardView drops the popup hint the hold no longer opens.
     */
    @JvmStatic
    fun hasHoldAction(code: Int): Boolean = isEnter(code) && action() != HoldAction.POPUP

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

    /** Sends what [resolve] returned, other than [HoldAction.SHOW_POPUP]. */
    @JvmStatic
    fun send(holdCode: Int, listener: KeyboardActionListener) {
        if (holdCode == HoldAction.NO_ACTION) return
        listener.onPressKey(holdCode, 0, 1, HapticEvent.NO_HAPTICS)
        listener.onCodeInput(holdCode, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
        listener.onReleaseKey(holdCode, false)
    }

    // null only before settings are first loaded, e.g. in a test building a keyboard
    private fun action(): HoldAction = Settings.getValues()?.mHoldEnter ?: HoldAction.POPUP

    private fun isEnter(code: Int) = code == Constants.CODE_ENTER || code == KeyCode.SHIFT_ENTER
}
