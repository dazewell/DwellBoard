// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.websuggest

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Settings
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class WebSuggestAppsTest {
    private lateinit var prefs: SharedPreferences

    @BeforeTest fun setUp() {
        prefs = RuntimeEnvironment.getApplication().getSharedPreferences("web_suggest_test", Context.MODE_PRIVATE)
        prefs.edit { clear() }
    }

    @Test fun `absent value means no apps`() {
        assertEquals(emptySet(), WebSuggestApps.get(prefs))
        assertFalse(WebSuggestApps.contains(prefs, "com.alibaba.aliexpresshd"))
    }

    @Test fun `stored app matches and others do not`() {
        WebSuggestApps.set(prefs, setOf("com.alibaba.aliexpresshd"))
        assertTrue(WebSuggestApps.contains(prefs, "com.alibaba.aliexpresshd"))
        assertFalse(WebSuggestApps.contains(prefs, "org.mozilla.firefox"))
        assertFalse(WebSuggestApps.contains(prefs, null))
    }

    @Test fun `blank entries are ignored`() {
        prefs.edit { putStringSet(Settings.PREF_WEB_SUGGEST_APPS, setOf("", " ", "a.b")) }
        assertEquals(setOf("a.b"), WebSuggestApps.get(prefs))
        assertFalse(WebSuggestApps.contains(prefs, ""))
    }

    @Test fun `value of another type reads as no apps`() {
        prefs.edit { putString(Settings.PREF_WEB_SUGGEST_APPS, "com.alibaba.aliexpresshd") }
        assertEquals(emptySet(), WebSuggestApps.get(prefs))
        assertFalse(WebSuggestApps.contains(prefs, "com.alibaba.aliexpresshd"))
    }

    @Test fun `removing the last app leaves an empty list`() {
        WebSuggestApps.set(prefs, setOf("a.b"))
        WebSuggestApps.set(prefs, WebSuggestApps.get(prefs) - "a.b")
        assertEquals(emptySet(), WebSuggestApps.get(prefs))
    }
}
