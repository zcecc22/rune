/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) HeliBoard contributors
 * Copyright (C) 2026 Rune Board contributors
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package xyz.frentzel.rune

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.RoundedCorner
import android.view.View
import android.view.WindowInsets
import kotlin.math.max
import kotlin.math.min

/**
 * Draws the keyboard along the lower edge of the input method's window, and the key preview and
 * popup panel in the see-through part above it.
 */
@SuppressLint("ViewConstructor") // Never inflated.
class KeyboardView(context: Context, private val listener: KeyListener) : View(context), TouchTarget {
    private val density = resources.displayMetrics.density
    private val touches = Touches(this, listener, resources.getDimension(R.dimen.key_slop))

    /** How the user aims, in this orientation. Null when Rune shouldn't adapt. */
    override var aim: Aim? = null
    private val panelSizes = PopupPanel.Sizes(
        resources.getDimension(R.dimen.popup_slide),
        resources.getDimension(R.dimen.popup_lift),
        resources.getDimension(R.dimen.popup_padding),
    )
    private val textRatios = mapOf(
        TextSize.LETTER to fraction(R.fraction.text_letter),
        TextSize.LARGE to fraction(R.fraction.text_large),
        TextSize.LABEL to fraction(R.fraction.text_label),
    )
    private val hintRatio = fraction(R.fraction.text_hint)
    private val hintBesideRatio = fraction(R.fraction.text_hint_beside)
    private val previewRatio = fraction(R.fraction.text_preview)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val reference = Rect()
    private val icons = HashMap<Int, Drawable>()

    private var field: Field? = null
    private var page = Page.LETTERS
    private var shift = Shift.OFF
    private var metrics: Metrics? = null
    private var current: Keyboard? = null
    private val pressed = HashSet<Key>()
    private var previewed: Key? = null
    private var panel: PopupPanel? = null
    private val hidePreview = Runnable {
        previewed = null
        invalidate()
    }

    /** Shows the pressed key above the finger. */
    var showsPreview = false

    override val keyboard get() = checkNotNull(current)

    /** How far up the screen's lower corners curve. */
    private var curve = 0

    /** The keyboard's upper edge in this view. The lowest keys end where the screen starts to curve, or higher. */
    val keyboardTop: Int
        get() {
            val metrics = metrics ?: return height - paddingBottom
            return height - maxOf(paddingBottom, curve - metrics.below) - metrics.height
        }

    fun show(field: Field, page: Page, shift: Shift) {
        this.field = field
        this.page = page
        this.shift = shift
        rebuild()
    }

    fun suppressShiftLongPress() = touches.suppressShiftLongPress()

    fun cancelTouches() {
        touches.cancel()
        pressed.clear()
        removeCallbacks(hidePreview)
        hidePreview.run()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        // The service hides Android's buttons under the keys, so only the gesture handle needs room, also in apps that
        // hide it: 24 dp from Android 15. Before that Android gives keyboards the buttons' 48 dp for it.
        val handle = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
        setPadding(bars.left, 0, bars.right, maxOf(bars.bottom, handle.bottom))
        curve = maxOf(
            insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0,
            insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0,
        )
        remeasure()
        return insets
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = remeasure()

    override fun onDetachedFromWindow() {
        cancelTouches()
        super.onDetachedFromWindow()
    }

    private fun remeasure() {
        val room = width - paddingLeft - paddingRight
        if (room > 0 && metrics?.width != room) {
            cancelTouches()
            metrics = Metrics(resources, room)
            rebuild()
        }
        invalidate()
    }

    private fun rebuild() {
        val metrics = metrics ?: return
        val field = field ?: return
        current = Keyboard(metrics, field, page, shift)
        touches.onKeyboardShown()
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility") // No screen reader support: see the README.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (current != null) touches.onTouch(event, paddingLeft, keyboardTop)
        return true
    }

    override fun showPressed(key: Key) {
        pressed += key
        if (showsPreview && key.spec.preview) {
            removeCallbacks(hidePreview)
            previewed = key
        }
        invalidate()
    }

    override fun showReleased(key: Key) {
        pressed -= key
        if (previewed === key) {
            // Long enough to be seen after a quick tap.
            removeCallbacks(hidePreview)
            postDelayed(hidePreview, PREVIEW_LINGERS)
        }
        invalidate()
    }

    override fun openPopups(key: Key): PopupPanel {
        removeCallbacks(hidePreview)
        previewed = null
        text.typeface = Typeface.DEFAULT
        text.textScaleX = 1f
        text.textSize = popupTextSize(checkNotNull(key.spec.popups))
        return PopupPanel(key, keyboard, panelSizes, key.y - keyboard.metrics.gap) { text.measureText(it) }.also { panel = it }
    }

    override fun popupsChanged() = invalidate()

    override fun closePopups() {
        panel = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val keyboard = current ?: return
        fill.color = Selenized.BG_1
        canvas.drawRect(0f, keyboardTop.toFloat(), width.toFloat(), height.toFloat(), fill)
        canvas.save()
        canvas.translate(paddingLeft.toFloat(), keyboardTop.toFloat())
        // By place: a press can swap the keys under the finger, as Shift does.
        keyboard.keys.forEach { key -> drawKey(canvas, key, pressed.any { it.x == key.x && it.y == key.y }) }
        previewed?.let { drawPreview(canvas, it) }
        panel?.let { drawPanel(canvas, it) }
        canvas.restore()
    }

    private fun drawKey(canvas: Canvas, key: Key, isPressed: Boolean) {
        val spec = key.spec
        val rounded = CORNER * density
        box.set(key.x.toFloat(), key.y.toFloat(), (key.x + key.width).toFloat(), (key.y + key.height).toFloat())
        fill.color = Selenized.BG_0
        canvas.drawRoundRect(box, rounded, rounded, fill)
        box.bottom -= density.toInt()
        fill.color = when (spec.cap) {
            Cap.LETTER, Cap.SPACE -> if (isPressed) Selenized.BG_0 else Selenized.BG_2
            Cap.FUNCTION -> if (isPressed) Selenized.BG_2 else Selenized.BG_0
            Cap.ENTER -> if (isPressed) Selenized.BR_CYAN else Selenized.CYAN
        }
        canvas.drawRoundRect(box, rounded, rounded, fill)

        val ink = if (spec.cap == Cap.ENTER) Selenized.BG_0 else Selenized.FG_1
        val middleX = key.x + key.width / 2f
        val middleY = key.y + key.height / 2f
        val label = spec.label
        if (label == null) {
            val icon = spec.icon.takeIf { it != 0 }?.let(::icon) ?: return
            // The space sign sits on the key's lower edge, as an underscore would.
            val y = if (spec.code == Code.SPACE) key.y + key.height - icon.intrinsicHeight / 2f else middleY
            drawIcon(canvas, icon, middleX, y, key.width, ink)
            return
        }
        text.typeface = Typeface.DEFAULT
        text.textScaleX = 1f
        text.textSize = keyboard.textUnit * textRatios.getValue(spec.size)
        text.color = ink
        val labelWidth = text.measureText(label)
        val labelX = if (spec.hintBeside) max(key.x.toFloat(), middleX - LABEL_SHIFT * referenceWidth()) else middleX
        val baseline = middleY + referenceHeight() / 2
        text.textAlign = if (spec.hintBeside) Paint.Align.LEFT else Paint.Align.CENTER
        if (labelWidth > key.width * MAX_LABEL) text.textScaleX = key.width * MAX_LABEL / labelWidth
        canvas.drawText(label, labelX, baseline, text)
        text.textScaleX = 1f

        val hint = spec.hint ?: return
        text.typeface = Typeface.DEFAULT_BOLD
        text.color = Selenized.FG_0
        text.textSize = keyboard.textUnit * if (spec.hintBeside) hintBesideRatio else hintRatio
        if (spec.hintBeside) {
            val x = labelX + HINT_SHIFT * referenceWidth()
            val room = (key.x + key.width - x) * 0.95f
            text.textSize *= min(1f, room / text.measureText(hint))
            canvas.drawText(hint, x, baseline, text)
        } else {
            text.textAlign = Paint.Align.CENTER
            val ascent = -text.ascent()
            canvas.drawText(hint, key.x + key.width - ascent, key.y + ascent * 1.5f, text)
        }
    }

    private fun drawPreview(canvas: Canvas, key: Key) {
        val label = key.spec.label ?: return
        text.typeface = Typeface.DEFAULT
        text.textScaleX = 1f
        text.textAlign = Paint.Align.CENTER
        text.textSize = keyboard.textUnit * previewRatio
        val line = text.fontMetrics.run { descent - ascent }
        val halfWidth = max(key.width.toFloat(), PREVIEW_WIDTH * density) / 2
        val middle = (key.x + key.width / 2f).coerceIn(halfWidth, max(halfWidth, keyboard.metrics.width - halfWidth))
        box.bottom = (key.y + key.height).toFloat()
        // At most up to the window's edge.
        box.top = max(box.bottom - line - (PREVIEW_PADDING + PREVIEW_BELOW) * density, -keyboardTop.toFloat())
        box.left = middle - halfWidth
        box.right = middle + halfWidth
        drawFloating(canvas)
        text.color = Selenized.FG_1
        canvas.drawText(label, middle, box.top + PREVIEW_PADDING * density - text.ascent(), text)
    }

    private fun drawPanel(canvas: Canvas, panel: PopupPanel) {
        box.set(panel.bounds)
        drawFloating(canvas)
        val size = popupTextSize(panel.popups)
        for (cell in panel.cells) {
            val chosen = cell === panel.selected
            if (chosen) {
                box.set(cell.bounds)
                fill.color = Selenized.CYAN
                canvas.drawRoundRect(box, CORNER * density, CORNER * density, fill)
            }
            val ink = if (chosen) Selenized.BG_0 else Selenized.FG_1
            val x = cell.bounds.exactCenterX()
            val y = cell.bounds.exactCenterY()
            val label = cell.key.label
            if (label == null) {
                drawIcon(canvas, icon(cell.key.icon), x, y, cell.bounds.width(), ink)
            } else {
                text.typeface = Typeface.DEFAULT
                text.textScaleX = 1f
                text.textAlign = Paint.Align.CENTER
                text.textSize = size
                text.color = ink
                canvas.drawText(label, x, y + referenceHeight() / 2, text)
            }
        }
    }

    /** The ground of the preview and the panel, with an edge to set it off from the keys. */
    private fun drawFloating(canvas: Canvas) {
        fill.color = Selenized.DIM_0
        canvas.drawRoundRect(box, CORNER * density, CORNER * density, fill)
        val edge = density
        fill.color = Selenized.BG_0
        canvas.drawRoundRect(box.left + edge, box.top + edge, box.right - edge, box.bottom - edge, (CORNER - 1) * density, (CORNER - 1) * density, fill)
    }

    private fun popupTextSize(popups: Popups) =
        keyboard.textUnit * textRatios.getValue(if (popups.words) TextSize.LABEL else TextSize.LETTER)

    private fun icon(id: Int) = icons.getOrPut(id) { checkNotNull(context.getDrawable(id)).mutate() }

    private fun drawIcon(canvas: Canvas, icon: Drawable, x: Float, y: Float, room: Int, color: Int) {
        val width = min(icon.intrinsicWidth, room)
        val left = (x - width / 2f).toInt()
        val top = (y - icon.intrinsicHeight / 2f).toInt()
        icon.setTint(color)
        icon.setBounds(left, top, left + width, top + icon.intrinsicHeight)
        icon.draw(canvas)
    }

    private fun referenceHeight(): Float {
        text.getTextBounds("M", 0, 1, reference)
        return reference.height().toFloat()
    }

    private fun referenceWidth(): Float {
        text.getTextBounds("M", 0, 1, reference)
        return reference.width().toFloat()
    }

    private fun fraction(id: Int) = resources.getFraction(id, 1, 1)

    private companion object {
        /** Sizes in dp. */
        const val CORNER = 10f
        const val PREVIEW_WIDTH = 35f
        const val PREVIEW_PADDING = 5f
        const val PREVIEW_BELOW = 60f

        const val PREVIEW_LINGERS = 70L

        /** A label may take this much of its key. */
        const val MAX_LABEL = 0.9f

        /** In widths or heights of an M. */
        const val LABEL_SHIFT = 0.8f
        const val HINT_SHIFT = 3f
    }
}
