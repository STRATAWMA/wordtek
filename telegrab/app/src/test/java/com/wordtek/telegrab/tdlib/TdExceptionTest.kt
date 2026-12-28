package com.wordtek.telegrab.tdlib

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Classification of the TDLib errors the client has to react to differently. */
class TdExceptionTest {

    @Test
    fun `a second setTdlibParameters is not a real failure`() {
        // Regression: this surfaced to the user as "Gagal menyambung" even though
        // TDLib was configured and the login flow could have carried on.
        val error = TdException(400, "Unexpected setTdlibParameters", "setTdlibParameters")
        assertTrue(error.isAlreadyApplied)
    }

    @Test
    fun `the already-applied check ignores letter case`() {
        assertTrue(TdException(400, "unexpected settdlibparameters").isAlreadyApplied)
    }

    @Test
    fun `other errors are still real failures`() {
        assertFalse(TdException(400, "PHONE_NUMBER_INVALID").isAlreadyApplied)
        assertFalse(TdException(500, "Internal server error").isAlreadyApplied)
        assertFalse(TdException(400, "").isAlreadyApplied)
    }

    @Test
    fun `flood wait reports how long to wait`() {
        assertEquals(42, TdException(429, "Too Many Requests: retry after 42").retryAfterSeconds)
    }

    @Test
    fun `a non flood error has no wait`() {
        assertNull(TdException(400, "PHONE_CODE_INVALID").retryAfterSeconds)
    }

    @Test
    fun `401 marks the session as unauthorized`() {
        assertTrue(TdException(401, "Unauthorized").isUnauthorized)
        assertFalse(TdException(400, "Unauthorized").isUnauthorized)
    }

    @Test
    fun `the message carries code and request for logs`() {
        val error = TdException(400, "Bad Request", "searchChatMessages")
        assertTrue(error.toString().contains("400"))
        assertTrue(error.toString().contains("searchChatMessages"))
    }
}
