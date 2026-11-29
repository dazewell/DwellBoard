package helium314.keyboard.dwell.suggestions

import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListPopupWindow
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
): ListPopupWindow {
    val context = anchor.context
    val icon = (if (action.icon != 0) context.getDrawable(action.icon)
        else KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context))?.mutate()
    val labels = mutableListOf(context.getString(action.label))
    if (moreSuggestions != null) labels.add(context.getString(R.string.dwell_suggestion_more))
    val adapter = object : ArrayAdapter<String>(context, android.R.layout.simple_list_item_1, labels) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = super.getView(position, convertView, parent) as TextView
            val rowIcon = if (position == 0) icon else null
            rowIcon?.setTint(row.currentTextColor)
            row.setCompoundDrawablesRelativeWithIntrinsicBounds(rowIcon, null, null, null)
            row.compoundDrawablePadding = (8 * row.resources.displayMetrics.density).toInt()
            return row
        }
    }
    val popup = ListPopupWindow(context)
    popup.anchorView = anchor
    popup.isModal = true
    popup.inputMethodMode = ListPopupWindow.INPUT_METHOD_NOT_NEEDED
    popup.setAdapter(adapter)
    val measurementParent = android.widget.FrameLayout(context)
    val menuWidth = labels.indices.maxOf { position ->
        adapter.getView(position, null, measurementParent).run {
            measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            measuredWidth
        }
    }
    popup.setContentWidth(menuWidth.coerceAtMost(anchor.rootView.width))
    popup.setOnItemClickListener { _, _, position, _ ->
        popup.dismiss()
        if (position == 0) remove() else moreSuggestions?.invoke()
    }
    popup.show()
    return popup
}
