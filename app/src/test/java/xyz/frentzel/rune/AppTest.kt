// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.Switch
import android.widget.TextView
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** The merged manifest and the settings page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `asks for no permission and has no icon in the drawer`() {
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        assertNull(info.requestedPermissions)
        assertNull(info.permissions)
        assertNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
    }

    @Test
    fun `the switches save`() {
        val page = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertFalse(Settings(app)[Settings.Switch.SOUND])
        page.findViewById<Switch>(R.id.sound).performClick()
        assertTrue(Settings(app)[Settings.Switch.SOUND])
        assertFalse(Settings(app)[Settings.Switch.VIBRATION])
        assertTrue(Settings(app)[Settings.Switch.ADAPT])
        page.findViewById<Switch>(R.id.adapt).performClick()
        assertFalse(Settings(app)[Settings.Switch.ADAPT])
        assertTrue(Robolectric.buildActivity(SettingsActivity::class.java).setup().get().findViewById<Switch>(R.id.sound).isChecked)
    }

    @Test
    fun `the licences are in the app`() {
        val page = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        page.window.decorView.run {
            val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            draw(Canvas(picture))
            File("build/screenshots/settings.png").apply { parentFile!!.mkdirs() }.outputStream().use {
                picture.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        page.findViewById<View>(R.id.show_licences).performClick()
        val text = page.findViewById<TextView>(R.id.licences)
        assertEquals(View.VISIBLE, text.visibility)
        assertTrue("GNU GENERAL PUBLIC LICENSE" in text.text)
        assertTrue("Apache License" in text.text)
    }
}
