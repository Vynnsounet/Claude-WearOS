package com.medipote.app

import com.medipote.app.data.AppState
import com.medipote.app.data.MeasureType
import com.medipote.app.data.Measurement
import com.medipote.app.domain.Level
import com.medipote.app.domain.Measures
import com.medipote.app.domain.Understand
import com.medipote.app.wear.WatchBridge
import com.medipote.sync.WatchAction
import org.junit.Assert.assertFalse
import java.time.LocalDate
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
}
