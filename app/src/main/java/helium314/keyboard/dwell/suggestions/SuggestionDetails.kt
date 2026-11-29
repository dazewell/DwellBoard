package helium314.keyboard.dwell.suggestions

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import kotlin.math.max
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.suggestions.SuggestedWordInfo

enum class SuggestionAction(val label: Int, val icon: Int = 0) {
    BLOCK(R.string.dwell_suggestion_block, R.drawable.dwell_ic_block_suggestion),
    LEARNED(R.string.dwell_suggestion_learned, R.drawable.ic_undo),
    PERSONAL(R.string.dwell_suggestion_personal),
    REMOVE(R.string.dwell_suggestion_remove);

    companion object {
        fun forEntries(canBlock: Boolean, learned: Boolean = false, personal: Boolean = false): SuggestionAction = when {
            canBlock -> BLOCK
            learned && !personal -> LEARNED
            personal && !learned -> PERSONAL
            else -> REMOVE
        }
    }
}

fun isTypedText(info: SuggestedWordInfo): Boolean =
    info.isKindOf(SuggestedWordInfo.KIND_TYPED) && info.sourceDict == Dictionary.DICTIONARY_USER_TYPED


internal class SuggestionActionRow(context: Context) : Button(context) {
    init {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        isAllCaps = false
        compoundDrawablePadding = (8 * resources.displayMetrics.density).toInt()
        // A start drawable stays at the edge while centred text moves away from it, so lay both out
        // from the start and centre them as one group in onDraw.
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        visibility = GONE
    }

    override fun onDraw(canvas: Canvas) {
        var textWidth = 0f
        val textLayout = layout
        if (textLayout != null) for (i in 0..<textLayout.lineCount) textWidth = max(textWidth, textLayout.getLineWidth(i))
        val icon = compoundDrawablesRelative[0]
        val content = textWidth + (icon?.let { it.intrinsicWidth + compoundDrawablePadding } ?: 0)
        val shift = max(0f, (width - paddingLeft - paddingRight - content) / 2)
        canvas.save()
        canvas.translate(if (layoutDirection == LAYOUT_DIRECTION_RTL) -shift else shift, 0f)
        super.onDraw(canvas)
        canvas.restore()
    }

    fun bind(action: SuggestionAction, activate: () -> Unit) {
        // The IME theme's button is borderless, so take text and press colours from the keyboard palette.
        val text = Settings.getValues().mColors.get(ColorType.KEY_TEXT)
        setTextColor(text)
        background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(text, 0x40)), null, ColorDrawable(Color.WHITE))
        setText(action.label)
        val icon = if (action.icon != 0) context.getDrawable(action.icon)
            else KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)
        icon?.mutate()?.setTint(currentTextColor)
        setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
        setOnClickListener { activate() }
        visibility = VISIBLE
    }

    /**
     * The panel colour is drawn by the suggestions view alone, so the row would float outside it.
     * Give the container the same background while the action shows, so both read as one panel.
     * Call after the panel is shown, when its keyboard (and so its background) has been set.
     */
    fun matchPanel(panel: View) {
        val container = parent as? View ?: return
        val source = panel.background ?: return
        container.background = source.constantState?.newDrawable(resources)?.mutate()
        // The base is white and the theme colours it with a filter that a copy does not carry
        // (Drawable.getColorFilter is often null), so tint it the way the panel itself is tinted.
        Settings.getValues().mColors.setBackground(container, ColorType.MORE_SUGGESTIONS_BACKGROUND)
        container.setPadding(0, 0, 0, 0) // a drawable's padding would shift the already measured popup
    }

    fun reset() {
        visibility = GONE
        setOnClickListener(null)
        (parent as? View)?.background = null
    }
}
