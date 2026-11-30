package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.DayEndSettings
import com.medipote.app.data.DayEntry
import com.medipote.app.data.Drink
import com.medipote.app.data.QuietHours
import com.medipote.app.data.RitualSettings
import com.medipote.app.data.Settings
import com.medipote.app.data.SleepSettings
import com.medipote.app.domain.AppSearch
import com.medipote.app.domain.DayEnd
import com.medipote.app.domain.Pause
import com.medipote.app.notifications.AlarmKind
import com.medipote.app.notifications.ReminderPlanner
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.42: « Noter ma journée » and the single end-of-day reminder. */
class V42Test {
    private val day = LocalDate.of(2026, 12, 4)
    private fun at(h: Int, m: Int = 0, d: LocalDate = day): LocalDateTime = d.atTime(h, m)

    private fun state(dayEnd: Boolean, evening: Boolean = true, windDown: Boolean = true, entry: DayEntry? = null) = AppState(
        onboarded = true,
        journal = listOfNotNull(entry),
        settings = Settings(
            dayEnd = DayEndSettings(enabled = dayEnd, minute = 21 * 60),
            rituals = RitualSettings(eveningReminder = evening, eveningMinute = 21 * 60 + 30),
            sleep = SleepSettings(windDown = windDown, windDownMinute = 22 * 60),
        ),
    )

    @Test
    fun theDayListsEverythingThatCanBeNoted_andWhatIsAlreadyThere() {
        val s = AppState(journal = listOf(DayEntry(day, mental = 4)))
        val items = DayEnd.items(s, day).associateBy { it.key }
        assertEquals(listOf("night", "mood", "form", "water", "evening"), DayEnd.items(s, day).map { it.key })
        assertTrue(items.getValue("mood").done)
        assertFalse(items.getValue("form").done)
        assertFalse(items.getValue("water").done)
        assertEquals(listOf("forme", "eau", "soirée"), DayEnd.missing(s, day))
    }

    @Test
    fun theWaterShowsItsProgress() {
        val s = AppState(journal = listOf(DayEntry(day, drinks = listOf(Drink(at(10), 250)))))
        val water = DayEnd.items(s, day).first { it.key == "water" }
        assertTrue(water.done)
        assertTrue(water.summary!!.contains("250"))
    }

    @Test
    fun theReminderIsOffByDefault_andOldSavesLoad() {
        assertFalse(AppState().settings.dayEnd.enabled)
        val old = AppRepository.JSON.decodeFromString(AppState.serializer(), """{"onboarded":true}""")
        assertFalse(old.settings.dayEnd.enabled)
        assertTrue(ReminderPlanner.plan(state(false), at(10)).none { it.kind == AlarmKind.DAY_END })
    }

    @Test
    fun oneReminderReplacesTheEveningRitualAndTheWindDown() {
        val before = ReminderPlanner.plan(state(false), at(10))
        assertTrue(before.any { it.kind == AlarmKind.RITUAL })
        assertTrue(before.any { it.kind == AlarmKind.WIND_DOWN })
        val after = ReminderPlanner.plan(state(true), at(10))
        assertEquals(listOf(at(21), at(21, 0, day.plusDays(1))), after.filter { it.kind == AlarmKind.DAY_END }.map { it.time })
        assertTrue("the evening ritual is replaced", after.none { it.kind == AlarmKind.RITUAL })
        assertTrue("the wind-down is replaced", after.none { it.kind == AlarmKind.WIND_DOWN })
    }

    @Test
    fun theMorningRitualStays() {
        val s = state(true).let { it.copy(settings = it.settings.copy(rituals = it.settings.rituals.copy(morningReminder = true, morningMinute = 8 * 60))) }
        assertTrue(ReminderPlanner.plan(s, at(7)).any { it.kind == AlarmKind.RITUAL && it.time == at(8) })
    }

    @Test
    fun aDayAlreadyNotedGetsNoReminder_aPassedTimeNeither() {
        val noted = state(true, entry = DayEntry(day, mental = 3))
        assertEquals(listOf(at(21, 0, day.plusDays(1))), ReminderPlanner.plan(noted, at(10)).filter { it.kind == AlarmKind.DAY_END }.map { it.time })
        assertTrue(ReminderPlanner.plan(state(true), at(22)).none { it.kind == AlarmKind.DAY_END && it.time.toLocalDate() == day })
        assertNull(DayEnd.alarmAt(noted, day, at(10)))
    }

    @Test
    fun theTextAsksForWhatIsOpen_neverReproaches() {
        val none = AppState()
        assertEquals("Une minute pour ta journée : humeur, forme, eau…", DayEnd.reminderText(none, day))
        val all = AppState(journal = listOf(DayEntry(day, mental = 3, physical = 3, drinks = listOf(Drink(at(10), 250)))), evenings = mapOf(day.toString() to listOf("cafe")))
        assertEquals("Une minute pour ta journée, si tu veux.", DayEnd.reminderText(all, day))
    }

    @Test
    fun aPauseAndTheQuietHoursTreatItAsAGentleReminder() {
        assertTrue(Pause.silences(com.medipote.app.data.ReminderPause(), AlarmKind.DAY_END))
        val s = state(true).let { it.copy(settings = it.settings.copy(quiet = QuietHours(enabled = true, startHour = 20, endHour = 7))) }
        val ring = ReminderPlanner.plan(s, at(10)).filter { it.kind == AlarmKind.DAY_END }
        assertTrue("it waits for the end of the night", ring.all { it.time.hour == 7 })
    }

    @Test
    fun theDayIsFoundBySearch() {
        assertTrue(AppSearch.query(AppState(), "noter ma journée").any { it.id == "note_day" })
        assertTrue(AppSearch.query(AppState(), "fin de journée").any { it.id == "note_day" })
    }
}
