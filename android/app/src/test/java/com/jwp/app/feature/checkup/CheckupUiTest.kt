package com.jwp.app.feature.checkup

import com.jwp.app.feature.checkup.list.CheckupRow
import com.jwp.app.feature.checkup.list.balancesToConfirm
import com.jwp.app.feature.checkup.list.readBalance
import com.jwp.app.feature.reminders.schedule.NotificationRules
import com.jwp.app.feature.settings.notifications.NotificationPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.Account
import uniffi.jwp_core.AccountKind

class CheckupUiTest {
    /** Thay cho hàm đọc số của lõi: chỉ số nguyên dương. */
    private val parse: (String) -> Long = { it.replace(".", "").toLong() }

    @Test
    fun `doc so du ke ca so 0 va so am`() {
        assertEquals(0L, readBalance("0", parse))
        assertEquals(1_500L, readBalance(" 1.500 ", parse))
        assertEquals(-200L, readBalance("-200", parse))
        assertNull(readBalance("", parse))
        assertNull(readBalance("-", parse))
        assertNull(readBalance("abc", parse))
    }

    private fun account(id: Long, balance: Long) = Account(
        id = id, name = "A$id", kind = AccountKind.CASH, initialBalance = 0, balance = balance, color = null,
        includeInTotal = true, archived = false, creditLimit = null, statementDay = null, dueDay = null,
        paymentAccountId = null, icon = null,
    )

    @Test
    fun `chi gui vi da nhap va khac so trong app`() {
        val rows = listOf(
            CheckupRow(account(1, 100)),
            CheckupRow(account(2, 100), text = "100", real = 100),
            CheckupRow(account(3, 100), text = "80", real = 80),
            CheckupRow(account(4, 100), text = "0", real = 0),
        )
        assertEquals(listOf(3L to 80L, 4L to 0L), balancesToConfirm(rows).map { it.accountId to it.realBalance })
    }

    @Test
    fun `thong bao doi chieu nhieu nhat moi tuan mot lan va tat duoc`() {
        val prefs = NotificationPrefs()
        assertTrue(NotificationRules.checkupNoticeDue(prefs, due = true, todayEpochDay = 100, lastSentEpochDay = null))
        assertFalse(NotificationRules.checkupNoticeDue(prefs, due = true, todayEpochDay = 100, lastSentEpochDay = 94))
        assertTrue(NotificationRules.checkupNoticeDue(prefs, due = true, todayEpochDay = 100, lastSentEpochDay = 93))
        assertFalse(NotificationRules.checkupNoticeDue(prefs, due = false, todayEpochDay = 100, lastSentEpochDay = null))
        assertFalse(NotificationRules.checkupNoticeDue(prefs.copy(reconcile = false), true, 100, null))
        assertFalse(NotificationRules.checkupNoticeDue(prefs.copy(enabled = false), true, 100, null))
    }
}
