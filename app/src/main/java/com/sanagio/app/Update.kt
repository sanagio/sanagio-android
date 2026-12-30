package com.sanagio.app

import java.io.File

/**
 * What came of looking for a newer version of the app. Only the website's
 * edition looks (Updater, src/site); an edition that gets its updates from
 * where it was installed says ELSEWHERE (Edition, src/fdroid).
 */
enum class UpdateOutcome { READY, NONE, NEWEST, UNREACHABLE, BROKEN, ELSEWHERE }

/** The outcome, and with READY the file to hand to Android's installer. */
class UpdateResult(val outcome: UpdateOutcome, val apk: File? = null)

object Bytes {
    /** Bytes in lower-case hex, the way checksums and hashes are written. */
    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
