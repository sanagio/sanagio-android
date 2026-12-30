package com.sanagio.app

import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants

/**
 * What a moment in a page feels like under the finger: the page names the
 * moment (js/360-gestures.js, js/425-app-feel.js), the app answers with
 * the phone's own haptic for it. That needs no leave to vibrate, and it
 * follows what the member set for touch feedback on the phone.
 */
object Feel {
    /**
     * The phone's haptic for a moment, on an Android of version sdk. The
     * newer ones are numbers a phone before them does not know, so each is
     * chosen by the version the caller names (lint only knows the phone's
     * own).
     */
    @SuppressLint("InlinedApi")
    fun of(kind: String, sdk: Int): Int = when (kind) {
        // A tick set, a thing saved by one tap.
        "ok" -> if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        // Something refused.
        "no" -> if (sdk >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        // A line lifted to be moved.
        "lift" -> HapticFeedbackConstants.LONG_PRESS
        // A held line snapping from place to place.
        "snap" -> HapticFeedbackConstants.CLOCK_TICK
        // A threshold passed while swiping.
        else -> if (sdk >= 30) HapticFeedbackConstants.GESTURE_START else HapticFeedbackConstants.KEYBOARD_TAP
    }
}
