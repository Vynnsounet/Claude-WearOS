package com.medipote.app

import com.medipote.app.data.AppState
import com.medipote.app.data.MeasureType
import com.medipote.app.data.Measurement
import com.medipote.app.domain.Level
import com.medipote.app.domain.Measures
import com.medipote.app.domain.Understand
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
}
