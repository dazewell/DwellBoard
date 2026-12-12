// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.resize;

import helium314.keyboard.latin.settings.Defaults;

/**
 * The default arrays {@link ResizeValue} needs, read from Java on purpose. When ResizeValue.kt reads them
 * itself, a full build with Kotlin 2.4.0 generates an invalid Defaults.&lt;clinit&gt;: the loop of an
 * Array(4) {} loses its counter, and everything that touches Defaults fails with a VerifyError.
 * Incremental builds usually don't recompile Defaults.kt and so don't show it.
 */
final class SizeDefaults {
    private SizeDefaults() {}

    static Float[] height() { return Defaults.PREF_KEYBOARD_HEIGHT_SCALE; }

    static Float[] bottomPadding() { return Defaults.PREF_BOTTOM_PADDING_SCALE; }

    static Float[] sidePadding() { return Defaults.PREF_SIDE_PADDING_SCALE; }
}
