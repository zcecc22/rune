// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.Switch
import android.widget.TextView

/** The one settings page. Android's keyboard settings open it. */
class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION") // As in RuneService.
        window.setDecorFitsSystemWindows(false)
        setContentView(R.layout.settings)
        findViewById<View>(R.id.page).setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val settings = Settings(this)
        mapOf(
            R.id.vibration to Settings.Switch.VIBRATION,
            R.id.sound to Settings.Switch.SOUND,
            R.id.key_popup to Settings.Switch.KEY_POPUP,
            R.id.adapt to Settings.Switch.ADAPT,
        ).forEach { (id, switch) ->
            findViewById<Switch>(id).run {
                isChecked = settings[switch]
                setOnCheckedChangeListener { _, on -> settings[switch] = on }
            }
        }

        val version = packageManager.getPackageInfo(packageName, 0).versionName
        findViewById<TextView>(R.id.version).text = getString(R.string.version, version)
        val licences = findViewById<TextView>(R.id.licences)
        findViewById<View>(R.id.show_licences).setOnClickListener {
            it.visibility = View.GONE
            licences.visibility = View.VISIBLE
            licences.text = listOf("NOTICE", "LICENSE", "LICENSE-Apache-2.0").joinToString("\n\n") { name ->
                assets.open(name).bufferedReader().use { text -> text.readText() }
            }
        }
    }
}
