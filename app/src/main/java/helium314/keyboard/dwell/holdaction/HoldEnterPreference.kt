// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.holdaction

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.preferences.ListPreference

@Composable
fun HoldEnterPreference(setting: Setting) {
    val copy = stringResource(R.string.copy)
    val items = listOf(
        stringResource(R.string.dwell_hold_action_popup) to HoldAction.POPUP,
        stringResource(R.string.clipboard) to HoldAction.CLIPBOARD,
        stringResource(R.string.emoji) to HoldAction.EMOJI,
        stringResource(R.string.dwell_hold_action_then, stringResource(R.string.select_all), copy) to HoldAction.SELECT_ALL_COPY,
        stringResource(R.string.dwell_hold_action_then, stringResource(R.string.select_word), copy) to HoldAction.SELECT_WORD_COPY,
        stringResource(R.string.dwell_hold_action_or, copy, stringResource(R.string.paste)) to HoldAction.COPY_PASTE,
        stringResource(R.string.select_all) to HoldAction.SELECT_ALL,
        copy to HoldAction.COPY,
        stringResource(R.string.cut) to HoldAction.CUT,
        stringResource(R.string.paste) to HoldAction.PASTE,
        stringResource(R.string.undo) to HoldAction.UNDO,
        stringResource(R.string.dwell_hold_action_nothing) to HoldAction.NOTHING,
    ).map { it.first to it.second.name }
    // Key decides at build time whether Enter has a long press, so cached keyboards must go
    ListPreference(setting, items, Defaults.PREF_HOLD_ENTER, description = stringResource(R.string.dwell_hold_enter_summary)) {
        KeyboardLayoutSet.onKeyboardThemeChanged()
    }
}
