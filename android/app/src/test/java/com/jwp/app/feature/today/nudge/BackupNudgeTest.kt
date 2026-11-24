package com.jwp.app.feature.today.nudge

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupNudgeTest {
    private val now = 1_800_000_000_000L

    @Test
    fun `nhac khi chua bat tu sao luu va da co du lieu`() {
        assertTrue(shouldNudgeBackup(null, NUDGE_MIN_TRANSACTIONS, null, now))
        assertTrue(shouldNudgeBackup("", 500, null, now))
    }

    @Test
    fun `khong nhac khi da chon thu muc`() {
        assertFalse(shouldNudgeBackup("content://tree/backup", 500, null, now))
    }

    @Test
    fun `khong nhac khi du lieu con it`() {
        assertFalse(shouldNudgeBackup(null, NUDGE_MIN_TRANSACTIONS - 1, null, now))
    }

    @Test
    fun `de sau thi im lang den khi het han`() {
        assertFalse(shouldNudgeBackup(null, 50, now + 1, now))
        assertTrue(shouldNudgeBackup(null, 50, now, now))
        assertTrue(shouldNudgeBackup(null, 50, now - 1, now))
    }
}
