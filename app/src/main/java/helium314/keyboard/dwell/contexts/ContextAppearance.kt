// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.contexts

import android.content.Context
import android.content.SharedPreferences
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.LearningContexts
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

/**
 * Per-context appearance: an app context can override theme style, colors and key borders.
 * An override is the global pref key plus [LearningContexts.keySuffix], stored as a plain typed pref
 * so backup and restore carry it like any other setting. A missing key means the context follows
 * the global value.
 */
object ContextAppearance {
    val KEYS = arrayOf(
        Settings.PREF_THEME_STYLE, Settings.PREF_THEME_COLORS, Settings.PREF_THEME_COLORS_NIGHT, Settings.PREF_THEME_KEY_BORDERS
    )

    /** Prefs as the theme code should see them for the app context that currently has input focus. */
    @JvmStatic
    fun prefs(context: Context): SharedPreferences = overlay(context.prefs(), LearningContexts.current)

    fun overlay(base: SharedPreferences, id: String): SharedPreferences =
        if (id == LearningContexts.DEFAULT) base else Overlay(base, id)

    /** Override of [key] in context [id], or null if there is none or it is unusable (restored data is untrusted). */
    fun override(prefs: SharedPreferences, key: String, id: String): Any? {
        if (id == LearningContexts.DEFAULT) return null
        val k = key + LearningContexts.keySuffix(id)
        if (!prefs.contains(k)) return null
        return try {
            when (key) {
                Settings.PREF_THEME_KEY_BORDERS -> prefs.getBoolean(k, false)
                Settings.PREF_THEME_STYLE -> prefs.getString(k, null)?.takeIf { it in KeyboardTheme.STYLES }
                else -> prefs.getString(k, null)
            }
        } catch (_: ClassCastException) {
            null
        }
    }

    /** Whether any listed context overrides its look. Ids missing from the list are ignored, e.g. orphans of a restore. */
    fun anyOverride(prefs: SharedPreferences): Boolean =
        LearningContexts.getAll(prefs).any { c -> KEYS.any { prefs.contains(it + LearningContexts.keySuffix(c.id)) } }

    fun copy(prefs: SharedPreferences, from: String, to: String) {
        // Default holds the global look, which a new context follows anyway
        if (from == LearningContexts.DEFAULT || to == LearningContexts.DEFAULT) return
        val editor = prefs.edit()
        KEYS.forEach { key ->
            val k = key + LearningContexts.keySuffix(to)
            when (val value = override(prefs, key, from)) {
                is Boolean -> editor.putBoolean(k, value)
                is String -> editor.putString(k, value)
            }
        }
        editor.apply()
    }

    /** Removes overrides of [id] that the keyboard ignores (wrong type, unknown style). */
    fun removeUnusable(prefs: SharedPreferences, id: String) {
        if (id == LearningContexts.DEFAULT) return
        val unusable = KEYS.filter { prefs.contains(it + LearningContexts.keySuffix(id)) && override(prefs, it, id) == null }
        if (unusable.isEmpty()) return
        val editor = prefs.edit()
        unusable.forEach { editor.remove(it + LearningContexts.keySuffix(id)) }
        editor.apply()
    }

    fun delete(prefs: SharedPreferences, id: String) {
        if (id == LearningContexts.DEFAULT) return
        val editor = prefs.edit()
        KEYS.forEach { editor.remove(it + LearningContexts.keySuffix(id)) }
        editor.apply()
    }

    /** Called inside the edit that renames a user color theme, so context overrides keep pointing at it. */
    @JvmStatic
    fun renameColors(editor: SharedPreferences.Editor, prefs: SharedPreferences, from: String, to: String) {
        LearningContexts.getAll(prefs).forEach { c ->
            listOf(Settings.PREF_THEME_COLORS, Settings.PREF_THEME_COLORS_NIGHT).forEach { key ->
                if (override(prefs, key, c.id) == from) editor.putString(key + LearningContexts.keySuffix(c.id), to)
            }
        }
    }

    /** Read-only view for the theme code: edits and listeners go straight to [base]. */
    private class Overlay(private val base: SharedPreferences, private val id: String) : SharedPreferences by base {
        private fun override(key: String?): Any? = if (key == null || key !in KEYS) null else ContextAppearance.override(base, key, id)

        override fun getString(key: String?, defValue: String?): String? {
            val value = override(key) as? String ?: base.getString(key, defValue)
            if (value != KeyboardTheme.THEME_HOLO_WHITE) return value
            // holo_white only exists for Holo, and the context may have changed the style without touching colors
            val fallback = when (key) {
                Settings.PREF_THEME_COLORS -> Defaults.PREF_THEME_COLORS
                Settings.PREF_THEME_COLORS_NIGHT -> Defaults.PREF_THEME_COLORS_NIGHT
                else -> return value
            }
            return if (getString(Settings.PREF_THEME_STYLE, Defaults.PREF_THEME_STYLE) == KeyboardTheme.STYLE_HOLO) value else fallback
        }

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            override(key) as? Boolean ?: base.getBoolean(key, defValue)

        override fun contains(key: String?): Boolean = override(key) != null || base.contains(key)
    }
}
