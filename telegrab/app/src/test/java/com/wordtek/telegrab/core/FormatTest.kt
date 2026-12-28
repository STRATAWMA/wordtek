package com.wordtek.telegrab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {

    @Test
    fun `bytes use binary units`() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("512 B", formatBytes(512))
        assertTrue(formatBytes(1024).startsWith("1"))
        assertTrue(formatBytes(1024).endsWith("KB"))
        assertTrue(formatBytes(1024L * 1024).endsWith("MB"))
        assertTrue(formatBytes(1024L * 1024 * 1024).endsWith("GB"))
    }

    @Test
    fun `large values drop the decimal`() {
        // 50 MB should read "50 MB", not "50,0 MB".
        assertEquals("50 MB", formatBytes(50L * 1024 * 1024))
    }

    @Test
    fun `negative sizes are reported as negative`() {
        assertTrue(formatBytes(-2048).startsWith("-"))
    }

    @Test
    fun `durations switch unit at the right boundaries`() {
        assertEquals("45d", formatDuration(45))
        assertEquals("3m 20d", formatDuration(200))
        assertEquals("1j 00m", formatDuration(3600))
        assertEquals("2j 05m", formatDuration(7500))
    }

    @Test
    fun `eta needs both a remainder and a speed`() {
        assertNull(formatEta(remainingBytes = 0, bytesPerSecond = 100))
        assertNull(formatEta(remainingBytes = 100, bytesPerSecond = 0))
        assertEquals("10d", formatEta(remainingBytes = 1000, bytesPerSecond = 100))
    }

    @Test
    fun `speed shows a dash when nothing is moving`() {
        assertEquals("–", formatSpeed(0))
        assertTrue(formatSpeed(2048).endsWith("/dtk"))
    }
}
