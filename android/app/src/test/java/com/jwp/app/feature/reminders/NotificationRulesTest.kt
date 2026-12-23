package com.jwp.app.feature.reminders

import com.jwp.app.feature.reminders.schedule.NotificationRules
import com.jwp.app.feature.settings.notifications.NotificationPrefs
import java.time.LocalTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRulesTest {
    private fun quiet(start: String, end: String, on: Boolean = true) =
        NotificationPrefs(quiet = on, quietStart = start, quietEnd = end)

    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    @Test
    fun `gio yen lang qua nua dem`() {
        val prefs = quiet("22:00", "07:00")
        assertTrue(NotificationRules.isQuiet(prefs, t(23)))
        assertTrue(NotificationRules.isQuiet(prefs, t(0)))
        assertTrue(NotificationRules.isQuiet(prefs, t(6, 59)))
        assertTrue(NotificationRules.isQuiet(prefs, t(22)))
        assertFalse(NotificationRules.isQuiet(prefs, t(7)))
        assertFalse(NotificationRules.isQuiet(prefs, t(12)))
        assertFalse(NotificationRules.isQuiet(prefs, t(21, 59)))
    }

    @Test
    fun `gio yen lang trong cung ngay`() {
        val prefs = quiet("13:00", "14:30")
        assertTrue(NotificationRules.isQuiet(prefs, t(13)))
        assertTrue(NotificationRules.isQuiet(prefs, t(14, 29)))
        assertFalse(NotificationRules.isQuiet(prefs, t(14, 30)))
        assertFalse(NotificationRules.isQuiet(prefs, t(12, 59)))
    }

    @Test
    fun `tat hoac sai dinh dang thi khong yen lang`() {
        assertFalse(NotificationRules.isQuiet(quiet("22:00", "07:00", on = false), t(23)))
        assertFalse(NotificationRules.isQuiet(quiet("08:00", "08:00"), t(8)))
        assertFalse(NotificationRules.isQuiet(quiet("abc", "07:00"), t(23)))
        assertFalse(NotificationRules.isQuiet(quiet("22:00", "25:00"), t(23)))
    }

    private fun morning(time: String = "08:00", on: Boolean = true, enabled: Boolean = true) =
        NotificationPrefs(enabled = enabled, morning = on, morningTime = time)

    @Test
    fun `bao cao buoi sang chi gui mot lan moi ngay sau gio hen`() {
        val prefs = morning()
        assertFalse(NotificationRules.morningDue(prefs, t(7, 59), "2026-11-21", null))
        assertTrue(NotificationRules.morningDue(prefs, t(8), "2026-11-21", null))
        assertTrue(NotificationRules.morningDue(prefs, t(15), "2026-11-21", "2026-11-20"))
        assertFalse(NotificationRules.morningDue(prefs, t(15), "2026-11-21", "2026-11-21"))
    }

    @Test
    fun `bao cao buoi sang tat thi khong gui`() {
        assertFalse(NotificationRules.morningDue(morning(on = false), t(9), "2026-11-21", null))
        assertFalse(NotificationRules.morningDue(morning(enabled = false), t(9), "2026-11-21", null))
        assertFalse(NotificationRules.morningDue(morning(time = "xx"), t(9), "2026-11-21", null))
    }
}

class CreditNotifyTest {
    private fun credit(id: Long = 1, days: Long? = 3, remaining: Long = 500_000, due: String? = "2026-12-26") =
        uniffi.jwp_core.CreditStatus(
            accountId = id, accountName = "Thẻ", owed = remaining, creditLimit = null, available = null,
            utilizationPercent = null, highUtilization = false, statementCloseDate = null,
            statementAmount = remaining, statementIsCustom = false, paidSinceClose = 0,
            remainingDue = remaining, dueDate = due, daysToDue = days,
        )

    private fun pick(
        credits: List<uniffi.jwp_core.CreditStatus>,
        prefs: NotificationPrefs = NotificationPrefs(),
        hour: Int = 10,
        done: Set<String> = emptySet(),
    ) = NotificationRules.creditsToNotify(prefs, hour, "2026-12-23", credits, done)

    @Test
    fun remindsAtThreeOneAndZeroDaysOnly() {
        val out = pick(listOf(credit(1, 3), credit(2, 2), credit(3, 1), credit(4, 0), credit(5, 4)))
        org.junit.Assert.assertEquals(listOf(1L, 3L, 4L), out.map { it.accountId })
    }

    @Test
    fun overdueFollowsOverdueSwitch() {
        assertTrue(pick(listOf(credit(days = -2))).isNotEmpty())
        assertTrue(pick(listOf(credit(days = -2)), NotificationPrefs(overdue = false)).isEmpty())
    }

    @Test
    fun skipsPaidOrNoDueDateCredits() {
        assertTrue(pick(listOf(credit(remaining = 0), credit(days = null, due = null))).isEmpty())
    }

    @Test
    fun waitsUntilNineAndRespectsPaymentsSwitch() {
        assertTrue(pick(listOf(credit()), hour = 8).isEmpty())
        assertTrue(pick(listOf(credit()), NotificationPrefs(payments = false)).isEmpty())
    }

    @Test
    fun doesNotRepeatWithinTheSameDay() {
        val c = credit()
        val key = NotificationRules.creditKey("2026-12-23", c)
        assertTrue(pick(listOf(c), done = setOf(key)).isEmpty())
        assertTrue(pick(listOf(c), done = setOf(NotificationRules.creditKey("2026-12-22", c))).isNotEmpty())
    }
}

class CalendarGridTest {
    @Test
    fun gridShapeStartsOnMonday() {
        // 2026-12-01 là Thứ Ba → lệch 1 ô; 31 ngày + 1 = 32 ô → 5 hàng
        org.junit.Assert.assertEquals(1 to 5, com.jwp.app.feature.plan.calendar.monthGridShape(java.time.YearMonth.of(2026, 12)))
        // 2026-02 bắt đầu Chủ Nhật → lệch 6; 28 + 6 = 34 ô → 5 hàng
        org.junit.Assert.assertEquals(6 to 5, com.jwp.app.feature.plan.calendar.monthGridShape(java.time.YearMonth.of(2026, 2)))
        // 2026-06 bắt đầu Thứ Hai → lệch 0; 30 ngày → 5 hàng
        org.junit.Assert.assertEquals(0 to 5, com.jwp.app.feature.plan.calendar.monthGridShape(java.time.YearMonth.of(2026, 6)))
    }
}
