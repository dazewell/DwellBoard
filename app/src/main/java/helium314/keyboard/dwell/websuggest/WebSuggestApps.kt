// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.websuggest

import android.content.SharedPreferences
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings

/**
 * Apps whose web edit fields still get suggestions while "Don't always show suggestions for web edit fields"
 * is on. Read once per settings load (field switch or pref change), never per key.
 */
object WebSuggestApps {
    /** Stored packages; an absent or wrong-typed value reads as none, so a bad backup can't break typing. */
    @JvmStatic
    fun get(prefs: SharedPreferences): Set<String> =
        runCatching { prefs.getStringSet(Settings.PREF_WEB_SUGGEST_APPS, null) }.getOrNull()
            ?.filterTo(HashSet()) { it.isNotBlank() } ?: Defaults.PREF_WEB_SUGGEST_APPS

    @JvmStatic
    fun contains(prefs: SharedPreferences, packageName: String?): Boolean =
        packageName != null && packageName in get(prefs)

    fun set(prefs: SharedPreferences, packages: Set<String>) {
        // a fresh set, because SharedPreferences may keep the instance it was handed
        prefs.edit { putStringSet(Settings.PREF_WEB_SUGGEST_APPS, HashSet(packages)) }
    }
}
