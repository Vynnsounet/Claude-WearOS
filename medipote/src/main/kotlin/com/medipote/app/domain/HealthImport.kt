package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.MeasureType
import com.medipote.app.data.Measurement
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** One reading found in Health Connect, already reduced to what MédiPote keeps. */
data class HcReading(
    val type: MeasureType,
    /** Stable: the same reading imported twice is recorded once. */
    val id: String,
    val at: Instant,
    val value: Double,
    val value2: Double? = null,
)

/** Turns what the watch's health app shared with Health Connect into measurements. Pure: no Android here. */
object HealthImport {
    const val NOTE = "Health Connect"
    const val HEART_BLOCK_HOURS = 4L

    /** Heart rate samples arrive by the thousand: kept as the average of each block of a few hours. */
    fun heartRateBlocks(samples: List<Pair<Instant, Long>>, zone: ZoneId): List<HcReading> {
        val block = HEART_BLOCK_HOURS * 3600
        return samples
            .filter { (_, bpm) -> bpm in MeasureType.HEART_RATE.min.toLong()..MeasureType.HEART_RATE.max.toLong() }
            .groupBy { (time, _) -> Math.floorDiv(time.epochSecond + zone.rules.getOffset(time).totalSeconds, block) }
            .map { (key, group) ->
                val last = group.maxOf { it.first }
                HcReading(
                    MeasureType.HEART_RATE, "hc-hr-$key", last,
                    Math.round(group.map { it.second }.average()).toDouble(),
                )
            }
            .sortedBy { it.at }
    }

    /** Adds the readings that are new, switches their measure on in the app, and returns how many were added. */
    fun merge(state: AppState, readings: List<HcReading>, zone: ZoneId): Pair<AppState, Int> {
        val known = state.measurements.map { it.id }.toHashSet()
        val fresh = readings.filter { it.id !in known && valid(it) }.distinctBy { it.id }
        if (fresh.isEmpty()) return state to 0
        var result = state
        for (r in fresh) {
            val at = LocalDateTime.ofInstant(r.at, zone)
            val scale = Math.pow(10.0, r.type.decimals.toDouble())
            result = Measures.save(
                result,
                Measurement(
                    r.id, r.type, at, Math.round(r.value * scale) / scale,
                    r.value2?.let { Math.round(it).toDouble() }, notes = NOTE,
                ),
            )
        }
        val types = fresh.map { it.type }.toSet()
        return result.copy(settings = result.settings.copy(measures = result.settings.measures + types)) to fresh.size
    }

    private fun valid(r: HcReading): Boolean {
        val t = r.type
        if (r.value < t.min || r.value > t.max) return false
        if (t == MeasureType.BLOOD_PRESSURE) {
            val dia = r.value2 ?: return false
            return dia in t.min..t.max && dia < r.value
        }
        return true
    }
}
