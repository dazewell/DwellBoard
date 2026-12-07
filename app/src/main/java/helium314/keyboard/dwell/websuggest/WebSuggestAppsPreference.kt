// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.websuggest

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.NextScreenIcon
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsDestination
import helium314.keyboard.settings.preferences.Preference

/** Row under "Don't always show suggestions for web edit fields"; shows the chosen app count once there is one. */
@Composable
fun WebSuggestAppsPreference(setting: Setting) {
    // read on every composition so the count is current after coming back from the picker
    val count = WebSuggestApps.get(LocalContext.current.prefs()).size
    Preference(
        name = setting.title,
        description = if (count == 0) setting.description
            else pluralStringResource(R.plurals.dwell_learning_context_app_count, count, count),
        onClick = { SettingsDestination.navigateTo(SettingsDestination.WebSuggestApps) },
    ) { NextScreenIcon() }
}
