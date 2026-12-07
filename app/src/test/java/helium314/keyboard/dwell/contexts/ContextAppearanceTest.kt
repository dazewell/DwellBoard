// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.contexts

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.LearningContexts
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class ContextAppearanceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.prefs()

    @BeforeTest
    fun reset() {
        prefs.edit().clear().commit()
        LearningContexts.setCurrentForPackage(prefs, null)
    }

    private fun key(key: String, id: String) = key + LearningContexts.keySuffix(id)

    private fun newContext(vararg packages: String) =
        LearningContexts.create(prefs, "c").id.also { LearningContexts.setPackages(prefs, it, setOf(*packages)) }

    @Test fun defaultContextSeesGlobalPrefs() {
        assertSame(prefs, ContextAppearance.overlay(prefs, LearningContexts.DEFAULT))
        assertSame(prefs, ContextAppearance.prefs(context))
    }

    @Test fun overridesApplyOnlyToTheirContext() {
        val a = newContext("app.a")
        prefs.edit().putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_DARK)
            .putString(key(Settings.PREF_THEME_COLORS, a), KeyboardTheme.THEME_OCEAN)
            .putBoolean(key(Settings.PREF_THEME_KEY_BORDERS, a), true).commit()
        LearningContexts.setCurrentForPackage(prefs, "app.a")
        val overlay = ContextAppearance.prefs(context)
        assertEquals(KeyboardTheme.THEME_OCEAN, overlay.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS))
        assertTrue(overlay.getBoolean(Settings.PREF_THEME_KEY_BORDERS, false))
        // not overridden: follows the global value
        assertEquals(Defaults.PREF_THEME_STYLE, overlay.getString(Settings.PREF_THEME_STYLE, Defaults.PREF_THEME_STYLE))
        LearningContexts.setCurrentForPackage(prefs, "app.other")
        assertEquals(KeyboardTheme.THEME_DARK, ContextAppearance.prefs(context).getString(Settings.PREF_THEME_COLORS, null))
    }

    @Test fun otherKeysAreNotOverridden() {
        val a = newContext()
        prefs.edit().putBoolean(Settings.PREF_THEME_DAY_NIGHT, true)
            .putBoolean(key(Settings.PREF_THEME_DAY_NIGHT, a), false)
            .putString(Settings.PREF_USER_COLORS_PREFIX + "mine", "[]").commit()
        val overlay = ContextAppearance.overlay(prefs, a)
        assertTrue(overlay.getBoolean(Settings.PREF_THEME_DAY_NIGHT, false))
        assertEquals("[]", overlay.getString(Settings.PREF_USER_COLORS_PREFIX + "mine", null))
    }

    @Test fun unusableOverridesFallBackToGlobal() {
        val a = newContext()
        prefs.edit().putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_ROUNDED)
            .putBoolean(Settings.PREF_THEME_KEY_BORDERS, true)
            .putBoolean(key(Settings.PREF_THEME_COLORS, a), true) // wrong type
            .putString(key(Settings.PREF_THEME_KEY_BORDERS, a), "false") // wrong type
            .putString(key(Settings.PREF_THEME_STYLE, a), "Removed style").commit()
        val overlay = ContextAppearance.overlay(prefs, a)
        assertEquals(Defaults.PREF_THEME_COLORS, overlay.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS))
        assertTrue(overlay.getBoolean(Settings.PREF_THEME_KEY_BORDERS, false))
        assertEquals(KeyboardTheme.STYLE_ROUNDED, overlay.getString(Settings.PREF_THEME_STYLE, null))
        assertNull(ContextAppearance.override(prefs, Settings.PREF_THEME_COLORS, a))

        ContextAppearance.removeUnusable(prefs, a)
        ContextAppearance.KEYS.forEach { assertFalse(prefs.contains(key(it, a))) }
    }

    @Test fun holoWhiteNeedsHoloStyle() {
        val a = newContext()
        // global Holo with holo_white, the context switches to Material and keeps inheriting colors
        prefs.edit().putString(Settings.PREF_THEME_STYLE, KeyboardTheme.STYLE_HOLO)
            .putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_HOLO_WHITE)
            .putString(key(Settings.PREF_THEME_STYLE, a), KeyboardTheme.STYLE_MATERIAL).commit()
        assertEquals(Defaults.PREF_THEME_COLORS, ContextAppearance.overlay(prefs, a).getString(Settings.PREF_THEME_COLORS, null))

        prefs.edit().putString(key(Settings.PREF_THEME_STYLE, a), KeyboardTheme.STYLE_HOLO).commit()
        assertEquals(KeyboardTheme.THEME_HOLO_WHITE, ContextAppearance.overlay(prefs, a).getString(Settings.PREF_THEME_COLORS, null))
    }

    @Test fun restoredListWithoutCurrentContextFallsBackToGlobal() {
        val a = newContext("app.a")
        LearningContexts.setCurrentForPackage(prefs, "app.a")
        // a restore replaces all prefs, but current is only updated at the next input start
        prefs.edit().clear().putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_DARK).commit()
        assertEquals(a, LearningContexts.current)
        assertEquals(KeyboardTheme.THEME_DARK, ContextAppearance.prefs(context).getString(Settings.PREF_THEME_COLORS, null))
    }

    @Test fun anyOverrideIgnoresContextsMissingFromTheList() {
        val a = newContext()
        assertFalse(ContextAppearance.anyOverride(prefs))
        prefs.edit().putString(key(Settings.PREF_THEME_COLORS, "0badc0de"), KeyboardTheme.THEME_DARK).commit()
        assertFalse(ContextAppearance.anyOverride(prefs))
        prefs.edit().putBoolean(key(Settings.PREF_THEME_KEY_BORDERS, a), false).commit()
        assertTrue(ContextAppearance.anyOverride(prefs))
    }

    @Test fun copyTakesOverridesButNothingFromDefault() {
        val a = newContext()
        val b = newContext()
        prefs.edit().putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_DARK)
            .putString(key(Settings.PREF_THEME_STYLE, a), KeyboardTheme.STYLE_PILL)
            .putBoolean(key(Settings.PREF_THEME_KEY_BORDERS, a), true)
            .putBoolean(key(Settings.PREF_THEME_COLORS, a), true).commit() // unusable, not copied
        ContextAppearance.copy(prefs, a, b)
        assertEquals(KeyboardTheme.STYLE_PILL, prefs.getString(key(Settings.PREF_THEME_STYLE, b), null))
        assertEquals(true, prefs.getBoolean(key(Settings.PREF_THEME_KEY_BORDERS, b), false))
        assertFalse(prefs.contains(key(Settings.PREF_THEME_COLORS, b)))

        val c = newContext()
        ContextAppearance.copy(prefs, LearningContexts.DEFAULT, c)
        ContextAppearance.KEYS.forEach { assertFalse(prefs.contains(key(it, c))) }
    }

    @Test fun deleteRemovesOverrides() {
        val a = newContext()
        ContextAppearance.KEYS.forEach { prefs.edit().putString(key(it, a), "x").commit() }
        prefs.edit().putString(Settings.PREF_THEME_COLORS, KeyboardTheme.THEME_DARK).commit()
        ContextAppearance.delete(prefs, a)
        ContextAppearance.KEYS.forEach { assertFalse(prefs.contains(key(it, a))) }
        assertEquals(KeyboardTheme.THEME_DARK, prefs.getString(Settings.PREF_THEME_COLORS, null))
    }

    @Test fun renamedUserColorsAreFollowed() {
        val a = newContext()
        prefs.edit().putString(Settings.PREF_USER_COLORS_PREFIX + "mine", "[]")
            .putString(key(Settings.PREF_THEME_COLORS_NIGHT, a), "mine")
            .putString(key(Settings.PREF_THEME_COLORS, a), KeyboardTheme.THEME_DARK).commit()
        assertTrue(KeyboardTheme.renameUserColors("mine", "ours", prefs))
        assertEquals("ours", prefs.getString(key(Settings.PREF_THEME_COLORS_NIGHT, a), null))
        assertEquals(KeyboardTheme.THEME_DARK, prefs.getString(key(Settings.PREF_THEME_COLORS, a), null))
    }
}
