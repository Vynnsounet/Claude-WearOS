package com.medipote.app.domain

import com.medipote.app.data.AppState
import java.time.LocalDate
import java.time.LocalDateTime

/** One thing of the day that can be noted on the « Noter ma journée » page. */
data class DayItem(val key: String, val emoji: String, val label: String, val done: Boolean, val summary: String?)

/**
 * « Noter ma journée »: everything that can be noted about a day on one page, what is already there, and what the single
 * end-of-day reminder asks for. Pure: nothing is sent anywhere.
 */
object DayEnd {
    /** The things of [date], in the order of a day. */
    fun items(state: AppState, date: LocalDate): List<DayItem> {
        val e = state.entryFor(date)
        val ml = Water.ml(e, state.settings.water)
        val night = state.sleep.firstOrNull { it.date == date }
        val evening = state.evenings[date.toString()]
        return listOf(
            DayItem("night", "🌙", "Ma nuit", night != null, night?.let { Sleep.label(it) }),
            DayItem("mood", "😊", "Mon humeur", e.mental != null, null),
            DayItem("form", "💪", "Ma forme", e.physical != null, null),
            DayItem("water", "💧", "Mon eau", ml > 0, if (ml > 0) Water.progress(ml, Water.goalMl(state.settings.water)) else null),
            DayItem("evening", "🌆", "Ma soirée", evening != null, evening?.takeIf { it.isNotEmpty() }?.let { "${it.size} chose${if (it.size > 1) "s" else ""} notée${if (it.size > 1) "s" else ""}" }),
        )
    }

    /** What the reminder is about: the mood and the form, the two things a day really needs. */
    fun missing(state: AppState, date: LocalDate): List<String> =
        items(state, date).filter { !it.done && it.key in setOf("mood", "form", "evening", "water") }.map { it.label.removePrefix("Mon ").removePrefix("Ma ").lowercase() }

    /** The day is noted once its mood is. The reminder does not ring for a day already noted. */
    fun noted(state: AppState, date: LocalDate): Boolean = state.entryFor(date).mental != null

    /** The text of the reminder: what is still open, never a reproach. */
    fun reminderText(state: AppState, date: LocalDate): String {
        val open = missing(state, date)
        return if (open.isEmpty()) "Une minute pour ta journée, si tu veux."
        else "Une minute pour ta journée : ${open.take(3).joinToString(", ")}…"
    }

    /** The alarm time of the day [date], or null when the reminder is off, the time has passed, or the day is already noted. */
    fun alarmAt(state: AppState, date: LocalDate, now: LocalDateTime): LocalDateTime? {
        val d = state.settings.dayEnd
        if (!d.enabled) return null
        val t = date.atTime(d.minute / 60, d.minute % 60)
        return t.takeIf { it.isAfter(now) && !noted(state, date) }
    }
}
