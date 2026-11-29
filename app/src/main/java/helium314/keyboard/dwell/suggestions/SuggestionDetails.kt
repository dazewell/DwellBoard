package helium314.keyboard.dwell.suggestions

import android.os.Build
import android.widget.PopupMenu
import android.widget.TextView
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


internal fun showSuggestionMenu(
    anchor: TextView,
    action: SuggestionAction,
    moreSuggestions: (() -> Unit)?,
    remove: () -> Unit,
): PopupMenu {
    val context = anchor.context
    val popup = PopupMenu(context, anchor)
    val icon = if (action.icon != 0) context.getDrawable(action.icon)
        else KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)
    popup.menu.add(action.label).setIcon(icon).setOnMenuItemClickListener {
        remove()
        true
    }
    if (moreSuggestions != null) {
        popup.menu.add(R.string.dwell_suggestion_more).setOnMenuItemClickListener {
            moreSuggestions()
            true
        }
    }
    if (Build.VERSION.SDK_INT >= 29) popup.setForceShowIcon(true)
    popup.show()
    return popup
}
