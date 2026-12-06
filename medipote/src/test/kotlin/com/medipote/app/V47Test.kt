package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.DoseTime
import com.medipote.app.data.Settings
import com.medipote.app.data.TakeStatus
import com.medipote.app.data.Treatment
import com.medipote.app.domain.DoseState
import com.medipote.app.domain.Rules
import com.medipote.app.domain.Schedule
import com.medipote.app.notifications.AlarmKind
import com.medipote.app.notifications.ReminderPlanner
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.47: a window that crosses midnight (23:00 to 02:00): one dose, of the day it starts. */
class V47Test {
    private val day = LocalDate.of(2027, 6, 10)
    private fun at(h: Int, m: Int = 0, d: LocalDate = day): LocalDateTime = d.atTime(h, m)

    /** 23:00 to 02:00 the next day. */
    private val night = DoseTime(23 * 60, untilMinute = 26 * 60, remindEnd = true)

    private fun treatment(dose: DoseTime = night) = Treatment("t", name = "Du soir", doses = listOf(dose), startDate = day.minusDays(5))
    private fun state(dose: DoseTime = night) = AppState(onboarded = true, treatments = listOf(treatment(dose)), settings = Settings(notificationsEnabled = true))

    @Test
    fun aWindowCanCrossMidnight() {
        assertTrue(night.isWindow)
        assertTrue(night.endsNextDay)
        assertEquals("23:00–02:00", night.label)
        assertEquals("entre 23:00 et 02:00", night.whenText)
        assertEquals("02:00", night.untilLabel)
        assertEquals("02:00 (après minuit)", night.untilLabelFull)
        // a window of the day is unchanged
        val plain = DoseTime(10 * 60, untilMinute = 12 * 60)
        assertFalse(plain.endsNextDay)
        assertEquals("10:00–12:00", plain.label)
        assertEquals("12:00", plain.untilLabelFull)
        // a stray end at or before the start is still a fixed time, as before
        assertFalse(DoseTime(12 * 60, untilMinute = 10 * 60).isWindow)
        assertFalse(DoseTime(12 * 60, untilMinute = 12 * 60).isWindow)
    }

    @Test
    fun theWindowEndsTheNextDay() {
        val occ = Schedule.occurrencesOn(listOf(treatment()), day).single()
        assertEquals(at(23), occ.scheduled)
        assertEquals(at(2, 0, day.plusDays(1)), occ.windowEnd)
        // on time until 30 minutes after the end; given until 4 hours after it
        assertEquals(at(2, 30, day.plusDays(1)), occ.onTimeUntil)
        assertEquals(at(6, 0, day.plusDays(1)), occ.deadline)
    }

    @Test
    fun theDoseIsGiveableAfterMidnight_andItsStatesFollow() {
        val s = state()
        val logs = emptyMap<String, com.medipote.app.data.DoseLog>()
        fun item(now: LocalDateTime) = Schedule.itemsOn(s.treatments, logs, day, now).single()
        assertEquals(DoseState.UPCOMING, item(at(21)).state)
        assertEquals(DoseState.DUE, item(at(23, 20)).state)
        assertEquals(DoseState.DUE, item(at(1, 59, day.plusDays(1))).state)
        assertEquals(DoseState.DUE, item(at(2, 20, day.plusDays(1))).state)
        assertEquals(DoseState.OVERDUE, item(at(3, 0, day.plusDays(1))).state)
        assertEquals(DoseState.MISSED, item(at(6, 30, day.plusDays(1))).state)
        // after midnight, the home page still offers it: it is yesterday's dose
        val carried = Schedule.carriedOver(s.treatments, logs, at(0, 40, day.plusDays(1)))
        assertEquals(1, carried.size)
        assertTrue(carried.single().canGive)
        assertEquals(day, carried.single().occurrence.date)
    }

    @Test
    fun takenAfterMidnightInTheWindow_isOnTime() {
        val occ = Schedule.occurrencesOn(listOf(treatment()), day).single()
        assertEquals(TakeStatus.ON_TIME, Rules.statusFor(occ.scheduled, occ.windowEnd, at(1, 15, day.plusDays(1))))
        assertEquals(TakeStatus.ON_TIME, Rules.statusFor(occ.scheduled, occ.windowEnd, at(23, 40)))
        assertTrue(Rules.statusFor(occ.scheduled, occ.windowEnd, at(4, 0, day.plusDays(1))) != TakeStatus.ON_TIME)
    }

    @Test
    fun theRemindersFollowTheWindow() {
        val alarms = ReminderPlanner.plan(state(), at(22))
        assertTrue(alarms.any { it.kind == AlarmKind.DOSE && it.time == at(23) })
        // a quiet reminder 30 minutes before it closes: 01:30, the next day
        val end = alarms.single { it.kind == AlarmKind.WINDOW_END && it.time.toLocalDate() == day.plusDays(1) }
        assertEquals(at(1, 30, day.plusDays(1)), end.time)
        assertEquals(at(23).toString(), end.ref)
        // at 00:30 the dose of the evening before is still being planned for
        val after = ReminderPlanner.plan(state(), at(0, 30, day.plusDays(1)))
        assertTrue(after.any { it.kind == AlarmKind.WINDOW_END && it.time == at(1, 30, day.plusDays(1)) })
    }

    @Test
    fun oldSavesAndOtherWindowsAreUnchanged() {
        val json = """{"minuteOfDay":600,"untilMinute":720,"quantity":1.0}"""
        val d = AppRepository.JSON.decodeFromString(DoseTime.serializer(), json)
        assertTrue(d.isWindow)
        assertFalse(d.endsNextDay)
        val s = state(DoseTime(10 * 60, untilMinute = 12 * 60))
        val occ = Schedule.occurrencesOn(s.treatments, day).single()
        assertEquals(at(12), occ.windowEnd)
        assertNull(AppRepository.JSON.decodeFromString(DoseTime.serializer(), """{"minuteOfDay":480}""").untilMinute)
    }
}
