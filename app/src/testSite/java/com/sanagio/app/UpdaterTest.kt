package com.sanagio.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private val sum = "ab".repeat(32)

    @Test
    fun aNoteIsTakenWhenItNamesAVersionAFileAndAChecksum() {
        assertTrue(Updater.valid(3, "food-diary-0.2.apk", sum, 2_636_700))
        assertFalse(Updater.valid(0, "food-diary-0.2.apk", sum, 2_636_700))
        assertFalse(Updater.valid(3, "food-diary-0.2.apk", "abc", 2_636_700))
        assertFalse(Updater.valid(3, "food-diary-0.2.apk", sum.uppercase(), 2_636_700))
        assertFalse(Updater.valid(3, "food-diary-0.2.apk", sum, 0))
        assertFalse(Updater.valid(3, "food-diary-0.2.apk", sum, 900L * 1024 * 1024))
    }

    @Test
    fun theFileIsOneOfTheFolderAndNothingElse() {
        for (bad in listOf("", "../food-diary.apk", "a/b.apk", "https://evil.test/x.apk", "food diary.apk", "food-diary.apk?x=1", "food-diary.zip", ".apk", "x.apk/..")) {
            assertFalse(bad, Updater.valid(3, bad, sum, 10))
        }
        assertTrue(Updater.valid(3, "FoodDiary_1.0-rc1.apk", sum, 10))
    }
}
