package com.jwp.app.feature.security

import com.jwp.app.feature.security.lock.LOCKOUT_MS
import com.jwp.app.feature.security.lock.LOCK_GRACE_MS
import com.jwp.app.feature.security.lock.LockPolicy
import com.jwp.app.feature.security.lock.MAX_ATTEMPTS
import com.jwp.app.feature.security.pin.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityTest {
    // Ít vòng lặp cho test chạy nhanh; định dạng và logic giống bản thật
    private val fastIterations = 1_000

    @Test
    fun `pin hop le la dung 6 chu so`() {
        assertTrue(PinHasher.isValid("123456"))
        assertFalse(PinHasher.isValid("12345"))
        assertFalse(PinHasher.isValid("1234567"))
        assertFalse(PinHasher.isValid("12a456"))
        assertFalse(PinHasher.isValid(""))
    }

    @Test
    fun `bam roi kiem tra dung va sai`() {
        val stored = PinHasher.hash("246810", fastIterations)
        assertTrue(PinHasher.verify("246810", stored))
        assertFalse(PinHasher.verify("246811", stored))
        assertFalse(stored.contains("246810"))
    }

    @Test
    fun `moi lan bam dung muoi khac nhau`() {
        assertNotEquals(PinHasher.hash("111111", fastIterations), PinHasher.hash("111111", fastIterations))
    }

    @Test
    fun `chuoi luu sai dinh dang thi khong khop va khong nem loi`() {
        assertFalse(PinHasher.verify("123456", ""))
        assertFalse(PinHasher.verify("123456", "abc"))
        assertFalse(PinHasher.verify("123456", "pbkdf2\$0\$AAAA\$AAAA"))
        assertFalse(PinHasher.verify("123456", "pbkdf2\$1000\$@@@\$@@@"))
    }

    @Test
    fun `khoa lai chi khi roi app du lau va dang bat khoa`() {
        assertFalse(LockPolicy.shouldRelock(enabled = false, backgroundedAt = 0L, now = 10 * LOCK_GRACE_MS))
        assertFalse(LockPolicy.shouldRelock(enabled = true, backgroundedAt = null, now = 10 * LOCK_GRACE_MS))
        assertFalse(LockPolicy.shouldRelock(enabled = true, backgroundedAt = 1_000L, now = 1_000L + LOCK_GRACE_MS - 1))
        assertTrue(LockPolicy.shouldRelock(enabled = true, backgroundedAt = 1_000L, now = 1_000L + LOCK_GRACE_MS))
    }

    @Test
    fun `sai qua so lan thi tam khoa o nhap`() {
        assertEquals(0L, LockPolicy.lockoutRemaining(MAX_ATTEMPTS - 1, lastFailureAt = 0L, now = 1L))
        assertEquals(LOCKOUT_MS - 5_000L, LockPolicy.lockoutRemaining(MAX_ATTEMPTS, lastFailureAt = 0L, now = 5_000L))
        assertEquals(0L, LockPolicy.lockoutRemaining(MAX_ATTEMPTS, lastFailureAt = 0L, now = LOCKOUT_MS + 1))
    }
}
