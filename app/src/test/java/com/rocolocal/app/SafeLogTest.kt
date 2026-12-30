package com.rocolocal.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeLogTest {
    @Test
    fun removesUrlQueriesAndCredentialShapedFields() {
        val cleaned = SafeLog.sanitize("GET https://17roco.qq.com/cgi-bin/login?token=secret&uin=123 Cookie: abc")
        assertFalse(cleaned.contains("secret"))
        assertFalse(cleaned.contains("123"))
        assertTrue(cleaned.contains("/[redacted]"))
    }
}
