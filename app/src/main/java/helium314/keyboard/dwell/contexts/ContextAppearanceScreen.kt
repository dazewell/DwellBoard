// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.contexts

import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import helium314.keyboard.dwell.learnedwords.ContextScaffold
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.LearningContexts
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.dialogs.ColorThemePickerDialog
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import helium314.keyboard.settings.preferences.ListPreference
import helium314.keyboard.settings.preferences.Preference

private fun dayNightMode(prefs: SharedPreferences) =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT)

private fun reloadTheme() = KeyboardSwitcher.getInstance().setThemeNeedsReload()

/** What context [id] overrides, for the row on the context screen. */
@Composable
internal fun contextAppearanceSummary(id: String): String {
    if (id == LearningContexts.DEFAULT) return stringResource(R.string.dwell_context_appearance_default_summary)
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val effective = ContextAppearance.overlay(prefs, id)
    // overridden keys only, but shown as the keyboard resolves them (holo_white may fall back)
    fun string(key: String) = if (ContextAppearance.override(prefs, key, id) == null) null else effective.getString(key, null)
    val borders = ContextAppearance.override(prefs, Settings.PREF_THEME_KEY_BORDERS, id) as? Boolean
    val parts = listOfNotNull(
        string(Settings.PREF_THEME_STYLE)?.getStringResourceOrName("style_name_", ctx),
        string(Settings.PREF_THEME_COLORS)?.getStringResourceOrName("theme_name_", ctx),
        if (dayNightMode(prefs)) string(Settings.PREF_THEME_COLORS_NIGHT)?.getStringResourceOrName("theme_name_", ctx) else null,
        borders?.let { stringResource(if (it) R.string.dwell_context_appearance_borders_on else R.string.dwell_context_appearance_borders_off) },
    ).distinct()
    return if (parts.isEmpty()) stringResource(R.string.dwell_context_appearance_same) else parts.joinToString(", ")
}

/** Theme style, colors and key borders of one app context. An absent override follows the Appearance settings live. */
@Composable
internal fun ContextAppearanceScreen(id: String, name: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
    // Rows below read the keys with upstream code, which throws on a wrong type from a hand-edited backup.
    // Unusable overrides are ignored by the keyboard anyway, so drop them before anything reads them here.
    remember(id) { ContextAppearance.removeUnusable(prefs, id) }
    val suffix = LearningContexts.keySuffix(id)
    val settings = remember(id) {
        ContextAppearance.KEYS.associateWith { key ->
            val title = when (key) {
                Settings.PREF_THEME_STYLE -> R.string.theme_style
                Settings.PREF_THEME_COLORS -> R.string.theme_colors
                Settings.PREF_THEME_COLORS_NIGHT -> R.string.theme_colors_night
                else -> R.string.key_borders
            }
            Setting(ctx, key + suffix, title) { }
        }
    }
    val effective = ContextAppearance.overlay(prefs, id)
    var confirmReset by rememberSaveable(id) { mutableStateOf(false) }

    ContextScaffold(stringResource(R.string.settings_screen_appearance), onBack) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())) {
            Text(name, Modifier.padding(horizontal = 16.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.dwell_context_appearance_intro),
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val styleSetting = settings.getValue(Settings.PREF_THEME_STYLE)
            ListPreference(
                styleSetting,
                KeyboardTheme.STYLES.map { it.getStringResourceOrName("style_name_", ctx) to it },
                prefs.getString(Settings.PREF_THEME_STYLE, Defaults.PREF_THEME_STYLE)!!,
                { prefs.edit { remove(styleSetting.key) } },
            ) {
                // same as the global style row: holo_white is only offered for Holo
                if (it != KeyboardTheme.STYLE_HOLO) prefs.edit {
                    listOf(Settings.PREF_THEME_COLORS, Settings.PREF_THEME_COLORS_NIGHT).forEach { key ->
                        if (ContextAppearance.override(prefs, key, id) == KeyboardTheme.THEME_HOLO_WHITE) remove(key + suffix)
                    }
                }
                reloadTheme()
            }
            ColorsRow(settings.getValue(Settings.PREF_THEME_COLORS), false, effective, Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS)
            if (dayNightMode(prefs))
                ColorsRow(settings.getValue(Settings.PREF_THEME_COLORS_NIGHT), true, effective, Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT)
            val bordersSetting = settings.getValue(Settings.PREF_THEME_KEY_BORDERS)
            ListPreference(
                bordersSetting,
                listOf(stringResource(R.string.dwell_context_appearance_on) to true, stringResource(R.string.dwell_context_appearance_off) to false),
                prefs.getBoolean(Settings.PREF_THEME_KEY_BORDERS, Defaults.PREF_THEME_KEY_BORDERS),
                { prefs.edit { remove(bordersSetting.key) } },
            ) { reloadTheme() }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            TextButton(
                onClick = { confirmReset = true },
                Modifier.padding(horizontal = 8.dp),
                enabled = ContextAppearance.KEYS.any { prefs.contains(it + suffix) },
            ) { Text(stringResource(R.string.dwell_context_appearance_reset)) }
        }
    }
    if (confirmReset) ThreeButtonAlertDialog(
        onDismissRequest = { confirmReset = false },
        onConfirmed = { ContextAppearance.delete(prefs, id); reloadTheme() },
        confirmButtonText = stringResource(R.string.dwell_context_appearance_reset),
        title = { Text(stringResource(R.string.dwell_context_appearance_reset)) },
        content = { Text(stringResource(R.string.dwell_context_appearance_reset_message, name)) },
        scrollContent = true,
    )
}

@Composable
private fun ColorsRow(setting: Setting, isNight: Boolean, effective: SharedPreferences, globalKey: String, globalDefault: String) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    var showDialog by rememberSaveable { mutableStateOf(false) }
    Preference(
        name = setting.title,
        description = effective.getString(globalKey, globalDefault)?.getStringResourceOrName("theme_name_", ctx),
        onClick = { showDialog = true },
    ) {
        if (prefs.contains(setting.key)) IconButton(onClick = { prefs.edit { remove(setting.key) }; reloadTheme() }) {
            Icon(painterResource(R.drawable.ic_settings_default), stringResource(R.string.dwell_context_appearance_use_global))
        }
    }
    if (showDialog) ColorThemePickerDialog(
        onDismissRequest = { showDialog = false },
        setting = setting,
        isNight = isNight,
        default = prefs.getString(globalKey, globalDefault)!!,
    )
}
