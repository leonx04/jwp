package com.jwp.app.feature.reminders

import com.jwp.app.feature.reminders.schedule.ReminderTiming
import java.time.LocalTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderTimingTest {
    @Test
    fun `chua den gio nhac thi chua bao`() {
        assertFalse(ReminderTiming.isTimeReached("09:00", LocalTime.of(8, 59)))
    }

    @Test
    fun `dung gio va sau gio nhac thi bao`() {
        assertTrue(ReminderTiming.isTimeReached("09:00", LocalTime.of(9, 0)))
        assertTrue(ReminderTiming.isTimeReached("09:00", LocalTime.of(23, 59)))
    }

    @Test
    fun `gio sai dinh dang thi van bao de khong bo sot`() {
        assertTrue(ReminderTiming.isTimeReached("abc", LocalTime.of(0, 1)))
        assertTrue(ReminderTiming.isTimeReached("", LocalTime.of(0, 1)))
    }
}
