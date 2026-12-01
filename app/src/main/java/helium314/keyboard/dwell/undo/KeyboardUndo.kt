// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.undo

import android.text.TextUtils
import android.os.Looper
import android.view.KeyEvent
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bounded, UI-thread-only history. Ordinary typing reads only the connection's existing cache.
 *
 * Cursor movement keeps the history: entries hold absolute positions, and every keyboard edit is
 * either recorded or clears the stacks, so undoing the newest entry always restores the text the
 * next one describes. Replay checks the entry's whole captured text wherever the cursor now is,
 * which catches changes the app made on its own.
 */
class KeyboardUndo {
    data class Snapshot(val origin: Int, val text: String, val start: Int, val end: Int) {
        val prefix: String get() = text.substring(0, start - origin)
    }

    private data class Edit(val before: Snapshot, val after: Snapshot, val changeStart: Int,
                            val typing: Boolean) {
        val bytes: Int get() = (before.text.length + after.text.length) * 2
    }

    private enum class Check { MATCH, MISMATCH, UNKNOWN }

    private val undo = ArrayDeque<Edit>()
    private val redo = ArrayDeque<Edit>()
    private var before: Snapshot? = null
    private var enabled = false
    private var suppressed = false
    private var unsafeComposition = false
    private var touched = Int.MAX_VALUE
    private var typing = false
    private var bytes = 0
    private var preserveReload = false
    private var inBatch = false
    // Set when this batch's cache can no longer be trusted for a fresh capture.
    private var tainted = false
    // Typing may extend the newest entry only if the cursor never left it; positions alone can't show an app edit before it.
    private var mergeable = false
    private val invalidatedByReader = AtomicBoolean()
    var replayAttempted = false
        private set

    fun reset() {
        invalidate()
        invalidatedByReader.set(false)
        unsafeComposition = false
        enabled = false
    }

    fun invalidate() {
        undo.clear()
        redo.clear()
        before = null
        bytes = 0
        preserveReload = false
        mergeable = false
        if (inBatch) tainted = true
    }

    fun begin(ic: InputConnection?, committed: CharSequence, composing: CharSequence,
              start: Int, end: Int, allowed: Boolean) {
        consumeReaderInvalidation()
        enabled = allowed
        suppressed = false
        touched = Int.MAX_VALUE
        typing = false
        inBatch = true
        tainted = false
        if (!enabled) {
            invalidate()
            return
        }
        // A failed capture is not an edit; replacing() retries or clears if this batch edits.
        before = capture(ic, committed, composing, start, end, start)
        consumeReaderInvalidation()
    }

    fun end(ic: InputConnection?, committed: CharSequence, composing: CharSequence,
            start: Int, end: Int) {
        consumeReaderInvalidation()
        val initial = before
        val minTouched = touched
        val isTyping = typing
        before = null
        touched = Int.MAX_VALUE
        typing = false
        preserveReload = false
        inBatch = false
        tainted = false
        if (!enabled || suppressed || minTouched == Int.MAX_VALUE || initial == null) return
        val final = capture(ic, committed, composing, start, end, minTouched)
        if (consumeReaderInvalidation()) return
        if (final == null) invalidate() else record(initial, final, minTouched, isTyping)
    }

    /** Called before every edit. Every changed range must be fully captured, including text removed earlier in this batch. */
    fun replacing(ic: InputConnection?, committed: CharSequence, composing: CharSequence,
                  selStart: Int, selEnd: Int, start: Int, end: Int, newCursor: Int) {
        if (!enabled || suppressed) return
        if (before == null && touched == Int.MAX_VALUE && inBatch && !tainted) {
            // The batch moved the cursor or began without a usable capture; the cache is current here.
            before = capture(ic, committed, composing, selStart, selEnd, selStart)
            if (consumeReaderInvalidation()) return
        }
        val initial = before
        if (initial == null || start < initial.origin || end < start || newCursor != 1
            || unsafeComposition) {
            invalidate()
            return
        }
        touched = minOf(touched, start)
    }

    /** Cursor or selection moved without changing text. */
    private fun moved() {
        mergeable = false
        if (!inBatch) return
        if (touched != Int.MAX_VALUE) invalidate()
        before = null
    }

    fun keyEvent(keyCode: Int) {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END,
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN -> {
                moved()
                // Key events never update the cache, so nothing later in this batch may capture from it.
                if (inBatch) tainted = true
            }
            else -> invalidate()
        }
    }

    fun composingRegion(start: Int, end: Int, cursor: Int) {
        // The cache omits the composition after the cursor; only an edit made in this state clears history.
        unsafeComposition = end != cursor || start > end
    }

    fun finishComposition() { unsafeComposition = false }

    fun selection(start: Int, end: Int, oldStart: Int, oldEnd: Int) {
        val initial = before
        // Selected deletion first collapses to its end, then deletes backwards in the same batch.
        preserveReload = enabled && !suppressed && initial != null && oldStart < oldEnd
            && start == end && end == oldEnd && initial.start == oldStart && initial.end == oldEnd
            && touched == Int.MAX_VALUE
        if (!preserveReload) moved()
    }

    fun reload() {
        // Suggestion workers can refresh the shared text cache. They must never mutate the stacks.
        if (Looper.myLooper() != Looper.getMainLooper()) {
            invalidatedByReader.set(true)
            return
        }
        if (preserveReload) preserveReload = false else moved()
    }

    private fun consumeReaderInvalidation(): Boolean {
        if (!invalidatedByReader.getAndSet(false)) return false
        invalidate()
        return true
    }

    fun composing(old: CharSequence, text: CharSequence) {
        if (!enabled || suppressed) return
        val added = text.length - old.length
        typing = added in 1..2 && TextUtils.regionMatches(text, 0, old, 0, old.length)
            && Character.codePointCount(text, old.length, text.length) == 1
            && Character.isLetterOrDigit(Character.codePointAt(text, old.length))
    }

    fun beforeCommit(ic: InputConnection?, committed: CharSequence, composing: CharSequence,
                     text: CharSequence, start: Int, end: Int) {
        if (!enabled || suppressed || composing.isEmpty() || TextUtils.equals(composing, text)) return
        val initial = before ?: return
        // A substitution is separate from any earlier typing in the same editor batch.
        val reach = if (touched == Int.MAX_VALUE) start else touched
        val current = capture(ic, committed, composing, start, end, reach) ?: run { invalidate(); return }
        if (consumeReaderInvalidation()) return
        if (touched != Int.MAX_VALUE) record(initial, current, touched, typing)
        before = current
        touched = Int.MAX_VALUE
        typing = false
    }

    /** No native fallback: local replacements also enter the app's native history. */
    fun replay(ic: InputConnection?, isRedo: Boolean): Snapshot? {
        replayAttempted = false
        consumeReaderInvalidation()
        suppressed = true
        before = null
        touched = Int.MAX_VALUE
        // The entry now on top may have been recorded before an app edit; typing after replay starts a new one.
        mergeable = false
        if (!enabled || ic == null) return null
        val source = if (isRedo) redo else undo
        val destination = if (isRedo) undo else redo
        val edit = source.peekLast() ?: return null
        val expected = if (isRedo) edit.before else edit.after
        val target = if (isRedo) edit.after else edit.before
        val check = check(ic, expected)
        if (consumeReaderInvalidation()) return null
        if (check == Check.UNKNOWN) return null
        if (check == Check.MISMATCH) {
            invalidate()
            return null
        }
        // Selection and replacement are queued in order; no read assumes they have landed yet.
        replayAttempted = true
        if (!ic.finishComposingText()
            || !ic.setSelection(edit.changeStart, expected.end)
            || !ic.commitText(target.text.substring(edit.changeStart - target.origin), 1)
            || !ic.setSelection(target.start, target.end)) {
            invalidate()
            return null
        }
        if (consumeReaderInvalidation()) return null
        source.removeLast()
        destination.addLast(edit)
        unsafeComposition = false
        return target
    }

    /** Compares the editor text over the snapshot's range, read relative to wherever the cursor is now. */
    private fun check(ic: InputConnection, expected: Snapshot): Check {
        val request = ExtractedTextRequest().apply { hintMaxChars = 1; hintMaxLines = 1 }
        val extracted = ic.getExtractedText(request, 0) ?: return Check.UNKNOWN
        val selStart = extracted.startOffset.toLong() + extracted.selectionStart
        val selEnd = extracted.startOffset.toLong() + extracted.selectionEnd
        if (selStart < 0 || selEnd < selStart) return Check.UNKNOWN
        // Too little text to tell a shifted position from the recorded one; only the recorded cursor locates it.
        if (expected.origin > 0 && expected.text.length < CONTEXT_CHARS
            && (selStart != expected.start.toLong() || selEnd != expected.end.toLong())) return Check.UNKNOWN
        val from = minOf(expected.origin.toLong(), selStart)
        val to = maxOf(expected.end.toLong(), selEnd)
        // Far from the cursor, Undo waits instead of reading a large part of the document.
        if (to - from > MAX_READ) return Check.UNKNOWN
        val window = StringBuilder((to - from).toInt())
        // A short read may be an editor cap rather than changed text, so it never clears history.
        if (selStart > from && !window.appendExactly(ic.getTextBeforeCursor((selStart - from).toInt(), 0),
                (selStart - from).toInt())) return Check.UNKNOWN
        if (selEnd > selStart && !window.appendExactly(ic.getSelectedText(0), (selEnd - selStart).toInt()))
            return Check.UNKNOWN
        if (to > selEnd && !window.appendExactly(ic.getTextAfterCursor((to - selEnd).toInt(), 0),
                (to - selEnd).toInt())) return Check.UNKNOWN
        val offset = (expected.origin - from).toInt()
        return if (TextUtils.regionMatches(window, offset, expected.text, 0, expected.text.length)) Check.MATCH
        else Check.MISMATCH
    }

    private fun StringBuilder.appendExactly(text: CharSequence?, length: Int): Boolean {
        if (text == null || text.length != length) return false
        append(text)
        return true
    }

    /** [reach] is the earliest position the snapshot must cover; edits larger than the usual context still fit. */
    private fun capture(ic: InputConnection?, committed: CharSequence, composing: CharSequence,
                        start: Int, end: Int, reach: Int): Snapshot? {
        if (ic == null || start < 0 || end < start || unsafeComposition) return null
        val selectedLength = end - start
        if (selectedLength > MAX_EDIT_CHARS) return null
        val needed = maxOf(0, start - reach)
        val available = committed.length + composing.length
        if (needed > MAX_EDIT_CHARS || needed > available) return null
        val prefixLength = minOf(available, maxOf(CONTEXT_CHARS, needed))
        if (prefixLength > start) return null
        val selected = if (selectedLength == 0) "" else ic.getSelectedText(0)?.toString() ?: return null
        if (selected.length != selectedLength) return null
        val composingLength = minOf(composing.length, prefixLength)
        val committedLength = prefixLength - composingLength
        val text = buildString(prefixLength + selectedLength) {
            append(committed, committed.length - committedLength, committed.length)
            append(composing, composing.length - composingLength, composing.length)
            append(selected)
        }
        return Snapshot(start - prefixLength, text, start, end)
    }

    private fun record(initial: Snapshot, recorded: Snapshot, minTouched: Int, isTyping: Boolean) {
        val final = withContext(initial, recorded, minTouched)
        val origin = maxOf(initial.origin, final.origin)
        if (minTouched < origin || origin > initial.end || origin > final.end) {
            invalidate()
            return
        }
        var position = origin
        while (position < minOf(initial.end, final.end)
            && initial.text[position - initial.origin] == final.text[position - final.origin]) position++
        if (position == initial.end && position == final.end) return
        // Keep surrogate pairs intact even when the common prefix ends inside one.
        if (position > origin && position < initial.end
            && Character.isLowSurrogate(initial.text[position - initial.origin])) position--
        if (position > origin && position < final.end
            && Character.isLowSurrogate(final.text[position - final.origin])) position--
        val previous = undo.peekLast()
        var edit = Edit(initial, final, position, isTyping)
        if (isTyping && mergeable && previous?.typing == true && initial.start == initial.end
            && previous.after.end == initial.start && position == initial.start
            && previous.changeStart >= maxOf(previous.before.origin, final.origin)) {
            undo.removeLast()
            bytes -= previous.bytes
            edit = Edit(previous.before, final, previous.changeStart, true)
        }
        for (discarded in redo) bytes -= discarded.bytes
        redo.clear()
        undo.addLast(edit)
        mergeable = edit.typing
        bytes += edit.bytes
        while (undo.size > MAX_ENTRIES || bytes > MAX_BYTES) bytes -= undo.removeFirst().bytes
    }

    /**
     * A large deletion can empty the cache, leaving the final snapshot no text to be checked against.
     * Nothing in the batch changed text before [minTouched], so the initial snapshot's text there still holds.
     */
    private fun withContext(initial: Snapshot, final: Snapshot, minTouched: Int): Snapshot {
        val from = maxOf(initial.origin, minOf(final.origin, minTouched - CONTEXT_CHARS))
        if (from >= final.origin || final.origin > minTouched || final.origin > initial.end) return final
        val context = initial.text.substring(from - initial.origin, final.origin - initial.origin)
        return Snapshot(from, context + final.text, final.start, final.end)
    }

    companion object {
        private const val CONTEXT_CHARS = 1024
        // A paste, cut or selected replacement up to this size stays undoable; one such edit fits MAX_BYTES.
        private const val MAX_EDIT_CHARS = 8192
        private const val MAX_READ = 32 * 1024
        private const val MAX_ENTRIES = 64
        private const val MAX_BYTES = 64 * 1024
    }
}
