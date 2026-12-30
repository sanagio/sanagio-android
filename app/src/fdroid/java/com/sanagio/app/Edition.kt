package com.sanagio.app

import android.content.Context
import java.io.File

/**
 * The edition for F-Droid and for whoever installs a release from the
 * public repository (with Obtainium, say): it fetches and installs nothing
 * itself, has no installer and asks for no leave to install. Its updates
 * come from where it was installed. The website's edition (src/site) has
 * this object with the updater behind it.
 */
object Edition {
    fun installs(@Suppress("UNUSED_PARAMETER") c: Context): Boolean = false

    fun fetch(
        @Suppress("UNUSED_PARAMETER") c: Context,
        @Suppress("UNUSED_PARAMETER") server: String,
        @Suppress("UNUSED_PARAMETER") agent: String,
    ): UpdateResult = UpdateResult(UpdateOutcome.ELSEWHERE)

    fun install(@Suppress("UNUSED_PARAMETER") c: Context, @Suppress("UNUSED_PARAMETER") apk: File) {}
}
