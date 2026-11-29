package helium314.keyboard.dwell.suggestions

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.TextView
import helium314.keyboard.accessibility.AccessibilityUtils
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.R
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.suggestions.SuggestedWordInfo

enum class SuggestionAction(val label: Int, val icon: Int = 0) {
    BLOCK(R.string.dwell_suggestion_block, R.drawable.dwell_ic_block_suggestion),
    LEARNED(R.string.dwell_suggestion_learned, R.drawable.ic_undo),
    PERSONAL(R.string.dwell_suggestion_personal),
    REMOVE(R.string.dwell_suggestion_remove),
    UNCONFIRMED(R.string.dwell_suggestion_remove);

    companion object {
        fun forEntries(canBlock: Boolean, learned: Boolean = false, personal: Boolean = false): SuggestionAction = when {
            canBlock -> BLOCK
            learned && !personal -> LEARNED
            personal && !learned -> PERSONAL
            learned && personal -> REMOVE
            else -> UNCONFIRMED
        }
    }
}

internal fun isTypedText(info: SuggestedWordInfo): Boolean =
    info.isKindOf(SuggestedWordInfo.KIND_TYPED) && info.sourceDict == Dictionary.DICTIONARY_USER_TYPED

internal class SuggestionDetailsView(context: Context) :
    TextView(context, null, R.attr.suggestionWordStyle) {
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private var typedTextMarked = false

    fun markTypedText() {
        typedTextMarked = true
        contentDescription = context.getString(R.string.dwell_suggestion_description, contentDescription, context.getString(R.string.dwell_suggestion_typed))
        invalidate()
    }

    fun clearTypedTextMarker() {
        if (!typedTextMarked) return
        typedTextMarked = false
        invalidate()
    }

    fun explain(label: Int) {
        val explanation = context.getString(label)
        contentDescription = context.getString(R.string.dwell_suggestion_description, text, explanation)
        KeyboardSwitcher.getInstance().showSuggestionActionHint(explanation)
        val accessibility = AccessibilityUtils.instance
        if (accessibility.isTouchExplorationEnabled) accessibility.announceForAccessibility(this, explanation)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!typedTextMarked) return
        markerPaint.color = currentTextColor
        val center = width / 2f
        val y = (baseline + 2 * density).coerceAtMost(height - density)
        canvas.drawCircle(center - 3 * density, y, density, markerPaint)
        canvas.drawCircle(center, y, density, markerPaint)
        canvas.drawCircle(center + 3 * density, y, density, markerPaint)
    }
}
