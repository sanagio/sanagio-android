package com.sanagio.app

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.window.BackEvent
import android.window.OnBackAnimationCallback

/**
 * The back gesture as Android 14 tells of it: not only that it was made,
 * but how far the finger is while it is being made, so the page can go
 * with it (MainActivity). In a file of its own: an older Android never
 * loads it.
 */
/** What the gesture is told to: the activity, which moves the page. */
interface BackHost {
    fun backStarted()

    /** How far the gesture is, from 0 to 1. */
    fun backProgress(progress: Float)

    fun backCancelled()

    fun backDone()
}

@SuppressLint("UseRequiresApi") // that annotation is a library's; the one place that makes one asks the phone's version first
@TargetApi(34)
class BackSteps(private val host: BackHost) : OnBackAnimationCallback {
    override fun onBackStarted(backEvent: BackEvent) = host.backStarted()

    override fun onBackProgressed(backEvent: BackEvent) = host.backProgress(backEvent.progress.coerceIn(0f, 1f))

    override fun onBackCancelled() = host.backCancelled()

    override fun onBackInvoked() = host.backDone()
}
