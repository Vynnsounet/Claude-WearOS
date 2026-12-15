package com.medipote.app

import com.medipote.app.data.AppState
import com.medipote.app.data.SleepNight
import com.medipote.app.data.SleepPhaseTotal
import com.medipote.app.data.SleepStageType
import com.medipote.app.domain.SleepPhases
import com.medipote.app.domain.Tone
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V59Test {
    private val today = LocalDate.of(2026, 12, 15)

    private fun night(daysAgo: Int, light: Int, deep: Int, rem: Int, hours: Int = 8, tags: List<String> = emptyList()): SleepNight {
        val d = today.minusDays(daysAgo.toLong())
        return SleepNight(
            date = d, bedtime = d.atTime(0, 0).minusHours(1), wakeTime = d.atTime(0, 0).plusHours(hours - 1L).plusMinutes(0), latencyMinutes = 0, tags = tags,
            phaseTotals = listOf(SleepPhaseTotal(SleepStageType.LIGHT, light), SleepPhaseTotal(SleepStageType.DEEP, deep), SleepPhaseTotal(SleepStageType.REM, rem)),
        )
    }

    private fun state(vararg n: SleepNight) = AppState(sleep = n.toList())

    @Test fun noPhasesNoReport() {
        assertNull(SleepPhases.report(AppState(), today, 7))
        assertTrue(SleepPhases.insights(AppState(), today).isEmpty())
    }

    @Test fun averagesAndShares() {
        val s = state(night(0, 240, 90, 90), night(1, 240, 90, 90))
        val r = SleepPhases.report(s, today, 7)!!
        assertEquals(2, r.count)
        assertEquals(90, r.minutes.getValue(SleepStageType.DEEP))
        assertEquals(21, r.share.getValue(SleepStageType.DEEP)) // 90 of 420
        assertEquals(0, SleepPhases.position(SleepStageType.DEEP, 18))
        assertEquals(-1, SleepPhases.position(SleepStageType.DEEP, 8))
        assertEquals(1, SleepPhases.position(SleepStageType.REM, 31))
    }

    @Test fun fewNightsOnlyGiveANoteNotAWarning() {
        val s = state(night(0, 400, 10, 10), night(1, 400, 10, 10))
        val out = SleepPhases.insights(s, today)
        assertTrue(out.none { it.tone == Tone.WARN })
    }

    @Test fun lastingLackOfDeepSleepWarnsDirectly() {
        val s = state(*(0..5).map { night(it, 330, 20, 100) }.toTypedArray())
        val out = SleepPhases.insights(s, today)
        assertTrue(out.any { it.tone == Tone.WARN && it.text.contains("Très peu de sommeil profond") && it.text.contains("médecin") })
    }

    @Test fun shortNightsWarn() {
        val s = state(*(0..5).map { night(it, 200, 60, 70, hours = 5) }.toTypedArray())
        assertTrue(SleepPhases.insights(s, today).any { it.tone == Tone.WARN && it.text.contains("Moins de 6 h") })
    }

    @Test fun usualPhasesAreGood() {
        val s = state(*(0..5).map { night(it, 250, 85, 100) }.toTypedArray())
        val out = SleepPhases.insights(s, today)
        assertTrue(out.any { it.tone == Tone.GOOD })
        assertTrue(out.none { it.tone == Tone.WARN })
        assertNotNull(SleepPhases.report(s, today, 30))
    }
}
