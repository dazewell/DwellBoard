// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.clipboard

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.databinding.ClipboardSuggestionBinding
import helium314.keyboard.latin.settings.Settings

/**
 * The link chip beside the clipboard suggestion in the strip. The link is offered, never stored as a clip.
 */
object ClipLinkChip {
    /**
     * Returns [clipChip] untouched when the clip holds no link besides other text, otherwise a row of
     * [clipChip] and a link chip that calls [onPick]. [isSensitive] is only evaluated once a link is found.
     */
    fun wrap(clipChip: View, content: CharSequence, isSensitive: () -> Boolean, onPick: (String, View) -> Unit): View {
        val values = Settings.getValues()
        if (!values.mClipLinks) return clipChip
        val url = ClipUrls.linksIn(content, 1).firstOrNull() ?: return clipChip
        if (isSensitive()) return clipChip

        val context = clipChip.context
        val colors = values.mColors
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        // both chips ellipsize, so a wrap_content first chip would leave the second no room
        row.addView(clipChip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 3f))

        val link = ClipboardSuggestionBinding.inflate(LayoutInflater.from(context), row, false)
        link.clipboardSuggestionClose.visibility = View.GONE
        val textView = link.clipboardSuggestionText
        KeyboardTypeface.applyToTextView(textView)
        textView.text = ClipUrls.display(url)
        textView.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        textView.contentDescription = context.getString(R.string.dwell_clip_links_paste, textView.text)
        // mutate, as the colour filter would otherwise also tint the shared drawable elsewhere
        val icon = ContextCompat.getDrawable(context, R.drawable.ic_link)?.mutate()
        icon?.setBounds(0, 0, textView.lineHeight, textView.lineHeight)
        textView.setCompoundDrawablesRelative(icon, null, null, null)
        textView.setTextColor(colors.get(ColorType.KEY_TEXT))
        icon?.let { colors.setColor(it, ColorType.CLIPBOARD_SUGGESTION_ICON) }
        colors.setBackground(link.root, ColorType.CLIPBOARD_SUGGESTION_BACKGROUND)
        // hides its own row: after a rebuild the manager's field may no longer point at it
        textView.setOnClickListener { onPick(url, it); row.visibility = View.GONE }

        val gap = (4 * context.resources.displayMetrics.density).toInt()
        row.addView(link.root, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2f).apply { marginStart = gap })
        return row
    }
}
