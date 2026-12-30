package com.sanagio.app

import android.content.Context
import java.io.File

/**
 * The website's edition: the app that is downloaded from its server's
 * website and updates itself from there (Updater). The other edition
 * (src/fdroid) has this object without the updater behind it; everything
 * else of the app is the same code.
 */
object Edition {
    /** Whether the member has let the app install its updates already. */
    fun installs(c: Context): Boolean = try {
        c.packageManager.canRequestPackageInstalls()
    } catch (e: Exception) {
        false
    }

    /** Fetches a newer version from the server's website; not on the main thread. */
    fun fetch(c: Context, server: String, agent: String): UpdateResult =
        Updater.fetch(c, server, agent, BuildConfig.VERSION_CODE)

    /** Hands a fetched version to Android's installer. */
    fun install(c: Context, apk: File) = Updater.install(c, apk)
}
