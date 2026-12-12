// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.resize

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.common.Constants.Separators
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.upgradeToolbarPrefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** App start runs [upgradeToolbarPrefs], so toolbars customized before the key existed get it too. */
@RunWith(RobolectricTestRunner::class)
class ResizeToolbarKeyTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().prefs()
    private val stored get() = prefs.getString(Settings.PREF_TOOLBAR_KEYS, null)!!
    private val customized = listOf("UNDO" to true, "VOICE" to false, "COPY" to true)
        .joinToString(Separators.ENTRY) { it.first + Separators.KV + it.second }

    @Test fun customizedToolbarGetsTheKeySwitchedOff() {
        prefs.edit(commit = true) { putString(Settings.PREF_TOOLBAR_KEYS, customized) }
        upgradeToolbarPrefs(prefs)
        assertTrue(stored.startsWith(customized + Separators.ENTRY)) // order and state are kept
        assertTrue(ToolbarKey.DWELL_RESIZE.name + Separators.KV + false in stored.split(Separators.ENTRY))
    }

    @Test fun repeatingItKeepsTheUsersChoice() {
        val enabled = customized + Separators.ENTRY + ToolbarKey.DWELL_RESIZE.name + Separators.KV + true
        prefs.edit(commit = true) { putString(Settings.PREF_TOOLBAR_KEYS, enabled) }
        upgradeToolbarPrefs(prefs)
        val once = stored
        upgradeToolbarPrefs(prefs)
        assertEquals(once, stored)
        assertTrue(stored.startsWith(enabled))
    }

    @Test fun uncustomizedToolbarStaysUnset() {
        prefs.edit(commit = true) { remove(Settings.PREF_TOOLBAR_KEYS) }
        upgradeToolbarPrefs(prefs)
        assertFalse(prefs.contains(Settings.PREF_TOOLBAR_KEYS))
    }
}
