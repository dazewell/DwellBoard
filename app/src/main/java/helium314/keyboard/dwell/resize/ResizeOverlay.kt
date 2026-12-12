// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.resize

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isInvisible
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.MainKeyboardView
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.latin.utils.prefs
import kotlin.math.roundToInt

/** Covers suggestion strip and keyboard ([keyboardFrame]) with a frame around the keys whose edges can be dragged. */
@SuppressLint("ViewConstructor")
internal class ResizeOverlay(
    themeContext: Context,
    private val keyboardFrame: View,
    private val keyboardView: MainKeyboardView
) : FrameLayout(themeContext) {
    private val folded = FoldableUtils.isFolded

    private val density = resources.displayMetrics.density
    private val reach = 48 * density

    private val covered = Rect()
    private val keys = RectF()
    /** like [keys], but the edges are moved inwards to where they can be dragged without starting a system gesture */
    private val grips = RectF()

    private val accent = ColorUtils.setAlphaComponent(Settings.getValues().mColors.get(ColorType.GESTURE_TRAIL), 255)
    private val onAccent = if (ColorUtils.calculateLuminance(accent) > 0.4) Color.BLACK else Color.WHITE
    private val scrimPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(Settings.getValues().mColors.get(ColorType.MAIN_BACKGROUND), 150)
    }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }

    private val buttons = LinearLayout(themeContext).apply {
        gravity = Gravity.CENTER
        addView(createButton(R.string.dwell_resize_reset) { reset() })
        // posted, because this removes the view that is still handling the click
        addView(createButton(R.string.dwell_resize_done) { post { if (isAttachedToWindow) ResizeMode.close() } })
    }
    private val valueLabel = createLabel().apply { isInvisible = true }

    private val frameListener = OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updatePositions() }

    // current drag, edge is null when there is none
    private var edge: ResizeMath.Edge? = null
    private var startX = 0f
    private var startY = 0f
    private var startKey = ""
    private var startScale = 0f
    private var basePx = 0f

    init {
        setWillNotDraw(false)
        addView(buttons, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(LinearLayout(themeContext).apply {
            gravity = Gravity.CENTER
            addView(valueLabel)
        }, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        keyboardFrame.addOnLayoutChangeListener(frameListener)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        keyboardFrame.removeOnLayoutChangeListener(frameListener)
        edge = null
        ResizeMode.onDetached(this)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        updatePositions()
    }

    private fun updatePositions() {
        val sv = Settings.getValues()
        covered.set(keyboardFrame.left, keyboardFrame.top, keyboardFrame.right, keyboardFrame.bottom)
        val view = Rect(0, 0, keyboardView.width, keyboardView.height)
        (keyboardFrame.parent as? ViewGroup)?.offsetDescendantRectToMyCoords(keyboardView, view)
        val side = ResizeValue.SIDE_PADDING.run { basePx(context, sv) * current(sv) }
        val bottom = ResizeValue.BOTTOM_PADDING.run { basePx(context, sv) * current(sv) }
        // the view's own padding is the space it leaves for system bars
        keys.set(
            view.left + keyboardView.paddingLeft + side,
            (view.top + keyboardView.paddingTop).toFloat(),
            view.right - keyboardView.paddingRight - side,
            view.bottom - keyboardView.paddingBottom - bottom
        )

        updateGrips()

        for (i in 0 until childCount) getChildAt(i).let {
            it.translationX = grips.centerX() - width / 2f
            it.translationY = grips.centerY() - it.height / 2f
        }
        // also allow dragging right from the side of the screen instead of going back; Android limits it to 200 dp per side
        val exclusionTop = (grips.centerY() - 100 * density).roundToInt()
        val exclusionBottom = (grips.centerY() + 100 * density).roundToInt()
        ViewCompat.setSystemGestureExclusionRects(this, listOf(
            Rect(covered.left, exclusionTop, covered.left + reach.toInt(), exclusionBottom),
            Rect(covered.right - reach.toInt(), exclusionTop, covered.right, exclusionBottom)
        ))
        invalidate()
    }

    // The home swipe at the bottom can't be turned off by apps, and overlaps the space bar row.
    private fun updateGrips() {
        val insets = ViewCompat.getRootWindowInsets(this)
        val home = insets?.getInsets(WindowInsetsCompat.Type.mandatorySystemGestures())?.bottom ?: 0
        val back = insets?.getInsets(WindowInsetsCompat.Type.systemGestures())
        // the usual sizes as minimum, in case the system doesn't report them to a keyboard window
        val clearBottom = home.toFloat().coerceAtLeast(32 * density) + 40 * density
        val clearLeft = (back?.left ?: 0).toFloat().coerceAtLeast(30 * density) + 20 * density
        val clearRight = (back?.right ?: 0).toFloat().coerceAtLeast(30 * density) + 20 * density
        val location = IntArray(2)
        getLocationInWindow(location)
        val x = location[0]
        val y = location[1]
        grips.set(
            ResizeMath.gripPosition(keys.left, clearLeft - x, keys.centerX()),
            keys.top,
            ResizeMath.gripPosition(keys.right, rootView.width - clearRight - x, keys.centerX()),
            ResizeMath.gripPosition(keys.bottom, rootView.height - clearBottom - y, keys.centerY())
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(covered, scrimPaint)
        val inset = 2 * density
        val left = keys.left + inset
        val top = keys.top + inset
        val right = keys.right - inset
        val bottom = keys.bottom - inset
        canvas.drawRoundRect(left, top, right, bottom, 8 * density, 8 * density, framePaint)
        val middleX = grips.centerX()
        val middleY = grips.centerY()
        // lines show which edge a grip away from its edge belongs to
        canvas.drawLine(middleX, bottom, middleX, grips.bottom.coerceAtMost(bottom), framePaint)
        canvas.drawLine(left, middleY, grips.left.coerceAtLeast(left), middleY, framePaint)
        canvas.drawLine(right, middleY, grips.right.coerceAtMost(right), middleY, framePaint)
        drawHandle(canvas, middleX, top, true)
        drawHandle(canvas, middleX, grips.bottom.coerceAtMost(bottom), true)
        drawHandle(canvas, grips.left.coerceAtLeast(left), middleY, false)
        drawHandle(canvas, grips.right.coerceAtMost(right), middleY, false)
    }

    private fun drawHandle(canvas: Canvas, x: Float, y: Float, horizontal: Boolean) {
        // kept inside the covered area, where a handle on the screen edge would otherwise be cut in half
        val thickness = 4 * density
        val length = (if (horizontal) keys.width() else keys.height()).div(6).coerceAtMost(24 * density)
        val halfWidth = if (horizontal) length else thickness
        val halfHeight = if (horizontal) thickness else length
        val cx = x.coerceIn(covered.left + halfWidth, (covered.right - halfWidth).coerceAtLeast(covered.left + halfWidth))
        val cy = y.coerceIn(covered.top + halfHeight, (covered.bottom - halfHeight).coerceAtLeast(covered.top + halfHeight))
        canvas.drawRoundRect(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight, thickness, thickness, handlePaint)
    }

    @SuppressLint("ClickableViewAccessibility") // the sliders in settings do the same without dragging
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.y < covered.top) return false
                startDrag(event)
            }
            MotionEvent.ACTION_MOVE -> drag(event)
            // raw coordinates belong to the first pointer, which may change once there is a second one
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP -> endDrag()
            MotionEvent.ACTION_CANCEL -> cancelDrag()
        }
        return true
    }

    /**
     * Folding changes which preferences are used, but neither reloads settings nor recreates the view.
     * Going on would store a size that is based on the other fold state, so end the mode instead.
     */
    private fun endIfFoldChanged(): Boolean {
        if (FoldableUtils.isFolded == folded) return false
        endDrag()
        post { if (isAttachedToWindow) ResizeMode.close() }
        return true
    }

    private fun startDrag(event: MotionEvent) {
        if (endIfFoldChanged()) return
        val picked = ResizeMath.pickEdge(event.x, event.y, grips.left, grips.top, grips.right, grips.bottom, reach) ?: return
        val sv = Settings.getValues()
        val value = picked.value
        basePx = value.basePx(context, sv)
        if (basePx <= 0f) return // the theme has no such padding to scale
        edge = picked
        startX = event.rawX
        startY = event.rawY
        startScale = value.current(sv).coerceIn(value.range)
        startKey = value.key(sv)
        showValue(value)
        buttons.isInvisible = true
        valueLabel.isInvisible = false
    }

    // MOVE events are delivered at most once per frame, so this doesn't pile up when rebuilding the keyboard is slow
    private fun drag(event: MotionEvent) {
        val edge = edge ?: return
        if (endIfFoldChanged()) return
        val sv = Settings.getValues()
        val value = edge.value
        val default = value.default(sv)
        val growth = ResizeMath.growth(edge, event.rawX - startX, event.rawY - startY)
        val snap = (4 * density).coerceAtMost(basePx / 10) // some paddings are only a few dp at 100%
        val new = ResizeMath.scale(startScale, growth, basePx, default, value.range, snap)
        val step = if (value == ResizeValue.HEIGHT) 1f else density // padding steps also drop the parsed layouts
        if (!ResizeMath.isWorthApplying(value.current(sv), new, basePx, default, value.range, step)) return
        value.write(context.prefs(), sv, new)
        showValue(value)
        reloadKeyboard(value != ResizeValue.HEIGHT)
    }

    /** The system took over the gesture, e.g. for going home, so the moves so far were not meant as resizing. */
    private fun cancelDrag() {
        val value = edge?.value
        endDrag()
        // also called when the view is removed during a drag: the mode is over then, or settings may be for another orientation
        if (value == null || !ResizeMode.isActive || FoldableUtils.isFolded != folded) return
        val sv = Settings.getValues()
        if (value.key(sv) != startKey || value.current(sv) == startScale) return
        value.write(context.prefs(), sv, startScale)
        reloadKeyboard(value != ResizeValue.HEIGHT)
    }

    private fun endDrag() {
        edge = null
        buttons.isInvisible = false
        valueLabel.isInvisible = true
    }

    private fun reset() {
        if (endIfFoldChanged()) return
        val sv = Settings.getValues()
        ResizeValue.entries.forEach { it.write(context.prefs(), sv, it.default(sv)) }
        reloadKeyboard(true)
    }

    private fun reloadKeyboard(paddingChanged: Boolean) {
        ResizeMode.onSizeChanged()
        // height is part of KeyboardId but paddings are not, so we would get the old keyboard from the cache
        if (paddingChanged) KeyboardLayoutSet.onKeyboardThemeChanged()
        val switcher = KeyboardSwitcher.getInstance()
        switcher.saveKeyboardState() // reloading goes back to letters otherwise
        switcher.reloadKeyboard()
    }

    private fun showValue(value: ResizeValue) {
        val percent = (100 * value.current(Settings.getValues())).roundToInt()
        valueLabel.text = resources.getString(R.string.dwell_resize_value, resources.getString(value.titleId), percent)
    }

    private val ResizeMath.Edge.value get() = when (this) {
        ResizeMath.Edge.TOP -> ResizeValue.HEIGHT
        ResizeMath.Edge.BOTTOM -> ResizeValue.BOTTOM_PADDING
        ResizeMath.Edge.LEFT, ResizeMath.Edge.RIGHT -> ResizeValue.SIDE_PADDING
    }

    private fun createButton(textId: Int, onClick: () -> Unit) = createLabel().apply {
        setText(textId)
        setOnClickListener { onClick() }
    }

    private fun createLabel() = TextView(context).apply {
        setTextColor(onAccent)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
        gravity = Gravity.CENTER
        minHeight = (40 * density).toInt()
        minWidth = (80 * density).toInt()
        val padding = (16 * density).toInt()
        setPadding(padding, 0, padding, 0)
        background = GradientDrawable().apply {
            setColor(accent)
            cornerRadius = 20 * density
        }
        val margin = (6 * density).toInt()
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { setMargins(margin, 0, margin, 0) }
    }
}
