package com.sanagio.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BytesTest {
    @Test
    fun aChecksumIsWrittenInLowerCaseHex() {
        assertEquals("000fa0ff", Bytes.hex(byteArrayOf(0, 15, -96, -1)))
    }
}
