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
