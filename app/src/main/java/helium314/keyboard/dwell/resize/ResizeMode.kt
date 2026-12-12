// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.resize

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.InputView
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.FoldableUtils

/**
 * Resizing the open keyboard by dragging its edges. All of it runs on the main thread.
 *
 * The overlay swallows every touch on the keyboard, so it must never outlive the situation it was
 * opened in: [KeyboardSwitcher.endResizeMode] closes it when the window hides or another field
 * starts, and when the input view is recreated (rotation, theme) it is detached with the old view.
 */
object ResizeMode {
    private var overlay: ResizeOverlay? = null
    private var sizeChanged = false

    @JvmStatic
    val isActive get() = overlay != null

    fun toggle() {
        val switcher = KeyboardSwitcher.getInstance()
        if (isActive) return close()
        val keyboardView = switcher.mainKeyboardView ?: return
        val frame = switcher.wrapperView?.parent as? View ?: return
        val root = frame.parent as? InputView ?: return
        if (Settings.getValues().mIsFloatingKeyboard) // ignores these settings
            return switcher.showToast(root.context.getString(R.string.dwell_resize_floating), true)
        if (switcher.isShowingEmojiPalettes || switcher.isShowingClipboardHistory)
            switcher.resetKeyboardStateToAlphabet()
        if (!keyboardView.isShown) // only the toolbar is shown
            return switcher.showToast(root.context.getString(R.string.dwell_resize_no_keyboard), true)

        if (FoldableUtils.isFoldable) { // folding doesn't reload settings, so they may still be for the other state
            val settings = Settings.getInstance()
            settings.loadSettings(root.context, settings.current.mLocale, settings.current.mInputAttributes)
        }
        keyboardView.cancelAllOngoingEvents()
        val view = ResizeOverlay(root.context, frame, keyboardView)
        overlay = view
        root.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    /** Views that don't follow the size are rebuilt later, in [KeyboardSwitcher.endResizeMode]. */
    fun close() {
        val view = overlay ?: return
        overlay = null
        (view.parent as? InputView)?.removeView(view)
    }

    internal fun onSizeChanged() {
        sizeChanged = true
    }

    /** Whether the size was changed since the last call. */
    fun takeSizeChanged() = sizeChanged.also { sizeChanged = false }

    internal fun onDetached(view: ResizeOverlay) {
        if (overlay === view) overlay = null
    }
}
