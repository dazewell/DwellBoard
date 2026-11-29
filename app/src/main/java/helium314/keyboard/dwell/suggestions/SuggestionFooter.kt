package helium314.keyboard.dwell.suggestions

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.core.text.BidiFormatter
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.keyboard.internal.KeyDrawParams
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.TypefaceUtils
import kotlin.math.min

/**
 * A full-width row at the bottom of the more-suggestions panel: an icon, a label and what a tap does.
 * The panel only lays it out and draws it; what the action means stays with whoever built it.
 */
class SuggestionFooter private constructor(
    val label: String,
    val icon: Drawable?,
    val iconGap: Int,
    val activate: () -> Unit,
) {
    /** Width the row needs with the panel's label paint: label, an icon as tall as the text, and key padding. */
    fun contentWidth(paint: Paint, padding: Float): Int {
        val iconSpace = if (icon == null) 0f else paint.textSize + iconGap
        return (TypefaceUtils.getStringWidth(label, paint) + iconSpace + padding).toInt()
    }

    companion object {
        fun of(context: Context, action: SuggestionAction, activate: () -> Unit): SuggestionFooter {
            val icon = if (action.icon != 0) ContextCompat.getDrawable(context, action.icon)?.mutate()
                else KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)
            val gap = (8 * context.resources.displayMetrics.density).toInt()
            return SuggestionFooter(context.getString(action.label), icon, gap, activate)
        }
    }
}

/**
 * The footer as a key of the more-suggestions keyboard, so it shares the panel, row height and pressed
 * background with the suggestions. It uses the suggestion key code so it stays enabled and accessibility
 * reads its label; MoreSuggestionsView handles it before anything could type that label.
 */
class SuggestionActionKey(
    val footer: SuggestionFooter, params: KeyboardParams, y: Int, width: Int, onlyRow: Boolean,
) : Key(
    footer.label, null, KeyCode.MULTIPLE_CODE_POINTS, footer.label, null, 0, BACKGROUND_TYPE_NORMAL,
    0, y, width, params.mDefaultAbsoluteRowHeight, params.mHorizontalGap, params.mVerticalGap
) {
    private val rtl = BidiFormatter.getInstance().isRtl(footer.label)

    init {
        markAsLeftEdge(params)
        markAsRightEdge(params)
        markAsBottomEdge(params)
        if (onlyRow) markAsTopEdge(params)
    }

    /**
     * Draws icon and label centred as one group, in key-local coordinates. The base key drawing shows an
     * icon only when there is no label, and its x-scale cannot leave room for an icon.
     */
    fun draw(canvas: Canvas, paint: Paint, params: KeyDrawParams, fontSizeMultiplier: Float) {
        val keyWidth = drawWidth
        val color = Settings.getValues().mColors.get(ColorType.POPUP_KEY_TEXT)
        paint.typeface = KeyboardTypeface.resolve(footer.label, selectTypeface(params))
        paint.textSize = selectTextSize(params) * fontSizeMultiplier
        paint.textAlign = Paint.Align.LEFT
        paint.color = color
        val icon = footer.icon
        val iconSize = paint.textSize.toInt()
        val iconSpace = if (icon == null) 0 else iconSize + footer.iconGap
        val labelWidth = TypefaceUtils.getStringWidth(footer.label, paint)
        if (labelWidth > 0) paint.textScaleX = min(1f, (keyWidth * MAX_LABEL_RATIO - iconSpace) / labelWidth).coerceAtLeast(MIN_X_SCALE)
        val scaledLabel = labelWidth * paint.textScaleX
        val start = (keyWidth - iconSpace - scaledLabel) / 2
        val baseline = height / 2f + TypefaceUtils.getReferenceCharHeight(paint) / 2f
        canvas.drawText(footer.label, if (rtl) start else start + iconSpace, baseline, paint)
        if (icon != null) {
            val left = (if (rtl) start + scaledLabel + footer.iconGap else start).toInt()
            val top = (height - iconSize) / 2
            icon.setBounds(left, top, left + iconSize, top + iconSize)
            icon.setTint(color)
            icon.draw(canvas)
        }
        paint.clearShadowLayer()
        paint.textScaleX = 1f
    }

    private companion object {
        const val MAX_LABEL_RATIO = 0.9f // as KeyboardView uses for its own label squeeze
        const val MIN_X_SCALE = 0.5f
    }
}
