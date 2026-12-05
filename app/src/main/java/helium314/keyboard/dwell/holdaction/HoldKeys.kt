// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.holdaction

import android.graphics.drawable.Drawable
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardView
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings

/** Hold actions as PointerTracker, Key and KeyboardView see them. Only Enter has a setting so far. */
object HoldKeys {
    /**
     * Where the hint reads the selection while drawing. Set once by the IME's action listener;
     * like KeyboardSwitcher's own LatinIME reference, it lives as long as the service.
     */
    @JvmStatic
    var selectionSource: KeyboardActionListener? = null

    /**
     * Whether holding the key runs a chosen action instead of its own long press. Key then
     * enables a long press even without popup keys (password, number, email and some other
     * fields give Enter none), and KeyboardView shows the action's icon as the hint.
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

    /**
     * The hint icon for [code]: [fallback] when the key keeps its long press, otherwise the icon
     * of what a hold would do now, which for the smart choices depends on the selection.
     */
    @JvmStatic
    fun hintIcon(code: Int, iconsSet: KeyboardIconsSet, alpha: Int, fallback: Drawable?): Drawable? {
        if (!hasHoldAction(code)) return fallback
        val action = action()
        val selected = HoldAction.isSmart(action) && selectionSource?.hasSelection() == true
        val name = HoldAction.iconName(HoldAction.code(action, selected)) ?: return null
        return ownCopy(name, iconsSet)?.also { it.alpha = alpha }
    }

    // The icons set hands out shared drawables, also shown in the toolbar and clipboard strip; the
    // hint tints and sizes its own copy. A reloaded icons set brings new originals, so copy again.
    private val copies = HashMap<String, Pair<Drawable, Drawable>>()

    private fun ownCopy(name: String, iconsSet: KeyboardIconsSet): Drawable? {
        val shared = iconsSet.getIconDrawable(name) ?: return null
        copies[name]?.let { if (it.first === shared) return it.second }
        val copy = shared.constantState?.newDrawable()?.mutate() ?: return null
        copies[name] = shared to copy
        return copy
    }

    /** Redraws Enter when a smart choice's hint would change, i.e. a selection appeared or went. */
    @JvmStatic
    fun onSelectionUpdate(hadSelection: Boolean, hasSelection: Boolean, view: KeyboardView?) {
        if (hadSelection == hasSelection || view == null || !HoldAction.isSmart(action())) return
        val keyboard = view.keyboard ?: return
        view.invalidateKey(keyboard.getKey(Constants.CODE_ENTER))
        view.invalidateKey(keyboard.getKey(KeyCode.SHIFT_ENTER))
    }

    // null only before settings are first loaded, e.g. in a test building a keyboard
    private fun action(): HoldAction = Settings.getValues()?.mHoldEnter ?: HoldAction.POPUP

    private fun isEnter(code: Int) = code == Constants.CODE_ENTER || code == KeyCode.SHIFT_ENTER
}
