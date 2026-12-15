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

    private val utc = java.time.ZoneOffset.UTC
    private fun at(h: Int, m: Int, sec: Int = 0) = today.atTime(h, m, sec).toInstant(utc)

    @Test fun everyHeartRateReadingIsKept_oneAtMostPerMinute() {
        val samples = listOf(
            at(8, 0, 5) to 70L, at(8, 0, 40) to 74L, // same minute: 72
            at(8, 1, 10) to 80L, at(8, 2, 0) to 90L, at(8, 3, 0) to 900L, // not a heart rate
        )
        val r = com.medipote.app.domain.HealthImport.heartRateReadings(samples)
        assertEquals(listOf(72.0, 80.0, 90.0), r.map { it.value })
        assertEquals(3, r.map { it.id }.distinct().size)
    }

    @Test fun minuteReadingsReplaceHourlyOnesAndAreNotAddedTwice() {
        val hourly = com.medipote.app.data.Measurement("hc-hr1-1", com.medipote.app.data.MeasureType.HEART_RATE, today.atTime(8, 30), 75.0, notes = "Health Connect")
        val mine = com.medipote.app.data.Measurement("mine", com.medipote.app.data.MeasureType.HEART_RATE, today.atTime(8, 15), 66.0)
        val minute = com.medipote.app.domain.HealthImport.heartRateReadings((0 until 120).map { at(8, 0).plusSeconds(it * 60L) to 70L + it % 5 })
        val (merged, added) = com.medipote.app.domain.HealthImport.merge(AppState(measurements = listOf(hourly, mine)), minute, utc)
        assertEquals(120, added)
        assertTrue(merged.measurements.none { it.id == "hc-hr1-1" })
        assertTrue(merged.measurements.any { it.id == "mine" })
        assertEquals(0, com.medipote.app.domain.HealthImport.merge(merged, minute, utc).second)
        // newest first
        assertTrue(merged.measurements.zipWithNext().all { (a, b) -> !a.at.isBefore(b.at) })
    }

    @Test fun oldMinuteReadingsBecomeHourlyAverages() {
        val old = (0 until 120).map { at(8, 0).plusSeconds(it * 60L) to 60L + it % 2 * 10 }
        val (merged, _) = com.medipote.app.domain.HealthImport.merge(AppState(), com.medipote.app.domain.HealthImport.heartRateReadings(old), utc)
        val later = today.plusDays(30).atTime(12, 0)
        val compact = com.medipote.app.domain.HealthImport.compactHeartRate(merged, later)
        assertEquals(2, compact.measurements.size) // two hours
        assertTrue(compact.measurements.all { it.id.startsWith("hc-hr1-") && it.value == 65.0 })
        // Recent readings stay as they are.
        assertEquals(120, com.medipote.app.domain.HealthImport.compactHeartRate(merged, today.atTime(23, 0)).measurements.size)
    }

    @Test fun aWatchPulseIsNotJudgedAsARestingPulseNorRaisesAConcern() {
        val watch = com.medipote.app.data.Measurement("hc-hr2-1", com.medipote.app.data.MeasureType.HEART_RATE, today.atTime(9, 0), 150.0, notes = "Health Connect")
        assertNull(com.medipote.app.domain.Measures.assess(watch))
        val s = AppState(measurements = listOf(watch))
        assertTrue(com.medipote.app.domain.Understand.scan(s, today).none { it.key == "pulse" })
        val mine = com.medipote.app.data.Measurement("m", com.medipote.app.data.MeasureType.HEART_RATE, today.atTime(8, 0), 150.0)
        assertTrue(com.medipote.app.domain.Understand.scan(AppState(measurements = listOf(watch, mine)), today).any { it.key == "pulse" })
    }

    @Test fun longSeriesAreThinnedForCharts() {
        val many = (0 until 2000).map { com.medipote.app.data.Measurement("x$it", com.medipote.app.data.MeasureType.HEART_RATE, today.atTime(0, 0).plusMinutes(it.toLong()), 70.0 + it % 3) }
        val thin = com.medipote.app.domain.Measures.forChart(many)
        assertTrue(thin.size <= 40)
        assertEquals(many.take(50), com.medipote.app.domain.Measures.forChart(many.take(50)))
    }
}
