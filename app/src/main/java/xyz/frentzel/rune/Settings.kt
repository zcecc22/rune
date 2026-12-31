// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.content.Context
import android.content.SharedPreferences

/**
 * The three switches, which are all Rune ever saves. In device-protected storage, so that they
 * also hold on the lock screen before the first unlock.
 */
class Settings(context: Context) {
    private val saved: SharedPreferences =
        context.createDeviceProtectedStorageContext().getSharedPreferences("settings", Context.MODE_PRIVATE)

    enum class Switch(val key: String) { VIBRATION("vibration"), SOUND("sound"), KEY_POPUP("key_popup") }

    operator fun get(switch: Switch) = saved.getBoolean(switch.key, false)

    operator fun set(switch: Switch, on: Boolean) = saved.edit().putBoolean(switch.key, on).apply()
}
