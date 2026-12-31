/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) HeliBoard contributors
 * Copyright (C) 2026 Rune Board contributors
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package xyz.frentzel.rune

import android.text.InputType
import android.view.inputmethod.EditorInfo

/** What the app says about the text field being typed in. */
class Field(info: EditorInfo) {
    enum class Kind { TEXT, URL, EMAIL, NUMBER, DATE, TIME, DATETIME, PHONE }

    val inputType = info.inputType

    /** A password, hidden as it is typed. */
    val isSecret = when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_TEXT -> inputType and InputType.TYPE_MASK_VARIATION in
            listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
        InputType.TYPE_CLASS_NUMBER -> inputType and InputType.TYPE_MASK_VARIATION == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        else -> false
    }

    /** Private browsing, say. */
    val forbidsLearning = info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0

    /** The app wants key presses, not text: a terminal, or no text field at all. */
    val wantsKeyEvents = inputType == InputType.TYPE_NULL

    val kind = when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER -> Kind.NUMBER
        InputType.TYPE_CLASS_PHONE -> Kind.PHONE
        InputType.TYPE_CLASS_DATETIME -> when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_DATETIME_VARIATION_DATE -> Kind.DATE
            InputType.TYPE_DATETIME_VARIATION_TIME -> Kind.TIME
            else -> Kind.DATETIME
        }
        InputType.TYPE_CLASS_TEXT -> when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_URI -> Kind.URL
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> Kind.EMAIL
            else -> Kind.TEXT
        }
        else -> Kind.TEXT
    }

    /** Digits only, on wide keys. */
    val isPad = kind != Kind.TEXT && kind != Kind.URL && kind != Kind.EMAIL

    // Pixel's launcher asks for a new line in its search box, yet searches on the action.
    private val newLine = info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0 && info.packageName != PIXEL_LAUNCHER

    private val isText = inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT

    /** Every letter is a capital. The same bit means something else for a number. */
    val allCapitals = isText && inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0

    /** Whether the app asks for any automatic capitals. */
    val wantsCapitals = isText && inputType and CAPITALS != 0

    /** The app's own text for the Enter key, with the action it stands for. */
    val actionLabel: String? = info.actionLabel?.toString()?.takeIf { !newLine }

    /** What Enter does, or null where it makes a new line. */
    val action: Int? = when {
        newLine -> null
        actionLabel != null -> info.actionId
        // Unspecified still counts as an action: the app handles one and didn't say which.
        else -> (info.imeOptions and EditorInfo.IME_MASK_ACTION).takeIf { it != EditorInfo.IME_ACTION_NONE }
    }

    val enterIcon = when (if (actionLabel == null) action else null) {
        EditorInfo.IME_ACTION_GO -> R.drawable.key_go
        EditorInfo.IME_ACTION_SEARCH -> R.drawable.key_search
        EditorInfo.IME_ACTION_SEND -> R.drawable.key_send
        EditorInfo.IME_ACTION_NEXT -> R.drawable.key_next
        EditorInfo.IME_ACTION_DONE -> R.drawable.key_done
        EditorInfo.IME_ACTION_PREVIOUS -> R.drawable.key_previous
        else -> R.drawable.key_enter
    }

    /** A long press on Enter moves between fields, where Enter itself doesn't. */
    val offersNext = info.imeOptions and EditorInfo.IME_FLAG_NAVIGATE_NEXT != 0 && action != EditorInfo.IME_ACTION_NEXT
    val offersPrevious = info.imeOptions and EditorInfo.IME_FLAG_NAVIGATE_PREVIOUS != 0 && action != EditorInfo.IME_ACTION_PREVIOUS

    private companion object {
        const val PIXEL_LAUNCHER = "com.google.android.apps.nexuslauncher"

        const val CAPITALS = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
}
