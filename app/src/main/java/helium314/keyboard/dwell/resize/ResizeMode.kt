// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.resize

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.InputView
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Settings

/**
 * Resizing the open keyboard by dragging its edges. All of it runs on the main thread.
 *
 * The overlay swallows every touch on the keyboard, so it must never outlive the situation it was
 * opened in: [KeyboardSwitcher.endResizeMode] closes it when the window hides or another field
 * starts, and when the input view is recreated (rotation, theme) it is detached with the old view.
 */
object ResizeMode {
    private var overlay: ResizeOverlay? = null

    @JvmStatic
    val isActive get() = overlay != null

    fun toggle() {
        val switcher = KeyboardSwitcher.getInstance()
        if (isActive) return switcher.endResizeMode(true)
        val keyboardView = switcher.mainKeyboardView ?: return
        val frame = switcher.wrapperView?.parent as? View ?: return
        val root = frame.parent as? InputView ?: return
        if (Settings.getValues().mIsFloatingKeyboard) // ignores these settings
            return switcher.showToast(root.context.getString(R.string.dwell_resize_floating), true)
        if (switcher.isShowingEmojiPalettes || switcher.isShowingClipboardHistory)
            switcher.resetKeyboardStateToAlphabet()
        if (!keyboardView.isShown) // only the toolbar is shown
            return switcher.showToast(root.context.getString(R.string.dwell_resize_no_keyboard), true)

        keyboardView.cancelAllOngoingEvents()
        val view = ResizeOverlay(root.context, frame, keyboardView)
        overlay = view
        root.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    /** Use [KeyboardSwitcher.endResizeMode] instead. Returns whether the keyboard size was changed. */
    fun close(): Boolean {
        val view = overlay ?: return false
        overlay = null
        (view.parent as? InputView)?.removeView(view)
        return view.sizeChanged
    }

    internal fun onDetached(view: ResizeOverlay) {
        if (overlay === view) overlay = null
    }
}
