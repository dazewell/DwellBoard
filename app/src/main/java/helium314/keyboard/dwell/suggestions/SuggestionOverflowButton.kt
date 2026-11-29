package helium314.keyboard.dwell.suggestions

import android.content.Context
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.dpToPx

internal class SuggestionOverflowButton(context: Context, openSuggestions: () -> Unit) :
    Button(context, null, R.attr.suggestionWordStyle) {
    init {
        text = "..."
        contentDescription = context.getString(R.string.dwell_more_suggestions)
        gravity = Gravity.CENTER
        setPadding(0, 0, 0, 0)
        layoutParams = LinearLayout.LayoutParams(44.dpToPx(resources), LinearLayout.LayoutParams.MATCH_PARENT)
        val colors = Settings.getValues().mColors
        setTextColor(colors.get(ColorType.KEY_TEXT))
        colors.setBackground(this, ColorType.STRIP_BACKGROUND)
        setOnClickListener { openSuggestions() }
    }
}
