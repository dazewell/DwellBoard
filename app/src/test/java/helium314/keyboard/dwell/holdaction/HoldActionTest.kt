// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.holdaction

import android.content.SharedPreferences
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.utils.ToolbarKey
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HoldActionTest {
    @Test fun popupKeepsTheUsualLongPress() {
        assertEquals(HoldAction.SHOW_POPUP, HoldAction.code(HoldAction.POPUP, false))
        assertEquals(HoldAction.SHOW_POPUP, HoldAction.code(HoldAction.POPUP, true))
    }

    @Test fun nothingUsesUpTheHold() {
        assertEquals(HoldAction.NO_ACTION, HoldAction.code(HoldAction.NOTHING, false))
        assertEquals(HoldAction.NO_ACTION, HoldAction.code(HoldAction.NOTHING, true))
    }

    @Test fun smartActionsSelectThenCopy() {
        assertEquals(KeyCode.CLIPBOARD_SELECT_ALL, HoldAction.code(HoldAction.SELECT_ALL_COPY, false))
        assertEquals(KeyCode.CLIPBOARD_COPY, HoldAction.code(HoldAction.SELECT_ALL_COPY, true))
        assertEquals(KeyCode.CLIPBOARD_SELECT_WORD, HoldAction.code(HoldAction.SELECT_WORD_COPY, false))
        assertEquals(KeyCode.CLIPBOARD_COPY, HoldAction.code(HoldAction.SELECT_WORD_COPY, true))
        assertEquals(KeyCode.CLIPBOARD_PASTE, HoldAction.code(HoldAction.COPY_PASTE, false))
        assertEquals(KeyCode.CLIPBOARD_COPY, HoldAction.code(HoldAction.COPY_PASTE, true))
    }

    @Test fun plainActionsIgnoreSelection() {
        val expected = mapOf(
            HoldAction.CLIPBOARD to KeyCode.CLIPBOARD,
            HoldAction.EMOJI to KeyCode.EMOJI,
            HoldAction.EXPAND_SELECTION to KeyCode.DWELL_EXPAND_SELECTION,
            HoldAction.SELECT_ALL to KeyCode.CLIPBOARD_SELECT_ALL,
            HoldAction.COPY to KeyCode.CLIPBOARD_COPY,
            HoldAction.CUT to KeyCode.CLIPBOARD_CUT,
            HoldAction.PASTE to KeyCode.CLIPBOARD_PASTE,
            HoldAction.UNDO to KeyCode.UNDO,
        )
        for ((action, code) in expected) {
            assertEquals(code, HoldAction.code(action, false), action.name)
            assertEquals(code, HoldAction.code(action, true), action.name)
        }
    }

    @Test fun onlyCombinedChoicesAreSmart() {
        val smart = HoldAction.entries.filter { HoldAction.isSmart(it) }
        assertEquals(listOf(HoldAction.SELECT_ALL_COPY, HoldAction.SELECT_WORD_COPY, HoldAction.COPY_PASTE), smart)
    }

    @Test fun storedNamesRoundTrip() {
        for (action in HoldAction.entries) assertEquals(action, HoldAction.fromName(action.name))
    }

    @Test fun unknownOrBadStoredValuesFallBackToPopup() {
        assertEquals(HoldAction.POPUP, HoldAction.fromName(null))
        assertEquals(HoldAction.POPUP, HoldAction.fromName("SELECT_EVERYTHING"))
        assertEquals(HoldAction.POPUP, HoldAction.fromName("copy"))
        assertEquals(HoldAction.CUT, HoldAction.read(prefs { "CUT" }, "k", "POPUP"))
        assertEquals(HoldAction.POPUP, HoldAction.read(prefs { "gone" }, "k", "POPUP"))
        assertEquals(HoldAction.POPUP, HoldAction.read(prefs { throw ClassCastException() }, "k", "POPUP"))
    }

    @Test fun smartChoicesIconTheNextHold() {
        assertEquals(ToolbarKey.SELECT_ALL.name, HoldAction.iconName(HoldAction.code(HoldAction.SELECT_ALL_COPY, false)))
        assertEquals(ToolbarKey.COPY.name, HoldAction.iconName(HoldAction.code(HoldAction.SELECT_ALL_COPY, true)))
        assertEquals(ToolbarKey.SELECT_WORD.name, HoldAction.iconName(HoldAction.code(HoldAction.SELECT_WORD_COPY, false)))
        assertEquals(ToolbarKey.PASTE.name, HoldAction.iconName(HoldAction.code(HoldAction.COPY_PASTE, false)))
    }

    @Test fun everyDirectChoiceHasAnIcon() {
        for (action in HoldAction.entries) {
            if (action == HoldAction.POPUP || action == HoldAction.NOTHING) continue
            for (selected in listOf(false, true))
                assertNotNull(HoldAction.iconName(HoldAction.code(action, selected)), action.name)
        }
        assertNull(HoldAction.iconName(HoldAction.SHOW_POPUP))
        assertNull(HoldAction.iconName(HoldAction.NO_ACTION))
    }

    private fun prefs(getString: () -> String?): SharedPreferences =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, _ ->
            if (method.name == "getString") getString() else throw UnsupportedOperationException(method.name)
        } as SharedPreferences
}
