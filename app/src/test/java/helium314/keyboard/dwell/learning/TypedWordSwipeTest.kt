// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import android.app.Activity
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import helium314.keyboard.latin.InputStyle
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.suggestions.SuggestedWordInfo
import helium314.keyboard.latin.suggestions.SuggestedWords
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class TypedWordSwipeTest {
    private lateinit var root: FrameLayout
    private lateinit var wordView: TextView
    private lateinit var swipe: TypedWordSwipe
    private lateinit var suggestions: SuggestedWords
    private val forwarded = mutableListOf<Int>()
    private val kept = mutableListOf<String>()
    private val keptInfos = mutableListOf<SuggestedWordInfo>()
    private var enabled = true
    private var distance = 100f
    private var clicks = 0

    @BeforeTest fun setup() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().visible().get()
        root = FrameLayout(activity)
        wordView = TextView(activity).apply { tag = 0; setOnClickListener { clicks++ } }
        root.addView(wordView, FrameLayout.LayoutParams(400, 60))
        activity.setContentView(root)
        root.layout(0, 0, 600, 60)
        wordView.layout(0, 0, 400, 60)
        assertTrue(root.isAttachedToWindow)
        assertTrue(wordView.isShown)
        swipe = TypedWordSwipe(activity)
        suggestions = words()
        distance = 100 * activity.resources.displayMetrics.density
        forwarded.clear()
        kept.clear()
        keptInfos.clear()
        clicks = 0
        enabled = true
    }

    private fun words(kind: Int = SuggestedWordInfo.KIND_TYPED): SuggestedWords {
        val info = SuggestedWordInfo("wrd", null, 1, kind, Dictionary.DICTIONARY_USER_TYPED,
            SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        return SuggestedWords(listOf(info), null, info, false, false, false, InputStyle.TYPING, 0)
    }

    private fun touch(action: Int, x: Float = 10f, y: Float = 20f, elapsed: Long = 10L) {
        val event = MotionEvent.obtain(100, 100 + elapsed, action, x, y, 0)
        try {
            swipe.dispatch(root, event, listOf(wordView), suggestions, enabled,
                { kept += it.word; keptInfos += it }, { forwarded += it.actionMasked; root.dispatchTouchEvent(it) })
            shadowOf(Looper.getMainLooper()).idle()
        } finally { event.recycle() }
    }

    private fun down() = touch(MotionEvent.ACTION_DOWN, elapsed = 0)
    private fun recognize() = touch(MotionEvent.ACTION_MOVE, 10 + distance)

    @Test fun `a swipe cancels the normal target once and never forwards its release`() {
        down()
        recognize()
        touch(MotionEvent.ACTION_MOVE, 15 + distance, elapsed = 20)
        touch(MotionEvent.ACTION_UP, 15 + distance, elapsed = 30)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), forwarded)
        assertEquals(listOf("wrd"), kept)
        assertEquals(0, clicks)
    }

    @Test fun `a slightly moving tap remains a normal tap`() {
        down()
        touch(MotionEvent.ACTION_MOVE, 11f)
        touch(MotionEvent.ACTION_UP, 11f)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP), forwarded)
        assertTrue(kept.isEmpty())
        assertEquals(1, clicks)
    }

    @Test fun `a vertical gesture remains available and cannot turn into keep once`() {
        down()
        touch(MotionEvent.ACTION_MOVE, y = -distance)
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP), forwarded)
        assertTrue(kept.isEmpty())
    }

    // Drift just past the touch slop, so the cone rule decides rather than the slop.
    private val drift get() = ViewConfiguration.get(root.context).scaledTouchSlop + 2f

    @Test fun `a swipe drifting up inside the keep cone stays tracked and is kept`() {
        down()
        touch(MotionEvent.ACTION_MOVE, 10 + 2.5f * drift, 20 - drift)
        assertTrue(swipe.isTracking)
        touch(MotionEvent.ACTION_MOVE, 10 + distance, 20 - drift, elapsed = 20)
        touch(MotionEvent.ACTION_UP, 10 + distance, 20 - drift, elapsed = 30)
        assertEquals(listOf("wrd"), kept)
    }

    @Test fun `a swipe steeper than the keep cone is handed back to the strip`() {
        down()
        touch(MotionEvent.ACTION_MOVE, 10 + 1.5f * drift, 20 - drift)
        assertFalse(swipe.isTracking)
        touch(MotionEvent.ACTION_UP, 10 + distance, 20 - drift, elapsed = 30)
        assertTrue(kept.isEmpty())
    }

    @Test fun `a leftward gesture cannot turn into keep once`() {
        down()
        touch(MotionEvent.ACTION_MOVE, 10 - distance)
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(MotionEvent.ACTION_UP, forwarded.last())
    }

    @Test fun `a held word keeps its long press instead of being swiped afterward`() {
        down()
        touch(MotionEvent.ACTION_MOVE, 10 + distance, elapsed = 2000)
        touch(MotionEvent.ACTION_UP, 10 + distance, elapsed = 2010)
        assertTrue(kept.isEmpty())
        assertEquals(MotionEvent.ACTION_UP, forwarded.last())
    }

    @Test fun `redraw before recognition leaves the gesture in the ordinary dispatcher`() {
        down()
        suggestions = words()
        recognize()
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(MotionEvent.ACTION_UP, forwarded.last())
    }

    @Test fun `redraw after recognition cannot turn release into a tap`() {
        down()
        recognize()
        swipe.invalidate()
        suggestions = words()
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), forwarded)
    }

    @Test fun `a different input session invalidates even the same displayed spelling`() {
        down()
        recognize()
        WordPopup.onStartInput()
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), forwarded)
    }

    @Test fun `multi touch after recognition stays consumed without committing`() {
        down()
        recognize()
        touch(MotionEvent.ACTION_POINTER_DOWN, 10 + distance)
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), forwarded)
    }

    @Test fun `multi touch before recognition cannot later become a swipe`() {
        down()
        touch(MotionEvent.ACTION_POINTER_DOWN)
        recognize()
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(MotionEvent.ACTION_UP, forwarded.last())
        assertEquals(0, forwarded.count { it == MotionEvent.ACTION_CANCEL })
    }

    @Test fun `vertical motion after recognition cancels without clicking`() {
        down()
        recognize()
        touch(MotionEvent.ACTION_MOVE, 10 + distance, -distance)
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), forwarded)
    }

    @Test fun `cancelling a recognized swipe consumes it and permits the next tap`() {
        down()
        recognize()
        touch(MotionEvent.ACTION_CANCEL, 10 + distance)
        down()
        touch(MotionEvent.ACTION_UP)
        assertTrue(kept.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), forwarded)
    }

    @Test fun `backtracking after recognition cancels without clicking`() {
        down()
        recognize()
        touch(MotionEvent.ACTION_MOVE)
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), forwarded)
    }

    @Test fun `hiding the strip after recognition cancels without clicking`() {
        down()
        recognize()
        root.visibility = View.INVISIBLE
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertTrue(kept.isEmpty())
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), forwarded)
    }

    @Test fun `only a visible typed entry at the starting position is eligible`() {
        for (mode in 0..3) {
            suggestions = words(if (mode == 0) SuggestedWordInfo.KIND_CORRECTION else SuggestedWordInfo.KIND_TYPED)
            enabled = mode != 1
            wordView.visibility = if (mode == 2) View.INVISIBLE else View.VISIBLE
            touch(MotionEvent.ACTION_DOWN, if (mode == 3) 500f else 10f, elapsed = 0)
            recognize()
            touch(MotionEvent.ACTION_UP, 10 + distance)
        }
        assertTrue(kept.isEmpty())
        assertEquals(0, forwarded.count { it == MotionEvent.ACTION_CANCEL })
    }

    private fun knownSpelling(
        visibleWord: String = "hello",
        kind: Int = SuggestedWordInfo.KIND_CORRECTION,
        style: InputStyle = InputStyle.TYPING
    ): SuggestedWords {
        val typed = SuggestedWordInfo("hello", null, 1, SuggestedWordInfo.KIND_TYPED,
            Dictionary.DICTIONARY_USER_TYPED, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        val visible = SuggestedWordInfo(visibleWord, null, 1, kind, Dictionary.DICTIONARY_USER_TYPED,
            SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        wordView.tag = 1 // Index 0 is the original, hidden typed entry; the displayed dictionary entry has the same spelling.
        return SuggestedWords(listOf(typed, visible), null, typed, true, false, false, style, 0)
    }

    @Test fun `the visible known spelling resolves to its hidden canonical typed entry`() {
        for (kind in listOf(SuggestedWordInfo.KIND_CORRECTION, SuggestedWordInfo.KIND_WHITELIST)) {
            suggestions = knownSpelling(kind = kind)
            down()
            recognize()
            touch(MotionEvent.ACTION_UP, 10 + distance)
            assertSame(suggestions.typedWordInfo, keptInfos.last())
            assertEquals(SuggestedWordInfo.KIND_TYPED, keptInfos.last().kind)
        }
        assertEquals(listOf("hello", "hello"), kept)
        assertEquals(0, clicks)
    }

    @Test fun `the canonical spelling is available during ordinary recorrection too`() {
        suggestions = knownSpelling(style = InputStyle.RECORRECTION)
        down()
        recognize()
        touch(MotionEvent.ACTION_UP, 10 + distance)
        assertSame(suggestions.typedWordInfo, keptInfos.single())
    }

    @Test fun `changed spellings and nonword suggestion actions cannot become keep once`() {
        val shapes = listOf(
            knownSpelling(visibleWord = "help"),
            knownSpelling(kind = SuggestedWordInfo.KIND_PREDICTION),
            knownSpelling(kind = SuggestedWordInfo.KIND_APP_DEFINED),
            knownSpelling(kind = SuggestedWordInfo.KIND_COMPLETION),
            knownSpelling(kind = SuggestedWordInfo.KIND_SHORTCUT),
            knownSpelling(style = InputStyle.PREDICTION),
            knownSpelling(style = InputStyle.BEGINNING_OF_SENTENCE_PREDICTION),
            knownSpelling(style = InputStyle.TAIL_BATCH),
            knownSpelling(style = InputStyle.UPDATE_BATCH)
        )
        for (shape in shapes) {
            suggestions = shape
            down()
            recognize()
            touch(MotionEvent.ACTION_UP, 10 + distance)
        }
        assertTrue(kept.isEmpty())
        assertEquals(0, forwarded.count { it == MotionEvent.ACTION_CANCEL })
    }

    @Test fun `word replacement metadata prevents swiping an otherwise exact spelling`() {
        for (replaceOriginal in listOf(false, true)) {
            suggestions = knownSpelling()
            (if (replaceOriginal) suggestions.typedWordInfo!! else suggestions.getInfo(1)).wordToReplace = "hello world"
            down()
            recognize()
            touch(MotionEvent.ACTION_UP, 10 + distance)
        }
        assertTrue(kept.isEmpty())
        assertEquals(0, forwarded.count { it == MotionEvent.ACTION_CANCEL })
    }
}
