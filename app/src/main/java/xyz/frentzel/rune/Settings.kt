// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager

/**
 * The switches and what [Aim] learned, which are all Rune ever saves. In device-protected storage, so
 * that they also hold on the lock screen before the first unlock; the user's own words only after it.
 */
class Settings(private val context: Context) {
    private val saved = context.createDeviceProtectedStorageContext().getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Locked until the first unlock. */
    private val savedWords: SharedPreferences?
        get() = if (context.getSystemService(UserManager::class.java).isUserUnlocked) context.getSharedPreferences("words", Context.MODE_PRIVATE) else null

    enum class Switch(val key: String, val default: Boolean = false) {
        VIBRATION("vibration"), SOUND("sound"), KEY_POPUP("key_popup"), ADAPT("adapt", true)
    }

    operator fun get(switch: Switch) = saved.getBoolean(switch.key, switch.default)

    /** Turning [Switch.ADAPT] off also forgets what was learned. */
    operator fun set(switch: Switch, on: Boolean) {
        saved.edit().putBoolean(switch.key, on).apply()
        if (switch == Switch.ADAPT && !on) {
            forgotten++
            saved.edit().apply { for (landscape in listOf(true, false)) remove(middle(landscape)).remove(edges(landscape)) }.apply()
            savedWords?.edit()?.clear()?.apply()
        }
    }

    /** Thumbs reach differently in [landscape]. */
    fun aim(landscape: Boolean, words: () -> Words?) = Aim(
        saved.getFloat(middle(landscape), 0f),
        saved.getFloat(edges(landscape), Aim.START),
        OwnWords(savedWords?.run { getString(OWN, "") }),
        words,
    )

    fun save(aim: Aim, landscape: Boolean) {
        saved.edit().putFloat(middle(landscape), aim.middle).putFloat(edges(landscape), aim.edges).apply()
        if (aim.own.complete) savedWords?.edit()?.putString(OWN, aim.own.toString())?.apply()
    }

    companion object {
        private const val OWN = "own"
        private fun middle(landscape: Boolean) = if (landscape) "aim_middle_landscape" else "aim_middle"
        private fun edges(landscape: Boolean) = if (landscape) "aim_edges_landscape" else "aim_edges"

        /** Grows each time everything learned is forgotten: what the keyboard still holds is not to be saved again. */
        var forgotten = 0
            private set
    }
}
