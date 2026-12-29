package com.zeus.tv.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    private val checker = UpdateChecker()

    @Test
    fun newerVersion_isDetected() {
        assertTrue(checker.isNewerVersion("v1.2", "1.1"))
        assertTrue(checker.isNewerVersion("v1.10", "1.9"))
        assertTrue(checker.isNewerVersion("1.0.1", "1.0"))
    }

    @Test
    fun sameOrOlderVersion_isNotNewer() {
        assertFalse(checker.isNewerVersion("v1.1", "1.1"))
        assertFalse(checker.isNewerVersion("v1.0", "1.1"))
        assertFalse(checker.isNewerVersion("v1.1-beta", "1.1"))
    }

    @Test
    fun invalidVersion_isNotNewer() {
        assertFalse(checker.isNewerVersion("", "1.1"))
        assertFalse(checker.isNewerVersion("v1.x", "1.1"))
    }
}
