// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.undo

import android.text.Selection
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class KeyboardUndoTest {
    private val history = KeyboardUndo()
    private val ic = object : BaseInputConnection(View(RuntimeEnvironment.getApplication()), true) {
        var reads = 0
        var rejectSelection = false
        var rejectSelectionAfter = 0
        var invalidateDuringRead = false
        var readCap = Int.MAX_VALUE
        override fun getExtractedText(request: ExtractedTextRequest?, flags: Int) = ExtractedText().apply {
            selectionStart = Selection.getSelectionStart(editable)
            selectionEnd = Selection.getSelectionEnd(editable)
        }
        override fun getTextBeforeCursor(length: Int, flags: Int): CharSequence? {
            reads++
            if (invalidateDuringRead) {
                invalidateDuringRead = false
                val worker = Thread { history.reload() }
                worker.start()
                worker.join(1000)
                assertFalse(worker.isAlive)
            }
            return super.getTextBeforeCursor(minOf(length, readCap), flags)
        }
        override fun getSelectedText(flags: Int): CharSequence? {
            reads++
            return super.getSelectedText(flags)
        }
        override fun setSelection(start: Int, end: Int): Boolean {
            if (rejectSelectionAfter > 0 && --rejectSelectionAfter == 0) return false
            return !rejectSelection && super.setSelection(start, end)
        }
    }
    private val text get() = ic.editable!!.toString()
    private val start get() = Selection.getSelectionStart(ic.editable)
    private val end get() = Selection.getSelectionEnd(ic.editable)
    private val composing: String get() {
        val from = BaseInputConnection.getComposingSpanStart(ic.editable!!)
        return if (from < 0) "" else text.substring(from, start)
    }
    private var cacheStart = 0
    private val committed: String get() {
        val composingStart = start - composing.length
        return text.substring(minOf(cacheStart, composingStart), composingStart)
    }
    private fun reloadCache() {
        history.reload()
        cacheStart = maxOf(0, start - 1024)
    }

    private fun begin(allowed: Boolean = true) = history.begin(ic, committed, composing, start, end, allowed)
    private fun finish() = history.end(ic, committed, composing, start, end)
    private fun replacing(from: Int, to: Int, newCursor: Int = 1) =
        history.replacing(ic, committed, composing, start, end, from, to, newCursor)
    private fun moveCursor(position: Int) {
        // An outside tap: the editor moves first, then the keyboard reloads its cache outside a batch.
        Selection.setSelection(ic.editable, position)
        reloadCache()
    }
    private fun setText(value: String, cursor: Int = value.length) {
        ic.finishComposingText()
        ic.editable!!.replace(0, ic.editable!!.length, value)
        Selection.setSelection(ic.editable, cursor)
        history.reset()
        cacheStart = maxOf(0, cursor - 1024)
    }
    private fun type(word: String) {
        begin()
        history.composing(composing, word)
        replacing(start - composing.length, end, 1)
        ic.setComposingText(word, 1)
        finish()
    }
    private fun commit(value: String) {
        begin()
        history.beforeCommit(ic, committed, composing, value, start, end)
        replacing(start - composing.length, end, 1)
        ic.commitText(value, 1)
        finish()
    }
    private fun replay(redo: Boolean = false): KeyboardUndo.Snapshot? {
        begin()
        val result = history.replay(ic, redo)
        // The connection sets its cache to the restored prefix without reading back.
        if (result != null) cacheStart = result.origin
        finish()
        return result
    }

    @Test fun correctionIsSeparateFromTypingAndRoundTrips() {
        setText("")
        type("t"); type("te"); type("teh")
        begin()
        history.beforeCommit(ic, committed, composing, "the", start, end)
        replacing(0, end, 1)
        ic.commitText("the", 1)
        replacing(start, end, 1)
        ic.commitText(" ", 1)
        finish()
        assertEquals("the ", text)
        assertNotNull(replay())
        assertEquals("teh", text)
        assertNotNull(replay(true))
        assertEquals("the ", text)
        assertNotNull(replay())
        assertEquals("teh", text)
        assertNotNull(replay())
        assertEquals("", text)
        assertNull(replay())
    }

    @Test fun suggestionRestoresTypedText() {
        setText("prefix ")
        type("w"); type("wo")
        commit("word")
        assertNotNull(replay())
        assertEquals("prefix wo", text)
        assertNotNull(replay(true))
        assertEquals("prefix word", text)
    }

    @Test fun pasteCutAndSelectionReplacementRestoreSelection() {
        for (replacement in listOf("", "new", "longer replacement")) {
            setText("before original after")
            Selection.setSelection(ic.editable, 7, 15)
            commit(replacement)
            assertEquals("before $replacement after", text)
            assertNotNull(replay())
            assertEquals("before original after", text)
            assertEquals(7, start)
            assertEquals(15, end)
            assertNotNull(replay(true))
            assertEquals("before $replacement after", text)
        }
    }

    @Test fun deletionAndNewEditClearRedo() {
        setText("hello world")
        begin()
        replacing(start - 5, end, 1)
        ic.deleteSurroundingText(5, 0)
        finish()
        assertNotNull(replay())
        assertEquals("hello world", text)
        commit("!")
        assertNull(replay(true))
        assertEquals("hello world!", text)
    }

    @Test fun normalTypingUsesNoEditorReadsAndDisabledModeRetainsNothing() {
        setText("")
        type("h"); type("he"); type("hel")
        assertEquals(0, ic.reads)
        begin(false)
        replacing(start, end, 1)
        ic.commitText("!", 1)
        finish()
        assertNull(replay())
    }

    @Test fun changedTextFailsValidationWithoutEditing() {
        setText("before ")
        commit("paste")
        ic.editable!!.replace(0, 1, "B")
        assertNull(replay())
        assertEquals("Before paste", text)
        ic.editable!!.replace(0, 1, "b")
        assertNull(replay())
        assertEquals("before paste", text)
    }

    @Test fun undoWorksAfterTheCursorMovedAway() {
        setText("one two")
        commit(" three")
        moveCursor(0)
        assertNotNull(replay())
        assertEquals("one two", text)
        assertEquals(7, start)
        moveCursor(3)
        assertNotNull(replay(true))
        assertEquals("one two three", text)
    }

    @Test fun typingThenTapKeepsTheWholeHistory() {
        setText("")
        type("h"); type("hi")
        commit("hi ")
        moveCursor(1)
        moveCursor(3)
        assertNotNull(replay())
        assertEquals("hi", text)
        assertNotNull(replay())
        assertEquals("", text)
    }

    @Test fun typingNeverMergesAcrossACursorMoveAfterAnAppEdit() {
        setText("Hi, there. ")
        type("O"); type("Ok")
        ic.finishComposingText()
        ic.editable!!.insert(0, "So, ")
        // The old entry's end (13) now falls right after "there".
        moveCursor(13)
        type("x")
        assertEquals("So, Hi, therex. Ok", text)
        assertNotNull(replay())
        assertEquals("So, Hi, there. Ok", text)
        assertNull(replay())
        assertEquals("So, Hi, there. Ok", text)
    }

    @Test fun typingAfterUndoNeverMergesIntoAShiftedEntry() {
        setText("Hi, ")
        type("t"); type("th"); type("the"); type("ther"); type("there")
        ic.finishComposingText()
        moveCursor(0)
        ic.editable!!.insert(0, "So ")
        moveCursor(9)
        type("x")
        assertNotNull(replay())
        assertEquals("So Hi, there", text)
        type("y")
        assertEquals("So Hi, thyere", text)
        assertNotNull(replay())
        assertEquals("So Hi, there", text)
        assertNull(replay())
        assertEquals("So Hi, there", text)
    }

    @Test fun editAtANewCursorStacksOnOlderEdits() {
        setText("abc")
        commit("d")
        moveCursor(0)
        commit("x")
        assertEquals("xabcd", text)
        assertNotNull(replay())
        assertEquals("abcd", text)
        assertNotNull(replay())
        assertEquals("abc", text)
    }

    @Test fun navigationInsideABatchRecapturesBeforeTheFirstEdit() {
        setText("abc def")
        commit("!")
        begin()
        history.selection(3, 3, start, end)
        ic.setSelection(3, 3)
        reloadCache()
        replacing(start, end)
        ic.commitText("X", 1)
        finish()
        assertEquals("abcX def!", text)
        assertNotNull(replay())
        assertEquals("abc def!", text)
        assertNotNull(replay())
        assertEquals("abc def", text)
    }

    @Test fun navigationAfterAnEditInTheSameBatchClears() {
        setText("abc")
        commit("d")
        begin()
        replacing(start, end)
        ic.commitText("e", 1)
        history.selection(0, 0, start, end)
        ic.setSelection(0, 0)
        finish()
        assertNull(replay())
        assertEquals("abcde", text)
    }

    @Test fun cursorKeysKeepHistoryButOtherKeyEventsClearIt() {
        setText("abc")
        commit("d")
        history.keyEvent(android.view.KeyEvent.KEYCODE_DPAD_LEFT)
        moveCursor(3)
        assertNotNull(replay())
        assertEquals("abc", text)
        commit("d")
        history.keyEvent(android.view.KeyEvent.KEYCODE_V)
        assertNull(replay())
    }

    @Test fun cursorKeyThenEditInOneBatchIsNotRecapturedFromAStaleCache() {
        setText("abc")
        commit("d")
        begin()
        history.keyEvent(android.view.KeyEvent.KEYCODE_DPAD_LEFT)
        replacing(start, end)
        ic.commitText("e", 1)
        finish()
        assertNull(replay())
    }

    @Test fun uncachedDeleteInsideABatchIsNeverRecorded() {
        setText("say hello")
        commit("!")
        begin()
        history.invalidate()
        ic.deleteSurroundingText(1, 0)
        replacing(start, end)
        ic.commitText("?", 1)
        finish()
        assertNull(replay())
        assertEquals("say hello?", text)
    }

    @Test fun farEditWaitsInsteadOfReadingTheDocument() {
        val tail = "x".repeat(40000)
        setText("ab$tail", 2)
        commit("c")
        moveCursor(text.length)
        assertNull(replay())
        assertFalse(history.replayAttempted)
        assertEquals("abc$tail", text)
        moveCursor(3)
        assertNotNull(replay())
        assertEquals("ab$tail", text)
    }

    @Test fun largeCutIsNotReinsertedAfterTextShiftsBeforeIt() {
        val block = "block ".repeat(400)
        setText("keep $block tail")
        Selection.setSelection(ic.editable, 5, 5 + block.length)
        reloadCache()
        begin()
        history.selection(end, end, start, end)
        ic.setSelection(end, end)
        reloadCache()
        replacing(5, end)
        ic.deleteSurroundingText(block.length, 0)
        finish()
        assertEquals("keep  tail", text)
        ic.editable!!.insert(0, "- ")
        // The recorded cursor position, so only the snapshot's text can reveal the shift.
        moveCursor(5)
        assertNull(replay())
        assertEquals("- keep  tail", text)
    }

    @Test fun snapshotWithoutContextNeedsTheRecordedCursor() {
        setText("z".repeat(1500) + "ab")
        cacheStart = start
        commit("!")
        assertNotNull(replay())
        assertEquals("z".repeat(1500) + "ab", text)
        ic.editable!!.insert(0, "--")
        assertNull(replay(true))
        assertFalse(history.replayAttempted)
        assertEquals("--" + "z".repeat(1500) + "ab", text)
    }

    @Test fun shortEditorReadKeepsHistory() {
        setText("before ")
        commit("paste")
        ic.readCap = 3
        assertNull(replay())
        assertEquals("before paste", text)
        ic.readCap = Int.MAX_VALUE
        assertNotNull(replay())
        assertEquals("before ", text)
    }

    @Test fun invalidationAndSessionResetDropBothStacks() {
        setText("before ")
        commit("paste")
        history.invalidate()
        assertNull(replay())
        commit("again")
        assertNotNull(replay())
        history.reset()
        assertNull(replay(true))
    }

    @Test fun shiftedCacheOriginKeepsAbsolutePositions() {
        setText("x".repeat(1500))
        commit("paste")
        assertNotNull(replay())
        assertEquals("x".repeat(1500), text)
        assertNotNull(replay(true))
        assertEquals("x".repeat(1500) + "paste", text)
    }

    @Test fun uncapturedDeletionAndOversizedPasteInvalidateHistory() {
        setText("x".repeat(1500))
        begin()
        replacing(0, end, 1)
        ic.deleteSurroundingText(1500, 0)
        finish()
        assertNull(replay())
        assertEquals("", text)
        commit("x".repeat(9000))
        assertNull(replay())
        assertEquals(9000, text.length)
    }

    @Test fun largePasteAndCutStayUndoable() {
        val clip = "word ".repeat(1000)
        setText("before ")
        commit(clip)
        assertNotNull(replay())
        assertEquals("before ", text)
        assertNotNull(replay(true))
        assertEquals("before $clip", text)
        Selection.setSelection(ic.editable, 7, 7 + clip.length)
        reloadCache()
        begin()
        history.selection(end, end, start, end)
        ic.setSelection(end, end)
        reloadCache()
        replacing(7, end)
        ic.deleteSurroundingText(clip.length, 0)
        finish()
        assertEquals("before ", text)
        assertNotNull(replay())
        assertEquals("before $clip", text)
        assertEquals(7, start)
        assertEquals(7 + clip.length, end)
    }

    @Test fun composingMiddleCannotRecordAnIncompleteWord() {
        setText("before word after", 9)
        history.composingRegion(7, 11, 9)
        ic.setComposingRegion(7, 11)
        begin()
        replacing(7, 11, 1)
        ic.setComposingText("replacement", 1)
        finish()
        assertNull(replay())
    }

    @Test fun tappingIntoAWordKeepsHistoryUntilItIsEdited() {
        setText("before word", 11)
        commit("s")
        moveCursor(9)
        history.composingRegion(7, 12, 9)
        begin()
        finish()
        moveCursor(12)
        history.finishComposition()
        assertNotNull(replay())
        assertEquals("before word", text)
    }

    @Test fun typingInsideAResumedWordRecordsAfterTheCompositionFinishes() {
        setText("before word", 11)
        commit("s")
        moveCursor(9)
        history.composingRegion(7, 12, 9)
        begin()
        reloadCache()
        history.finishComposition()
        replacing(start, end)
        ic.commitText("x", 1)
        finish()
        assertEquals("before woxrds", text)
        assertNotNull(replay())
        assertEquals("before words", text)
        assertNotNull(replay())
        assertEquals("before word", text)
    }

    @Test fun failedEditorRequestDropsHistory() {
        setText("before ")
        commit("paste")
        ic.rejectSelection = true
        assertNull(replay())
        assertTrue(history.replayAttempted)
        ic.rejectSelection = false
        assertNull(replay())
        assertEquals("before paste", text)
    }

    @Test fun failedFinalSelectionReportsAnAttemptAfterTextChanged() {
        setText("")
        type("word")
        ic.rejectSelectionAfter = 2
        assertNull(replay())
        assertTrue(history.replayAttempted)
        assertEquals("", text)
        assertNull(replay(true))
    }

    @Test fun workerReloadDuringValidationCancelsReplayBeforeMutation() {
        setText("before ")
        commit("paste")
        ic.invalidateDuringRead = true
        assertNull(replay())
        assertFalse(history.replayAttempted)
        assertEquals("before paste", text)
        assertNull(replay())
    }

    @Test fun finishingMiddleWordCompositionAllowsANewEditChain() {
        setText("word", 2)
        history.composingRegion(0, 4, 2)
        history.finishComposition()
        ic.finishComposingText()
        Selection.setSelection(ic.editable, 4)
        commit("!")
        assertNotNull(replay())
        assertEquals("word", text)
    }

    @Test fun selectedDeletionPreservesOnlyItsInternalCollapseReload() {
        setText("before original after")
        Selection.setSelection(ic.editable, 7, 15)
        begin()
        history.selection(15, 15, 7, 15)
        ic.setSelection(15, 15)
        reloadCache()
        replacing(7, 15, 1)
        ic.deleteSurroundingText(8, 0)
        finish()
        assertNotNull(replay())
        assertEquals("before original after", text)
        assertEquals(7, start)
        assertEquals(15, end)
    }

    @Test fun boundedHistoryStopsWhenOldEntriesExpire() {
        setText("")
        repeat(90) { commit(".") }
        var count = 0
        while (replay() != null) count++
        assertEquals(64, count)
        assertEquals(".".repeat(26), text)
    }

    @Test fun supplementaryCharacterNeverSplitsASurrogatePair() {
        setText("prefix ")
        commit("\uD83D\uDE00")
        assertNotNull(replay())
        assertEquals("prefix ", text)
        assertNotNull(replay(true))
        assertEquals("prefix \uD83D\uDE00", text)
    }
}
