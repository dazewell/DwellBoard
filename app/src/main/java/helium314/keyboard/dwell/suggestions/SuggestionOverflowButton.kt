package helium314.keyboard.dwell.suggestions

import android.content.Context
import android.content.res.ColorStateList
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.dpToPx

internal class SuggestionOverflowButton(context: Context, openSuggestions: () -> Unit) :
    ImageButton(context) {
    init {
        setImageResource(R.drawable.ic_dwell_more_horizontal)
        contentDescription = context.getString(R.string.dwell_more_suggestions)
        scaleType = ImageView.ScaleType.CENTER
        setPadding(0, 0, 0, 0)
        layoutParams = LinearLayout.LayoutParams(44.dpToPx(resources), LinearLayout.LayoutParams.MATCH_PARENT)
        val colors = Settings.getValues().mColors
        imageTintList = ColorStateList.valueOf(colors.get(ColorType.KEY_TEXT))
        colors.setBackground(this, ColorType.STRIP_BACKGROUND)
        setOnClickListener { openSuggestions() }
    }
}
