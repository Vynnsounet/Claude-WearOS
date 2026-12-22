package com.medipote.app

import com.medipote.app.data.AppState
import com.medipote.app.data.MeasureType
import com.medipote.app.data.Measurement
import com.medipote.app.domain.HcReading
import com.medipote.app.domain.HcSleep
import com.medipote.app.domain.HcStage
import com.medipote.app.data.SleepPhaseTotal
import com.medipote.app.data.SleepStageType
import com.medipote.app.domain.PhaseText
import com.medipote.app.data.SleepNight
import com.medipote.app.domain.HealthImport
import com.medipote.app.domain.Level
import com.medipote.app.domain.Measures
import com.medipote.app.domain.Understand
import com.medipote.app.wear.WatchBridge
import com.medipote.sync.WatchAction
import org.junit.Assert.assertFalse
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.53: respiration rate joins blood pressure and heart rate among the measures. */
class V52Test {
    private val day = LocalDate.of(2027, 9, 14)
    private fun breath(value: Double, id: String = "r$value") = Measurement(id, MeasureType.RESPIRATION, day.atTime(8, 0), value)

    @Test
    fun theThreeMeasuresAreThere() {
        assertEquals("Pression artérielle", MeasureType.BLOOD_PRESSURE.label)
        assertEquals("Fréquence cardiaque", MeasureType.HEART_RATE.label)
        assertEquals("Respiration", MeasureType.RESPIRATION.label)
        assertEquals("brpm", MeasureType.RESPIRATION.unit)
    }

    @Test
    fun respirationIsAssessedAtRest() {
        assertEquals(Level.NORMAL, Measures.assess(breath(16.0))!!.level)
        assertEquals(Level.NORMAL, Measures.assess(breath(12.0))!!.level)
        assertEquals(Level.NORMAL, Measures.assess(breath(20.0))!!.level)
        assertEquals(Level.HIGH, Measures.assess(breath(24.0))!!.level)
        assertEquals(Level.LOW, Measures.assess(breath(9.0))!!.level)
    }

    @Test
    fun respirationIsSavedAndReported() {
        var s = AppState()
        listOf(14.0, 16.0, 18.0).forEachIndexed { i, v -> s = Measures.save(s, breath(v, "r$i")) }
        assertEquals("16", MeasureType.RESPIRATION.format(16.0))
        val report = Measures.report(s, MeasureType.RESPIRATION, day, 7)
        assertEquals(3, report.count)
        assertEquals(16.0, report.average!!, 0.001)
        assertTrue(report.insights.any { it.text.contains("Respiration moyenne : 16") })
    }

    @Test
    fun anUnusualRespirationIsWorthAnAdviceToSeeSomeone() {
        val calm = Understand.scan(AppState(measurements = listOf(breath(16.0))), day)
        assertTrue(calm.none { it.key == "breath" })
        val fast = Understand.scan(AppState(measurements = listOf(breath(32.0))), day)
        assertNotNull(fast.firstOrNull { it.key == "breath" })
    }

    private fun at(h: Int, m: Int = 0) = day.atTime(h, m)

    @Test
    fun theWatchNotesRespirationAndPressure_andTurnsThemOnInTheApp() {
        var s = AppState(onboarded = true)
        assertFalse(MeasureType.RESPIRATION in s.settings.measures)
        s = WatchBridge.apply(s, WatchAction("1", WatchAction.RESPIRATION, at(9).toString(), value = 17.0), at(9, 5))
        val r = s.measurements.single { it.type == MeasureType.RESPIRATION }
        assertEquals(17.0, r.value, 0.0)
        assertEquals(WatchBridge.FROM_WATCH, r.notes)
        assertTrue(MeasureType.RESPIRATION in s.settings.measures)

        s = WatchBridge.apply(s, WatchAction("2", WatchAction.BLOOD_PRESSURE, at(9, 10).toString(), value = 128.0, value2 = 82.0), at(9, 15))
        val bp = s.measurements.single { it.type == MeasureType.BLOOD_PRESSURE }
        assertEquals(128.0, bp.value, 0.0)
        assertEquals(82.0, bp.value2!!, 0.0)
        assertTrue(MeasureType.BLOOD_PRESSURE in s.settings.measures)

        val snapshot = WatchBridge.snapshot(s, at(9, 20))
        assertEquals(17, snapshot.lastRespiration)
        assertEquals(128, snapshot.lastSystolic)
        assertEquals(82, snapshot.lastDiastolic)
    }

    @Test
    fun nonsenseFromTheWatchIsIgnored() {
        val s = AppState(onboarded = true)
        assertEquals(s, WatchBridge.apply(s, WatchAction("1", WatchAction.RESPIRATION, at(9).toString(), value = 500.0), at(9, 5)))
        // The small number must be smaller than the big one.
        assertEquals(s, WatchBridge.apply(s, WatchAction("2", WatchAction.BLOOD_PRESSURE, at(9).toString(), value = 80.0, value2 = 120.0), at(9, 5)))
        assertEquals(s, WatchBridge.apply(s, WatchAction("3", WatchAction.BLOOD_PRESSURE, at(9).toString(), value = 120.0), at(9, 5)))
    }

    private val utc = ZoneOffset.UTC
    private fun instant(h: Int, m: Int = 0) = day.atTime(h, m).toInstant(utc)

    @Test
    fun heartRateSamplesBecomeOneReadingPerHour() {
        val samples = listOf(
            instant(8, 0) to 70L, instant(8, 30) to 80L, // 8 h: 75
            instant(9, 59) to 90L, // 9 h: 90
            instant(12, 5) to 60L, instant(12, 50) to 64L, // 12 h: 62
            instant(14, 0) to 900L, // not a heart rate
        )
        val blocks = HealthImport.heartRateBlocks(samples, utc)
        assertEquals(listOf(75.0, 90.0, 62.0), blocks.map { it.value })
        assertEquals(3, blocks.map { it.id }.distinct().size)
    }

    @Test
    fun hourlyAveragesReplaceTheFourHourOnesOfEarlierVersions() {
        val old = Measurement("hc-hr-123", MeasureType.HEART_RATE, day.atTime(10, 0), 80.0, notes = HealthImport.NOTE)
        val before = Measurement("hc-hr-100", MeasureType.HEART_RATE, day.minusDays(3).atTime(10, 0), 70.0, notes = HealthImport.NOTE)
        val mine = Measurement("mine", MeasureType.HEART_RATE, day.atTime(9, 30), 66.0)
        val state = AppState(measurements = listOf(old, before, mine))
        val hourly = HealthImport.heartRateBlocks(listOf(instant(9, 10) to 70L, instant(10, 10) to 82L, instant(11, 5) to 78L), utc)
        val (merged, added) = HealthImport.merge(state, hourly, utc)
        assertEquals(3, added)
        val ids = merged.measurements.map { it.id }
        assertTrue("hc-hr-123" !in ids) // replaced, within the period read again
        assertTrue("hc-hr-100" in ids) // older than what was read: kept
        assertTrue("mine" in ids) // typed by hand: never touched
        // Reading the same hour again changes nothing.
        assertEquals(0, HealthImport.merge(merged, hourly, utc).second)
    }

    @Test
    fun whatHealthConnectSharesIsAddedOnce_andTurnsTheMeasuresOn() {
        val readings = listOf(
            HcReading(MeasureType.OXYGEN, "hc-spo2-a", instant(8), 97.0),
            HcReading(MeasureType.RESPIRATION, "hc-resp-a", instant(8, 5), 15.4),
            HcReading(MeasureType.BLOOD_PRESSURE, "hc-bp-a", instant(8, 10), 126.4, 81.2),
            HcReading(MeasureType.BLOOD_PRESSURE, "hc-bp-bad", instant(8, 20), 80.0, 120.0), // the small number is bigger: ignored
            HcReading(MeasureType.OXYGEN, "hc-spo2-nonsense", instant(8, 30), 12.0),
        )
        val (once, added) = HealthImport.merge(AppState(), readings, utc)
        assertEquals(3, added)
        assertEquals(97.0, once.measurements.single { it.type == MeasureType.OXYGEN }.value, 0.0)
        assertEquals(15.0, once.measurements.single { it.type == MeasureType.RESPIRATION }.value, 0.0)
        val bp = once.measurements.single { it.type == MeasureType.BLOOD_PRESSURE }
        assertEquals(126.0, bp.value, 0.0)
        assertEquals(81.0, bp.value2!!, 0.0)
        assertEquals(HealthImport.NOTE, bp.notes)
        assertEquals(day.atTime(8, 10), bp.at)
        assertTrue(setOf(MeasureType.OXYGEN, MeasureType.RESPIRATION, MeasureType.BLOOD_PRESSURE).all { it in once.settings.measures })
        // A second import of the same readings changes nothing.
        val (twice, again) = HealthImport.merge(once, readings, utc)
        assertEquals(0, again)
        assertEquals(once, twice)
    }

    @Test
    fun theTimeIsTheLocalOneOfThePhone() {
        val paris = java.time.ZoneId.of("Europe/Paris")
        val (s, _) = HealthImport.merge(AppState(), listOf(HcReading(MeasureType.OXYGEN, "o", Instant.parse("2027-09-14T06:00:00Z"), 96.0)), paris)
        assertEquals(day.atTime(8, 0), s.measurements.single().at)
    }

    @Test
    fun aNightFromTheWatchBecomesANightWithItsAwakenings() {
        // 23:00 to 7:00 the next morning, asleep at 23:20, awake 3:00 to 3:20 and 5:10 to 5:12 (too short to count).
        val start = day.minusDays(1).atTime(23, 0).toInstant(utc)
        val session = HcSleep(
            "hc-sleep-1", start, day.atTime(7, 0).toInstant(utc),
            firstAsleep = day.minusDays(1).atTime(23, 20).toInstant(utc),
            awake = listOf(day.atTime(3, 0).toInstant(utc) to day.atTime(3, 20).toInstant(utc), day.atTime(5, 10).toInstant(utc) to day.atTime(5, 12).toInstant(utc)),
        )
        val (s, n) = HealthImport.mergeSleep(AppState(), listOf(session), utc)
        assertEquals(1, n)
        val night = s.sleep.single()
        assertEquals(day, night.date)
        assertEquals(day.minusDays(1).atTime(23, 0), night.bedtime)
        assertEquals(day.atTime(7, 0), night.wakeTime)
        assertEquals(20, night.latencyMinutes)
        assertEquals(listOf(20), night.awakenings.map { it.minutes })
        assertEquals(HealthImport.NOTE, night.notes)
        // Imported again: nothing changes.
        assertEquals(0, HealthImport.mergeSleep(s, listOf(session), utc).second)
        // No points for an imported night.
        assertEquals(AppState().game, s.game)
    }

    @Test
    fun aNightTypedByHandIsNeverOverwritten_andANapIsNotANight() {
        val mine = SleepNight(date = day, bedtime = day.minusDays(1).atTime(22, 30), wakeTime = day.atTime(6, 30), quality = 4, notes = "bien dormi")
        val state = AppState(sleep = listOf(mine))
        val night = HcSleep("a", day.minusDays(1).atTime(23, 0).toInstant(utc), day.atTime(7, 0).toInstant(utc))
        assertEquals(state to 0, HealthImport.mergeSleep(state, listOf(night), utc))
        val nap = HcSleep("b", day.plusDays(1).atTime(14, 0).toInstant(utc), day.plusDays(1).atTime(15, 0).toInstant(utc))
        assertEquals(0, HealthImport.mergeSleep(AppState(), listOf(nap), utc).second)
    }

    @Test
    fun theLongestSessionOfAMorningIsTheNight() {
        val short = HcSleep("short", day.atTime(1, 0).toInstant(utc), day.atTime(4, 30).toInstant(utc))
        val long = HcSleep("long", day.minusDays(1).atTime(23, 0).toInstant(utc), day.atTime(5, 0).toInstant(utc).plusSeconds(3600 * 2))
        val (s, n) = HealthImport.mergeSleep(AppState(), listOf(short, long), utc)
        assertEquals(1, n)
        assertEquals(day.minusDays(1).atTime(23, 0), s.sleep.single().bedtime)
    }

    private fun stage(type: SleepStageType, from: Instant, to: Instant) = HcStage(type, from, to)

    @Test
    fun thePhasesOfTheNightComeWithIt_andAreCutToTheNight() {
        val bed = day.minusDays(1).atTime(23, 0).toInstant(utc)
        val wake = day.atTime(7, 0).toInstant(utc)
        val session = HcSleep(
            "s", bed, wake,
            stages = listOf(
                stage(SleepStageType.DEEP, day.minusDays(1).atTime(23, 30).toInstant(utc), day.atTime(0, 30).toInstant(utc)), // 60 min
                stage(SleepStageType.LIGHT, day.atTime(0, 30).toInstant(utc), day.atTime(2, 30).toInstant(utc)), // 120
                stage(SleepStageType.REM, day.atTime(2, 30).toInstant(utc), day.atTime(3, 30).toInstant(utc)), // 60
                stage(SleepStageType.LIGHT, day.atTime(6, 30).toInstant(utc), day.atTime(7, 30).toInstant(utc)), // cut to 30
            ),
        )
        val night = HealthImport.mergeSleep(AppState(), listOf(session), utc).first.sleep.single()
        assertTrue(night.staged)
        assertEquals(60, night.stageMinutes(SleepStageType.DEEP))
        assertEquals(150, night.stageMinutes(SleepStageType.LIGHT))
        assertEquals(60, night.stageMinutes(SleepStageType.REM))
        assertEquals(day.atTime(7, 0), night.stages.maxOf { it.end })
    }

    @Test
    fun aNightImportedBeforeGetsItsPhases_butANightTypedByHandNever() {
        val bed = day.minusDays(1).atTime(23, 0)
        val wake = day.atTime(7, 0)
        val imported = SleepNight(date = day, bedtime = bed, wakeTime = wake, notes = HealthImport.NOTE)
        val typed = SleepNight(date = day.minusDays(1), bedtime = bed.minusDays(1), wakeTime = wake.minusDays(1), notes = "mes notes")
        val withStages = { b: java.time.LocalDateTime, w: java.time.LocalDateTime ->
            HcSleep("x", b.toInstant(utc), w.toInstant(utc), stages = listOf(stage(SleepStageType.DEEP, b.plusHours(1).toInstant(utc), b.plusHours(2).toInstant(utc))))
        }
        val state = AppState(sleep = listOf(imported, typed))
        val (s, added) = HealthImport.mergeSleep(state, listOf(withStages(bed, wake), withStages(bed.minusDays(1), wake.minusDays(1))), utc)
        assertEquals(0, added)
        assertTrue(s.sleep.first { it.date == day }.staged)
        assertEquals(typed, s.sleep.first { it.date == day.minusDays(1) })
    }

    @Test
    fun oldSavesWithoutPhasesStillLoad() {
        val night = SleepNight(date = day, bedtime = day.atTime(0, 0), wakeTime = day.atTime(7, 0))
        assertTrue(night.stages.isEmpty())
        assertEquals(0, night.stageMinutes(SleepStageType.REM))
        assertTrue(!night.staged)
    }

    @Test
    fun theMobvoiStageListIsReadRowByRow() {
        val stages = "Stade de sommeil Recommander\n5%-10%\nÉveillé 5% 31min\nREM 5% -15% 25min\nSommeil léger 76% +16% 7h17min\nSommeil profond 14% -6% 1h20min\nEnregistrement des ronflements"
        assertEquals(
            mapOf(SleepStageType.REM to 25, SleepStageType.LIGHT to 437, SleepStageType.DEEP to 80),
            PhaseText.parseRows(stages),
        )
        // The graph screen has the total, the clock times and the legend, but no duration per phase: nothing is invented.
        val graph = "23:07 - 10:30\n9h 34min\nQualité du sommeil 72%\n23:07 10:30\nÉveillé REM Sommeil léger Sommeil profond"
        assertEquals(emptyMap<SleepStageType, Int>(), PhaseText.parseRows(graph))
        // Typed on one line still works.
        assertEquals(mapOf(SleepStageType.DEEP to 80), PhaseText.parseRows("Deep 1h20"))
    }

    @Test
    fun theTimeInEachPhaseIsReadFromTheTextOfAScreenshot() {
        val text = "Sommeil profond\n1 h 20 min\nSommeil léger\n3 h 10 min\nREM\n1 h 35 min\nÉveillé\n20 min"
        assertEquals(
            mapOf(SleepStageType.DEEP to 80, SleepStageType.LIGHT to 190, SleepStageType.REM to 95),
            PhaseText.parse(text),
        )
        // On one line, other spellings.
        assertEquals(
            mapOf(SleepStageType.DEEP to 80, SleepStageType.LIGHT to 190, SleepStageType.REM to 95),
            PhaseText.parse("Deep 1h20  Light 3h10  REM 1:35"),
        )
        // The value before its label.
        val before = PhaseText.parse("1 h 20 min Profond\n3 h 10 min Léger\n1 h 35 min Paradoxal")
        assertEquals(80, before[SleepStageType.DEEP])
        assertEquals(190, before[SleepStageType.LIGHT])
        assertEquals(95, before[SleepStageType.REM])
        // Hours alone, minutes alone.
        assertEquals(mapOf(SleepStageType.DEEP to 120, SleepStageType.REM to 45), PhaseText.parse("Sommeil profond 2 h\nSommeil paradoxal 45 min"))
        // Nothing to find.
        assertTrue(PhaseText.parse("Bonne nuit 😴 score 82").isEmpty())
        assertTrue(PhaseText.parse("").isEmpty())
    }

    @Test
    fun phasesNotedByHandCountLikeThoseOfAWatch() {
        val night = SleepNight(
            date = day, bedtime = day.minusDays(1).atTime(23, 0), wakeTime = day.atTime(7, 0),
            phaseTotals = listOf(SleepPhaseTotal(SleepStageType.DEEP, 80), SleepPhaseTotal(SleepStageType.LIGHT, 190), SleepPhaseTotal(SleepStageType.REM, 95)),
        )
        assertTrue(night.phased)
        assertTrue(!night.staged) // no timed phases: no hour-by-hour bar
        assertEquals(190, night.phaseMinutes(SleepStageType.LIGHT))
        // A night without sleep has no phases, whatever was typed.
        assertTrue(!night.copy(noSleep = true).phased)
        // Round trip through the save file.
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val back = json.decodeFromString(SleepNight.serializer(), json.encodeToString(SleepNight.serializer(), night))
        assertEquals(night, back)
    }
}
