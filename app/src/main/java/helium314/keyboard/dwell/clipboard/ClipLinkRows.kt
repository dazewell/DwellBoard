// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.clipboard

import android.annotation.SuppressLint
import android.text.TextUtils
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.ClipboardHistoryEntry
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings

/**
 * Link lines drawn inside a clipboard history item, under the clip they were found in. They are derived
 * from the clip text at bind time, so they follow the clip when it is pinned, moved, hidden or deleted,
 * and the list positions stay plain history indexes.
 */
object ClipLinkRows {
    private const val MAX_LINKS = 3
    private const val CONTAINER_TAG = "dwell_clip_links"

    /** Shows the links of [entry] below [contentText], or hides them. Must run on every bind, as item views are recycled. */
    @SuppressLint("ClickableViewAccessibility")
    fun bind(contentText: TextView, entry: ClipboardHistoryEntry, onDown: () -> Unit, onPick: ((String) -> Unit)?) {
        val parent = contentText.parent as? ViewGroup ?: return
        var container = parent.findViewWithTag<LinearLayout>(CONTAINER_TAG)
        val links = if (entry.filename != null || onPick == null || !Settings.getValues().mClipLinks) emptyList()
            else ClipUrls.linksIn(entry.text, MAX_LINKS)
        if (links.isEmpty()) {
            container?.visibility = View.GONE
            return
        }
        val context = contentText.context
        val item = parent.parent as? View // the item view, which holds the pin long-press
        if (container == null) {
            container = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                tag = CONTAINER_TAG
            }
            parent.addView(container, parent.indexOfChild(contentText) + 1,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        container.visibility = View.VISIBLE
        while (container.childCount > links.size) container.removeViewAt(container.childCount - 1)
        val pad = (4 * context.resources.displayMetrics.density).toInt()
        links.forEachIndexed { i, url ->
            val line = container.getChildAt(i) as? TextView ?: TextView(context).apply {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.MIDDLE
                isHapticFeedbackEnabled = false
                isSoundEffectsEnabled = false
                compoundDrawablePadding = pad
                setPadding(0, pad, 0, 0)
                container.addView(this)
            }
            line.typeface = contentText.typeface
            line.setTextColor(contentText.currentTextColor)
            line.setTextSize(TypedValue.COMPLEX_UNIT_PX, contentText.textSize * 0.9f)
            line.text = ClipUrls.display(url)
            line.contentDescription = context.getString(R.string.dwell_clip_links_paste, line.text)
            val icon = ContextCompat.getDrawable(context, R.drawable.ic_link)?.mutate()
            val size = line.lineHeight
            icon?.setBounds(0, 0, size, size)
            icon?.let { Settings.getValues().mColors.setColor(it, ColorType.CLIPBOARD_PIN) }
            line.setCompoundDrawablesRelative(icon, null, null, null)
            // a clickable child takes the touch from the item, so press feedback is sent from here
            line.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) onDown()
                false
            }
            line.setOnClickListener { onPick?.invoke(url) }
            // without this a long press on the line would end as a click and paste; it pins the clip like the rest of the item
            line.setOnLongClickListener { item?.performLongClick() ?: false }
        }
    }

    /** Pastes [url] the way tapping a history entry pastes its text. */
    fun paste(listener: KeyboardActionListener, url: String) {
        listener.onTextInput(url)
        listener.onReleaseKey(KeyCode.NOT_SPECIFIED, false)
        if (Settings.getValues().mAlphaAfterClipHistoryEntry)
            listener.onCodeInput(KeyCode.ALPHA, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
    }
}
