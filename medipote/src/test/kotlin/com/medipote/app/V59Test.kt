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

    private fun minuteReading(i: Int, value: Double) =
        com.medipote.app.data.Measurement("hc-hr2-$i", com.medipote.app.data.MeasureType.HEART_RATE, today.atTime(8, 0).plusMinutes(i.toLong()), value, notes = "Health Connect")

    @Test fun heartRateIsOneAverageAnHour() {
        val samples = (0 until 120).map { at(8, 0).plusSeconds(it * 60L) to 70L + it % 2 * 10 } // 8 h and 9 h: 75 each
        val r = com.medipote.app.domain.HealthImport.heartRateBlocks(samples, utc)
        assertEquals(listOf(75.0, 75.0), r.map { it.value })
        assertTrue(r.all { it.id.startsWith("hc-hr1-") })
    }

    @Test fun theMinuteReadingsOfVersion161BecomeHourlyAverages() {
        val mine = com.medipote.app.data.Measurement("mine", com.medipote.app.data.MeasureType.HEART_RATE, today.atTime(8, 15), 66.0)
        val state = AppState(measurements = (0 until 120).map { minuteReading(it, 60.0 + it % 2 * 10) } + mine)
        val hourly = com.medipote.app.domain.HealthImport.hourlyHeartRate(state)
        assertEquals(3, hourly.measurements.size) // two hours + the one typed by hand
        assertTrue(hourly.measurements.filter { it.id != "mine" }.all { it.id.startsWith("hc-hr1-") && it.value == 65.0 })
        // The same hours read again from Health Connect land on the same ids: nothing is doubled.
        val reread = com.medipote.app.domain.HealthImport.heartRateBlocks((0 until 120).map { at(8, 0).plusSeconds(it * 60L) to 60L + it % 2 * 10 }, utc)
        assertEquals(0, com.medipote.app.domain.HealthImport.merge(hourly, reread, utc).second)
    }

    @Test fun anHourReadAgainWithMoreSamplesGetsItsNewAverage() {
        val first = com.medipote.app.domain.HealthImport.heartRateBlocks(listOf(at(8, 5) to 60L, at(8, 10) to 60L), utc)
        val (once, n) = com.medipote.app.domain.HealthImport.merge(AppState(), first, utc)
        assertEquals(1, n)
        val later = com.medipote.app.domain.HealthImport.heartRateBlocks(listOf(at(8, 5) to 60L, at(8, 10) to 60L, at(8, 50) to 90L, at(8, 55) to 90L), utc)
        val (twice, added) = com.medipote.app.domain.HealthImport.merge(once, later, utc)
        assertEquals(0, added) // not a new measure
        assertEquals(1, twice.measurements.size)
        assertEquals(75.0, twice.measurements.single().value, 0.0)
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

    @Test fun anAwakeningLastsFromTheWakeUpToTheTimeSleepStartedAgain() {
        assertEquals(17, com.medipote.app.domain.Sleep.awakeningMinutes(3 * 60 + 12, 3 * 60 + 29))
        assertEquals(30, com.medipote.app.domain.Sleep.awakeningMinutes(23 * 60 + 50, 20)) // past midnight
        assertEquals(1, com.medipote.app.domain.Sleep.awakeningMinutes(3 * 60, 3 * 60)) // never zero
    }

    @Test fun everyBreathingTechniqueHasAGoalARhythmAndAShortSessionLength() {
        val all = com.medipote.app.domain.Breathing.TECHNIQUES
        assertEquals(all.size, all.map { it.id }.distinct().size)
        assertTrue(all.all { it.pattern.cycleMillis in 4_000..30_000 && it.defaultMinutes in com.medipote.app.domain.Breathing.MINUTES })
        // Every goal has something to offer.
        assertTrue(com.medipote.app.domain.BreathGoal.entries.all { com.medipote.app.domain.Breathing.forGoal(it).isNotEmpty() })
        // Holding one's breath always comes with its caution; the breathless one tells when to call the 15.
        assertTrue(all.filter { it.pattern.holds }.all { !it.caution.isNullOrBlank() })
        assertTrue(com.medipote.app.domain.Breathing.technique("pursed")!!.caution!!.contains("15"))
        assertNull(com.medipote.app.domain.Breathing.technique("nope"))
    }

    @Test fun theSighHasAShortSecondBreathInAndTheCircleKeepsGrowing() {
        val sigh = com.medipote.app.domain.Breathing.technique("sigh")!!.pattern
        assertEquals(9_000L, sigh.cycleMillis)
        assertEquals(com.medipote.app.domain.BreathPhase.INHALE, sigh.at(0).phase)
        assertEquals(com.medipote.app.domain.BreathPhase.TOP_UP, sigh.at(2_500).phase)
        assertEquals(com.medipote.app.domain.BreathPhase.EXHALE, sigh.at(3_500).phase)
        // Empty at the start, 85 % after the first breath, full after the second, empty again after the breath out.
        fun fill(ms: Long) = com.medipote.app.domain.Breathing.fill(sigh, sigh.at(ms))
        assertEquals(0.55f, fill(0), 0.01f)
        assertEquals(0.85f, fill(1_999), 0.02f)
        assertEquals(1f, fill(2_999), 0.02f)
        assertEquals(0.55f, fill(8_999), 0.02f)
        assertTrue(fill(1_000) in 0.55f..0.85f)
    }

    @Test fun anyTechniqueEndsEmptyAndStartsEmpty() {
        for (t in com.medipote.app.domain.Breathing.TECHNIQUES) {
            val p = t.pattern
            assertEquals(0.55f, com.medipote.app.domain.Breathing.fill(p, p.at(0)), 0.01f)
            assertEquals(0.55f, com.medipote.app.domain.Breathing.fill(p, p.at(p.cycleMillis - 1)), 0.03f)
        }
    }

    @Test fun afterASessionTheWordsAreGentle_andTheBreathlessOnesKnowWhenToCall() {
        val pursed = com.medipote.app.domain.Breathing.technique("pursed")!!
        val calm = com.medipote.app.domain.Breathing.technique("calm")!!
        assertTrue(com.medipote.app.domain.Breathing.afterWords(pursed, com.medipote.app.domain.Breathing.Feeling.NOT_YET).contains("15"))
        assertTrue(!com.medipote.app.domain.Breathing.afterWords(calm, com.medipote.app.domain.Breathing.Feeling.NOT_YET).contains("15"))
    }

    @Test
    fun overlappingPhaseRecordsAreCountedOnlyOnce() {
        val bed = java.time.LocalDateTime.of(2026, 12, 26, 5, 34)
        val wake = bed.plusMinutes(444)
        fun st(t: SleepStageType, from: Int, to: Int) = com.medipote.app.data.SleepStage(t, bed.plusMinutes(from.toLong()), bed.plusMinutes(to.toLong()))
        // A watch that writes « light » over the whole night, then deep and REM inside it: the night is not 3 times as long.
        val night = SleepNight(
            date = LocalDate.of(2026, 12, 26), bedtime = bed, wakeTime = wake,
            stages = listOf(st(SleepStageType.LIGHT, 0, 444), st(SleepStageType.DEEP, 30, 100), st(SleepStageType.REM, 300, 384)),
        )
        assertEquals(70, night.phaseMinutes(SleepStageType.DEEP))
        assertEquals(84, night.phaseMinutes(SleepStageType.REM))
        assertEquals(444 - 70 - 84, night.phaseMinutes(SleepStageType.LIGHT))
        assertEquals(444, SleepStageType.entries.sumOf { night.phaseMinutes(it) })
        // The same record twice counts once.
        val twice = night.copy(stages = listOf(st(SleepStageType.DEEP, 0, 60), st(SleepStageType.DEEP, 0, 60)))
        assertEquals(60, twice.phaseMinutes(SleepStageType.DEEP))
        // Phases that follow each other are simply added.
        val plain = night.copy(stages = listOf(st(SleepStageType.LIGHT, 0, 100), st(SleepStageType.DEEP, 100, 150), st(SleepStageType.LIGHT, 150, 200)))
        assertEquals(150, plain.phaseMinutes(SleepStageType.LIGHT))
        assertEquals(50, plain.phaseMinutes(SleepStageType.DEEP))
    }
}
