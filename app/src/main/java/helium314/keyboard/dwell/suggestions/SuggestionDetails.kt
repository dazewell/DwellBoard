package helium314.keyboard.dwell.suggestions

import android.content.Context
import android.widget.Button
import android.widget.LinearLayout
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.latin.R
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
        visibility = GONE
    }

    fun bind(action: SuggestionAction, activate: () -> Unit) {
        setText(action.label)
        val icon = if (action.icon != 0) context.getDrawable(action.icon)
            else KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)
        icon?.mutate()?.setTint(currentTextColor)
        setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
        setOnClickListener { activate() }
        visibility = VISIBLE
    }

    fun reset() {
        visibility = GONE
        setOnClickListener(null)
    }
}
