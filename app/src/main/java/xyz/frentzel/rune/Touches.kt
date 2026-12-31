/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) HeliBoard contributors
 * Copyright (C) 2026 Rune Board contributors
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package xyz.frentzel.rune

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent

/** What the keys do. Every call comes from the main thread. */
interface KeyListener {
    /** [repeat] counts up while Delete is held; [fingers] is how many are down. */
    fun onPress(code: Int, repeat: Int, fingers: Int)
    fun onInput(code: Int, text: String?, repeat: Int)
    fun onRelease(code: Int, sliding: Boolean)

    /** The finger that slid from Shift or the symbols key onto another key was lifted. */
    fun onSlideEnd()

    /** Android took the touches away: whatever was held is no longer. */
    fun onCancel()
    fun onLongPress()

    /** Shows Android's keyboard picker. */
    fun onPickKeyboard()
}

/** What the fingers are touching. */
interface TouchTarget {
    val keyboard: Keyboard
    val aim: Aim?
    fun showPressed(key: Key)
    fun showReleased(key: Key)
    fun openPopups(key: Key): PopupPanel?
    fun popupsChanged()
    fun closePopups()
}

/**
 * Turns touches into key presses, as AOSP's `PointerTracker` does on phones. Each finger has a
 * [Pointer]. A key types when it is let go or when the next finger lifts, whichever is first, so
 * fast typing with two thumbs keeps its order.
 */
class Touches(private val target: TouchTarget, private val listener: KeyListener, private val slop: Float) {
    private val handler = Handler(Looper.getMainLooper())
    private val pointers = HashMap<Int, Pointer>()

    /** The fingers that are down, oldest first. */
    private val down = ArrayList<Pointer>()

    /** Counts keyboards shown, so a press can tell that it changed the keys under the finger. */
    private var shown = 0

    /** The press that locks capitals must not also start a long press. */
    private var ignoreShiftLongPress = false

    fun onKeyboardShown() {
        shown++
    }

    fun suppressShiftLongPress() {
        ignoreShiftLongPress = true
    }

    fun onTouch(event: MotionEvent, offsetX: Int, offsetY: Int) {
        val index = event.actionIndex
        val pointer = pointers.getOrPut(event.getPointerId(index)) { Pointer() }
        val x = event.getX(index).toInt() - offsetX
        val y = event.getY(index).toInt() - offsetY
        // While a panel is open only its own finger counts.
        val panelOwner = down.singleOrNull()?.takeIf { it.panel != null }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (panelOwner == null) pointer.onDown(x, y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> when {
                // Android took it for a palm.
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && event.flags and MotionEvent.FLAG_CANCELED != 0 -> pointer.reject()
                panelOwner == null || panelOwner === pointer -> pointer.onUp(x, y)
            }
            MotionEvent.ACTION_CANCEL -> cancel()
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount) {
                val moved = pointers[event.getPointerId(i)] ?: continue
                if (panelOwner == null || panelOwner === moved) {
                    moved.onMove(event.getX(i).toInt() - offsetX, event.getY(i).toInt() - offsetY)
                }
            }
        }
    }

    /** Forgets every touch without typing anything. */
    fun cancel() {
        val held = down.isNotEmpty()
        down.clear()
        pointers.values.forEach { it.onCancel() }
        pointers.clear()
        if (held) listener.onCancel()
    }

    private inner class Pointer {
        var key: Key? = null
        var panel: PopupPanel? = null
        private var x = 0
        private var y = 0

        /** Where the finger came down. */
        private var downX = 0

        /** The finger has left the key it came down on. */
        private var dragging = false

        /** ... and that key was Shift or the symbols key, which holds until the finger lifts. */
        private var sliding = false

        /** Nothing more comes of this touch. */
        private var spent = true
        private var repeating = false
        private val longPress = Runnable { onLongPress() }
        private var repeat: Runnable? = null

        fun onDown(px: Int, py: Int) {
            if (target.keyboard.keyAt(px, py)?.spec?.isModifier == true) letGo(down.toList())
            // Typed only when that finger lifts, yet the letter before this one.
            val held = down.lastOrNull { it.key?.letter != null }?.key
            down += this
            x = px
            y = py
            downX = px
            spent = false
            dragging = false
            sliding = false
            key = keyAt(px, py, held)
            var pressed = key ?: return
            if (press(pressed, 0)) {
                pressed = keyAt(px, py, held) ?: return
                key = pressed
            }
            if (pressed.spec.repeats) startRepeat(1, REPEAT_START)
            startLongPress(pressed)
            target.showPressed(pressed)
        }

        fun onMove(px: Int, py: Int) {
            x = px
            y = py
            if (spent) return
            panel?.let {
                val entered = it.selected != null
                if (it.select(px, py)) {
                    target.popupsChanged()
                } else if (entered) {
                    // The way to change your mind: nothing is typed.
                    closePanel()
                    spent = true
                }
                return
            }
            val old = key
            val new = target.keyboard.keyAt(px, py)
            if (old != null) {
                // A thumb rolls a little on a letter. Slides from Shift and the symbols key are meant.
                val roll = if (target.aim != null && old.letter != null && !sliding) maxOf(slop, ROLL * old.width) else slop
                if (new === old || old.squaredDistanceTo(px, py) < roll * roll) return
                target.showReleased(old)
                release(old, sliding = true)
                if (!dragging) sliding = old.spec.isModifier && !(old.code == Code.SHIFT && target.keyboard.locksCapitals)
                dragging = true
                stopTimers()
                key = null
            }
            if (new == null) return
            key = if (press(new, 0)) target.keyboard.keyAt(px, py) else new
            key?.let {
                startLongPress(it)
                target.showPressed(it)
            }
        }

        fun onUp(px: Int, py: Int) {
            if (this in down) {
                // A modifier finishes everything else first; other keys only what came before them.
                val others = if (key?.spec?.isModifier == true) down - this else down.takeWhile { it !== this }.filter { it.key?.spec?.isModifier != true }
                letGo(others)
            }
            finish(px, py)
            down -= this
        }

        private fun letGo(others: List<Pointer>) = others.forEach {
            down -= it
            it.finish(it.x, it.y)
        }

        private fun finish(px: Int, py: Int) {
            stopTimers()
            val wasDragging = dragging
            val wasSliding = sliding
            val wasRepeating = repeating
            val wasSpent = spent
            val last = key
            // A finger that comes down beside open popups is ignored, and must not go on from here.
            spent = true
            dragging = false
            sliding = false
            repeating = false
            key = null
            last?.let(target::showReleased)
            val open = panel
            if (open != null) {
                open.select(px, py)
                closePanel()
                if (!wasSpent) open.selected?.let {
                    typed(it.key.code, it.key.text) { text -> onPopup(text) }
                    listener.onInput(it.key.code, it.key.text, 0)
                }
            } else if (!wasSpent && last != null && !(last.spec.repeats && wasRepeating && !wasDragging)) {
                // Unless it typed while it was held.
                if (last.code == Code.DELETE) target.aim?.onDeleted()
                else typed(last.code, last.spec.text) { text -> onTyped(last, text, downX.takeIf { !wasDragging }, target.keyboard.metrics.width) }
                listener.onInput(last.code, last.spec.text, 0)
                release(last, sliding = false)
            }
            // Wherever the finger ended up, or the page or Shift it slid from would stay.
            if (wasSliding) listener.onSlideEnd()
        }

        fun reject() {
            val held = this in down && (sliding || key?.spec?.isModifier == true)
            onCancel()
            down -= this
            if (held) listener.onCancel()
        }

        fun onCancel() {
            spent = true
            sliding = false
            stopTimers()
            repeating = false
            key?.let(target::showReleased)
            key = null
            closePanel()
        }

        private fun keyAt(px: Int, py: Int, held: Key?) =
            target.aim.let { if (it == null) target.keyboard.keyAt(px, py) else it.keyAt(target.keyboard, px, py, held) }

        private fun typed(code: Int, text: String?, tell: Aim.(String) -> Unit) {
            val typed = text ?: if (code > 0) String(Character.toChars(code)) else return
            target.aim?.tell(typed)
        }

        /** Whether the press changed the keyboard, so that another key may be under the finger. */
        private fun press(pressed: Key, count: Int): Boolean {
            if (dragging && pressed.spec.isModifier) return false
            val before = shown
            listener.onPress(pressed.code, count, down.size)
            return shown != before
        }

        private fun release(released: Key, sliding: Boolean) {
            if (dragging && released.spec.isModifier) return
            listener.onRelease(released.code, sliding)
        }

        private fun startRepeat(count: Int, delay: Long) {
            val next = Runnable {
                val held = key?.takeIf { it.spec.repeats } ?: return@Runnable
                repeating = true
                target.aim?.onDeleted()
                startRepeat(count + 1, REPEAT_EVERY)
                press(held, count)
                listener.onInput(held.code, held.spec.text, count)
            }
            repeat = next
            handler.postDelayed(next, delay)
        }

        private fun startLongPress(pressed: Key) {
            // Holding Shift while typing isn't a long press on Shift.
            pointers.values.forEach { if (it.key?.spec?.isModifier == true) handler.removeCallbacks(it.longPress) }
            if (!pressed.spec.hasLongPress) return
            val isShift = pressed.code == Code.SHIFT
            if (dragging && (isShift || pressed.spec.popups == null)) return
            if (isShift && ignoreShiftLongPress) {
                ignoreShiftLongPress = false
                return
            }
            val delay = when {
                isShift || pressed.code == Code.SPACE -> LONG_PRESS * 3 / 2
                sliding -> LONG_PRESS * 3
                else -> LONG_PRESS
            }
            handler.postDelayed(longPress, delay)
        }

        private fun onLongPress() {
            val held = key ?: return
            if (panel != null || spent) return
            val popups = held.spec.popups
            // An instant popup is felt as the key press it is.
            if (popups?.instant != true) listener.onLongPress()
            when {
                popups == null -> {
                    stop(held)
                    listener.onPickKeyboard()
                    listener.onRelease(held.code, sliding = false)
                }
                popups.instant -> {
                    stop(held)
                    val popup = popups.keys.first()
                    typed(popup.code, popup.text) { text -> onPopup(text) }
                    listener.onPress(popup.code, 0, 1)
                    listener.onInput(popup.code, popup.text, 0)
                    listener.onRelease(popup.code, sliding = false)
                }
                else -> {
                    target.showReleased(held)
                    panel = target.openPopups(held)?.also { it.select(x, y) }
                    target.popupsChanged()
                }
            }
        }

        private fun stop(held: Key) {
            stopTimers()
            dragging = false
            spent = true
            target.showReleased(held)
            down -= this
        }

        private fun closePanel() {
            if (panel == null) return
            panel = null
            target.closePopups()
        }

        private fun stopTimers() {
            handler.removeCallbacks(longPress)
            repeat?.let(handler::removeCallbacks)
            repeat = null
        }
    }

    private companion object {
        /** How far past a letter's edge a finger can roll, in its widths. More than [Aim] moves a border. */
        const val ROLL = 0.4f
        const val LONG_PRESS = 300L
        const val REPEAT_START = 400L
        const val REPEAT_EVERY = 50L
    }
}
