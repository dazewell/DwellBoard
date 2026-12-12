// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.resize

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.core.content.edit
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
import helium314.keyboard.latin.settings.findIndexOfDefaultSetting
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.latin.utils.ResourceUtils

/** The size settings the resize mode edits. Same keys, defaults and ranges as the sliders in AppearanceScreen. */
internal enum class ResizeValue(
    private val prefix: String,
    private val dependsOnSplit: Boolean,
    val range: ClosedFloatingPointRange<Float>,
    val titleId: Int
) {
    HEIGHT(Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, false, 0.3f..1.5f, R.string.prefs_keyboard_height_scale),
    BOTTOM_PADDING(Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX, false, 0f..5f, R.string.prefs_bottom_padding_scale),
    SIDE_PADDING(Settings.PREF_SIDE_PADDING_SCALE_PREFIX, true, 0f..3f, R.string.prefs_side_padding_scale);

    // ResizeOverlay ends when the device is folded or unfolded, so this and sv are for the same variant
    private fun index(sv: SettingsValues): Int {
        val landscape = sv.mDisplayOrientation == Configuration.ORIENTATION_LANDSCAPE
        return if (dependsOnSplit) findIndexOfDefaultSetting(landscape, sv.mIsSplitKeyboardEnabled, FoldableUtils.isFolded)
            else findIndexOfDefaultSetting(landscape, FoldableUtils.isFolded)
    }

    fun key(sv: SettingsValues) = createPrefKeyForBooleanSettings(prefix, index(sv), if (dependsOnSplit) 3 else 2)

    fun default(sv: SettingsValues): Float = when (this) {
        HEIGHT -> SizeDefaults.height()
        BOTTOM_PADDING -> SizeDefaults.bottomPadding()
        SIDE_PADDING -> SizeDefaults.sidePadding()
    }[index(sv)]

    fun current(sv: SettingsValues) = when (this) {
        HEIGHT -> sv.mKeyboardHeightScale
        BOTTOM_PADDING -> sv.mBottomPaddingScale
        SIDE_PADDING -> sv.mSidePaddingScale
    }

    /** Pixels a scale of 1 stands for, calculated like in ResourceUtils.getKeyboardHeight and KeyboardParams.readAttributes. */
    fun basePx(themeContext: Context, sv: SettingsValues): Float = when (this) {
        HEIGHT -> ResourceUtils.getDefaultKeyboardHeight(themeContext.resources, sv.mShowsNumberRow).toFloat()
        BOTTOM_PADDING -> styleFraction(themeContext, R.styleable.Keyboard_keyboardBottomPadding,
            ResourceUtils.getKeyboardHeight(themeContext.resources, sv))
        SIDE_PADDING -> styleFraction(themeContext, R.styleable.Keyboard_keyboardLeftPadding,
            ResourceUtils.getKeyboardWidth(themeContext, sv))
    }

    /** Writing notifies Settings synchronously, so [Settings.getValues] is up to date afterwards (main thread only). */
    fun write(prefs: SharedPreferences, sv: SettingsValues, value: Float) = prefs.edit {
        if (value == default(sv)) remove(key(sv)) else putFloat(key(sv), value)
    }

    private fun styleFraction(themeContext: Context, attr: Int, size: Int): Float {
        val a = themeContext.obtainStyledAttributes(null, R.styleable.Keyboard, R.attr.keyboardStyle, R.style.Keyboard)
        return a.getFraction(attr, size, size, 0f).also { a.recycle() }
    }
}
