// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.TextView
import helium314.keyboard.latin.InputStyle
import helium314.keyboard.latin.suggestions.SuggestedWordInfo
import helium314.keyboard.latin.suggestions.SuggestedWords
import kotlin.math.abs
import kotlin.math.max

/** Owns only deliberate rightward swipes; ordinary strip touches keep their existing dispatcher. Main thread only. */
class TypedWordSwipe(context: Context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val threshold = max(32 * context.resources.displayMetrics.density, 2 * slop)
    private val hitRect = Rect()
    private var candidate: SuggestedWordInfo? = null
    private var candidateView: TextView? = null
    private var suggestionsAtDown: SuggestedWords? = null
    private var sessionAtDown = 0
    private var downX = 0f
    private var downY = 0f
    private var furthestX = 0f
    private var ownsStream = false

    // True while the touch can still become a keep. The strip's slide-up for more suggestions fires after 10 dp,
    // before the keep threshold, so it waits while this holds.
    val isTracking get() = candidate != null

    // Redrawing the strip invalidates its word, but must not return an already-cancelled stream to a click listener.
    fun invalidate() { candidate = null; candidateView = null; suggestionsAtDown = null }

    fun dispatch(
        root: ViewGroup,
        event: MotionEvent,
        wordViews: List<TextView>,
        suggestions: SuggestedWords,
        enabled: Boolean,
        keepOnce: (SuggestedWordInfo) -> Unit,
        ordinaryDispatch: (MotionEvent) -> Boolean
    ): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            invalidate()
            ownsStream = false
            downX = event.x
            downY = event.y
            furthestX = 0f
            val typed = suggestions.typedWordInfo
            if (enabled && root.isAttachedToWindow && root.isShown
                && (suggestions.inputStyle == InputStyle.TYPING || suggestions.inputStyle == InputStyle.RECORRECTION)
                && typed != null && typed.isKindOf(SuggestedWordInfo.KIND_TYPED)
                && typed.word.isNotEmpty() && typed.wordToReplace == null) {
                for (view in wordViews) {
                    val index = view.tag as? Int ?: continue
                    if (!view.isShown || index !in 0 until suggestions.size) continue
                    val info = suggestions.getInfo(index)
                    // Known spellings can be displayed using their dictionary entry while the original typed entry is hidden.
                    if (info.word != typed.word || info.wordToReplace != null
                        || (info.kind != SuggestedWordInfo.KIND_TYPED && info.kind != SuggestedWordInfo.KIND_CORRECTION
                            && info.kind != SuggestedWordInfo.KIND_WHITELIST)) continue
                    view.getDrawingRect(hitRect)
                    root.offsetDescendantRectToMyCoords(view, hitRect)
                    if (!hitRect.contains(downX.toInt(), downY.toInt())) continue
                    candidate = typed
                    candidateView = view
                    suggestionsAtDown = suggestions
                    sessionAtDown = WordPopup.session
                    break
                }
            }
            return ordinaryDispatch(event)
        }

        if (!enabled || !root.isAttachedToWindow || !root.isShown || candidateView?.isShown != true
            || suggestionsAtDown !== suggestions || sessionAtDown != WordPopup.session
            || event.pointerCount != 1 || action == MotionEvent.ACTION_POINTER_DOWN
            || action == MotionEvent.ACTION_CANCEL) invalidate()

        if (candidate != null && (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)) {
            val dx = event.x - downX
            val dy = abs(event.y - downY)
            if (ownsStream) {
                if (dx < furthestX - slop || dx < threshold || dx < 2 * dy) invalidate()
                furthestX = max(furthestX, dx)
            } else if (event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()
                || dx < -slop || (dy > slop && 2 * dy > dx)) {
                // Leaving the cone a keep accepts hands the touch back, so steeper swipes reach the vertical gestures.
                invalidate()
            } else if (dx >= threshold && dx >= 2 * dy) {
                ownsStream = true
                furthestX = dx
                val cancel = MotionEvent.obtain(event)
                cancel.action = MotionEvent.ACTION_CANCEL
                try { ordinaryDispatch(cancel) } finally { cancel.recycle() }
            }
        }

        if (!ownsStream) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) invalidate()
            return ordinaryDispatch(event)
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            val word = candidate
            invalidate()
            ownsStream = false
            if (action == MotionEvent.ACTION_UP && word != null) keepOnce(word)
        }
        return true
    }
}
