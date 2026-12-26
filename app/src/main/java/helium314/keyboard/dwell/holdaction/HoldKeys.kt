// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.holdaction

import android.graphics.drawable.Drawable
import helium314.keyboard.dwell.wordslide.HeldSelection
import helium314.keyboard.dwell.wordslide.HoldWordSlide
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardView
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings

/** Hold actions as PointerTracker, Key and KeyboardView see them. Enter and space have a setting. */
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
    fun hasHoldAction(code: Int): Boolean = action(code) != HoldAction.POPUP

    /**
     * The key code a long press on [code] should send, [HoldAction.NO_ACTION] when the hold is
     * used up, or [HoldAction.SHOW_POPUP] for the key's usual long press.
     */
    @JvmStatic
    fun resolve(code: Int, listener: KeyboardActionListener): Int {
        val action = action(code)
        return HoldAction.code(action, HoldAction.isSmart(action) && listener.hasSelection())
    }

    /** Sends what [resolve] returned for [code], other than [HoldAction.SHOW_POPUP]. */
    @JvmStatic
    fun send(code: Int, holdCode: Int, listener: KeyboardActionListener) {
        if (holdCode == HoldAction.NO_ACTION) return
        if (code == Constants.CODE_SPACE && HoldWordSlide.selectsWords(holdCode))
            HeldSelection.hold { press(holdCode, listener) }
        else press(holdCode, listener)
    }

    private fun press(holdCode: Int, listener: KeyboardActionListener) {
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
        val action = action(code)
        if (action == HoldAction.POPUP) return fallback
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

    /** Redraws a key when a smart choice's hint would change, i.e. a selection appeared or went. */
    @JvmStatic
    fun onSelectionUpdate(hadSelection: Boolean, hasSelection: Boolean, view: KeyboardView?) {
        if (hadSelection && !hasSelection) HeldSelection.clear() // the same text selected again is not held
        if (hadSelection == hasSelection || view == null) return
        val keyboard = view.keyboard ?: return
        for (code in intArrayOf(Constants.CODE_ENTER, KeyCode.SHIFT_ENTER, Constants.CODE_SPACE))
            if (HoldAction.isSmart(action(code))) view.invalidateKey(keyboard.getKey(code))
    }

    // Settings are null only before first loaded, e.g. in a test building a keyboard
    private fun action(code: Int): HoldAction = when {
        isEnter(code) -> Settings.getValues()?.mHoldEnter
        code == Constants.CODE_SPACE -> Settings.getValues()?.mHoldSpace
        else -> null
    } ?: HoldAction.POPUP

    private fun isEnter(code: Int) = code == Constants.CODE_ENTER || code == KeyCode.SHIFT_ENTER
}
