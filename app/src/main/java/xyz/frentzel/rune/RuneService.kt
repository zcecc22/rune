// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Region
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import kotlin.concurrent.thread

/** The input method: joins the keys, the shift state and the text field. */
class RuneService : InputMethodService(), KeyListener {
    private val handler = Handler(Looper.getMainLooper())
    private val editor = Editor({ currentInputConnection }, ::sendDownUpKeyEvents)
    private val state = ShiftState(
        show = { page, shift -> view?.show(editor.field, page, shift) },
        capitals = editor::capitals,
        suppressShiftLongPress = { view?.suppressShiftLongPress() },
        now = SystemClock::uptimeMillis,
    )
    private val cursorMoved = Runnable { state.onCursorMoved() }
    private lateinit var settings: Settings
    private lateinit var audio: AudioManager
    private var view: KeyboardView? = null
    private var vibrates = false
    private var sounds = false
    private var landscape = false
    private var forgotten = 0

    @Volatile private var words: Words? = null

    /** When Rune last changed the text itself. */
    private var changed = 0L

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        audio = getSystemService(AudioManager::class.java)
        thread(name = "words") { words = Words.load(assets) }
        window.window?.run {
            // The keyboard's ground runs on under the navigation bar.
            @Suppress("DEPRECATION") // Android 15 always does this; 12 to 14 have to be asked.
            setDecorFitsSystemWindows(false)
            isNavigationBarContrastEnforced = false
            @Suppress("DEPRECATION") // Does nothing from Android 15, where the bar is always see-through.
            navigationBarColor = Color.TRANSPARENT
        }
    }

    override fun onCreateInputView(): View {
        // Turning the phone comes here with the old view still in use.
        saveAim()
        return KeyboardView(this, this).also { view = it }
    }

    private fun saveAim() {
        view?.aim?.let { if (forgotten == Settings.forgotten) settings.save(it, landscape) }
    }

    /** The whole window, so that popups have room above the keys. [onComputeInsets] gives the rest back to the app. */
    override fun onConfigureWindow(win: Window, isFullscreen: Boolean, isCandidatesOnly: Boolean) =
        win.setLayout(MATCH_PARENT, MATCH_PARENT)

    /** Always see the app, also in landscape. */
    override fun onEvaluateFullscreenMode() = false

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val view = view?.takeIf { it.isShown } ?: return
        val place = IntArray(2).also(view::getLocationInWindow)
        val top = place[1] + view.keyboardTop
        outInsets.contentTopInsets = top
        outInsets.visibleTopInsets = top
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(Region(place[0], top, place[0] + view.width, place[1] + view.height))
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        handler.removeCallbacks(cursorMoved)
        vibrates = settings[Settings.Switch.VIBRATION]
        sounds = settings[Settings.Switch.SOUND]
        view?.showsPreview = settings[Settings.Switch.KEY_POPUP]
        window.window?.insetsController?.run {
            // Light buttons on the dark ground, whatever the app's own bar looks like.
            setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
            // With gestures, Android 13+ draws its own buttons under the keys: a chevron to hide the keyboard and one to
            // switch it. They can't be coloured. The back gesture and holding the space bar do the same.
            hide(WindowInsets.Type.captionBar())
        }

        val before = editor.field
        editor.start(Field(info))
        if (restarting && before.kind == editor.field.kind) {
            // The same field again, perhaps with another Enter key: leave the page and Shift alone.
            view?.show(editor.field, state.page, state.shift)
            state.onCursorMoved()
        } else {
            view?.cancelTouches()
            state.start()
        }
        view?.run {
            val fresh = !restarting || aim == null
            if (fresh) {
                landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                forgotten = Settings.forgotten
                aim = if (settings[Settings.Switch.ADAPT]) settings.aim(landscape) { words } else null
            }
            aim?.run {
                val leant = leans
                val learnt = learns
                leans = !editor.field.isSecret
                learns = !editor.field.forbidsLearning
                // What was typed as a password isn't a word once the app shows it. Otherwise some apps start the field
                // again after each key, which changes nothing.
                val emptied = info.getInitialTextBeforeCursor(1, 0)?.isEmpty() == true
                if (fresh || emptied || leans != leant || learns != learnt || SystemClock.uptimeMillis() - changed > REPORTED) {
                    if (startsWord(info)) start() else onCursorMoved()
                }
            }
        }
    }

    /** Whether nothing or a space is before the cursor. Apps that don't say what is there may say where it is. */
    private fun startsWord(info: EditorInfo) =
        info.getInitialTextBeforeCursor(1, 0)?.all { it.isWhitespace() } ?: (info.initialSelEnd <= 0)

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        handler.removeCallbacks(cursorMoved)
        view?.cancelTouches()
        saveAim()
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        editor.onCursorMoved()
        // Apps report Rune's own changes too, a little later. Those don't go from further on to zero: a chat has sent the text.
        val sent = newSelEnd == 0 && oldSelEnd > 1
        if (sent || SystemClock.uptimeMillis() - changed > REPORTED && (newSelStart != oldSelStart || newSelEnd != oldSelEnd)) {
            view?.aim?.run { if (newSelEnd == 0) start() else onCursorMoved() }
        }
        // Once for a run of keys: each look at the text waits for the app.
        handler.removeCallbacks(cursorMoved)
        handler.postDelayed(cursorMoved, SETTLES)
    }

    override fun onPress(code: Int, repeat: Int, fingers: Int) {
        if (repeat == 0) feedback(code)
        state.onPress(code, fingers, editor.field.allCapitals)
    }

    override fun onInput(code: Int, text: String?, repeat: Int) {
        if (code == Code.SHIFT || code == Code.CAPS_LOCK) return
        changed = SystemClock.uptimeMillis()
        editor.input(code, text)
        state.onInput(code)
    }

    override fun onRelease(code: Int, sliding: Boolean) = state.onRelease(code, sliding)

    override fun onSlideEnd() = state.onSlideEnd()

    override fun onCancel() = state.onCancel()

    override fun onLongPress() {
        if (vibrates) view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    override fun onPickKeyboard() = getSystemService(InputMethodManager::class.java).showInputMethodPicker()

    private fun feedback(code: Int) {
        if (vibrates) view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (sounds && audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            val sound = when (code) {
                Code.DELETE -> AudioManager.FX_KEYPRESS_DELETE
                Code.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                Code.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            // Minus one: the system's own volume for these.
            audio.playSoundEffect(sound, -1f)
        }
    }

    private companion object {
        const val SETTLES = 100L

        /** How long apps may take to report a change Rune made. */
        const val REPORTED = 500L
    }
}
