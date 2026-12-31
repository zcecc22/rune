// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.InputType;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import java.io.InputStream;

/**
 * Turns Rune on, taps its keys through the system and reads what a text field got. Run by
 * tools/device-tests.sh. In Java, and without a test library, because it runs inside the shrunk
 * app, where Kotlin's standard library is mostly gone. For the same reason it names none of Rune's
 * classes: it finds the keys by their place.
 */
public final class DeviceTest extends Instrumentation {
    private static final float ROW = 0.25f;
    private EditText edit;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            run();
            result.putString("typed", "passed");
        } catch (Throwable problem) {
            result.putString("typed", "failed: " + android.util.Log.getStackTraceString(problem));
        }
        finish(Activity.RESULT_OK, result);
    }

    private void run() throws Exception {
        // From in here: starting a test stops the app, and Android then picks another keyboard.
        shell("ime enable xyz.frentzel.rune/.RuneService");
        shell("ime set xyz.frentzel.rune/.RuneService");
        Intent page = new Intent(Intent.ACTION_MAIN)
                .setClassName(getTargetContext(), "xyz.frentzel.rune.SettingsActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity = startActivitySync(page);
        runOnMainSync(() -> {
            edit = new EditText(activity);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            activity.setContentView(edit);
            edit.requestFocus();
        });
        long end = SystemClock.uptimeMillis() + 30_000;
        while (keyboard() == null) {
            if (SystemClock.uptimeMillis() > end) throw new AssertionError("the keyboard never opened");
            runOnMainSync(() -> activity.getSystemService(InputMethodManager.class).showSoftInput(edit, 0));
            SystemClock.sleep(500);
        }
        SystemClock.sleep(1000);

        tap(0.6f, 1); // H, a capital by itself
        tap(0.75f, 0); // i
        expect("Hi");
        tap(0.12f, 3); // .?123
        tap(0.64f, 2); // !
        tap(0.5f, 3); // space, back to letters
        expect("Hi! ");
        tap(0.85f, 0); // O
        expect("Hi! O");
        tap(0.93f, 2); // delete
        tap(0.93f, 2);
        expect("Hi!");
    }

    /** Where the keyboard is on the screen: left, top, width, height. Null while it is closed. */
    private float[] keyboard() {
        float[][] place = new float[1][];
        runOnMainSync(() -> {
            View window = edit.getRootView();
            WindowInsets insets = window.getRootWindowInsets();
            if (insets == null || !insets.isVisible(WindowInsets.Type.ime())) return;
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            Insets bars = insets.getInsets(WindowInsets.Type.navigationBars());
            int[] at = new int[2];
            window.getLocationOnScreen(at);
            float top = at[1] + window.getHeight() - ime.bottom;
            place[0] = new float[] {at[0], top, window.getWidth(), ime.bottom - bars.bottom};
        });
        return place[0];
    }

    private void tap(float across, int row) {
        float[] keyboard = keyboard();
        if (keyboard == null) throw new AssertionError("the keyboard closed");
        float x = keyboard[0] + across * keyboard[2];
        float y = keyboard[1] + (row + 0.45f) * ROW * keyboard[3];
        long now = SystemClock.uptimeMillis();
        touch(now, MotionEvent.ACTION_DOWN, x, y);
        SystemClock.sleep(50);
        touch(now, MotionEvent.ACTION_UP, x, y);
        SystemClock.sleep(400);
    }

    private void touch(long start, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        if (!getUiAutomation().injectInputEvent(event, true)) throw new AssertionError("the touch was refused");
        event.recycle();
    }

    private void expect(String text) {
        String[] typed = new String[1];
        long end = SystemClock.uptimeMillis() + 5000;
        do {
            SystemClock.sleep(100);
            runOnMainSync(() -> typed[0] = edit.getText().toString());
        } while (!text.equals(typed[0]) && SystemClock.uptimeMillis() < end);
        if (!text.equals(typed[0])) throw new AssertionError("expected \"" + text + "\", got \"" + typed[0] + "\"");
    }

    private void shell(String command) throws Exception {
        UiAutomation automation = getUiAutomation();
        try (InputStream output = new ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))) {
            while (output.read() != -1) { /* until it ends */ }
        }
    }
}
