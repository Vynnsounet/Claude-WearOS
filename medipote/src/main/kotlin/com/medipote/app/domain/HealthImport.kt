package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.MeasureType
import com.medipote.app.data.Measurement
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** One reading found in Health Connect, already reduced to what MédiPote keeps. */
data class HcReading(
    val type: MeasureType,
    /** Stable: the same reading imported twice is recorded once. */
    val id: String,
    val at: Instant,
    val value: Double,
    val value2: Double? = null,
)

/** One night's sleep session as Health Connect gives it, reduced to what MédiPote keeps. */
data class HcSleep(
    val id: String,
    val start: Instant,
    val end: Instant,
    /** The moment the first "asleep" stage begins, when the watch gives stages. */
    val firstAsleep: Instant? = null,
    /** Awake periods (start, end) inside the session, when the watch gives stages. */
    val awake: List<Pair<Instant, Instant>> = emptyList(),
    /** Light, deep and REM phases, when the watch gives them. */
    val stages: List<HcStage> = emptyList(),
)

data class HcStage(val type: com.medipote.app.data.SleepStageType, val start: Instant, val end: Instant)

/** Turns what the watch's health app shared with Health Connect into measurements. Pure: no Android here. */
object HealthImport {
    const val NOTE = "Health Connect"
    /** Heart rate arrives by the thousand: every reading is kept, at most one per minute (the average of that minute). */
    private const val OLD_HEART_PREFIX = "hc-hr-"
    private const val HOURLY_PREFIX = "hc-hr1-"
    private const val MINUTE_PREFIX = "hc-hr2-"

    /** Minute-by-minute detail is kept for this many days; older readings are kept as the average of each hour. */
    const val DETAIL_DAYS = 14L

    fun heartRateReadings(samples: List<Pair<Instant, Long>>): List<HcReading> =
        samples
            .filter { (_, bpm) -> bpm in MeasureType.HEART_RATE.min.toLong()..MeasureType.HEART_RATE.max.toLong() }
            .groupBy { (time, _) -> Math.floorDiv(time.epochSecond, 60L) }
            .map { (minute, group) ->
                HcReading(
                    MeasureType.HEART_RATE, "$MINUTE_PREFIX$minute", group.maxOf { it.first },
                    Math.round(group.map { it.second }.average()).toDouble(),
                )
            }
            .sortedBy { it.at }

    /** Hourly averages (used for the older readings, and by earlier versions). */
    fun heartRateBlocks(samples: List<Pair<Instant, Long>>, zone: ZoneId): List<HcReading> {
        val block = 3600L
        return samples
            .filter { (_, bpm) -> bpm in MeasureType.HEART_RATE.min.toLong()..MeasureType.HEART_RATE.max.toLong() }
            .groupBy { (time, _) -> Math.floorDiv(time.epochSecond + zone.rules.getOffset(time).totalSeconds, block) }
            .map { (key, group) ->
                val last = group.maxOf { it.first }
                HcReading(
                    MeasureType.HEART_RATE, "$HOURLY_PREFIX$key", last,
                    Math.round(group.map { it.second }.average()).toDouble(),
                )
            }
            .sortedBy { it.at }
    }

    private fun isImportedHeart(m: Measurement) = m.type == MeasureType.HEART_RATE && m.notes == NOTE

    /** Readings older than [DETAIL_DAYS] days are replaced by the average of each hour, so the data never grows without end. */
    fun compactHeartRate(state: AppState, now: LocalDateTime): AppState {
        val limit = now.minusDays(DETAIL_DAYS)
        val old = state.measurements.filter { isImportedHeart(it) && it.id.startsWith(MINUTE_PREFIX) && it.at.isBefore(limit) }
        if (old.isEmpty()) return state
        val hourly = old.groupBy { it.at.truncatedTo(java.time.temporal.ChronoUnit.HOURS) }.map { (hour, group) ->
            Measurement(
                "$HOURLY_PREFIX${hour.toEpochSecond(ZoneOffset.UTC) / 3600}", MeasureType.HEART_RATE, group.maxOf { it.at },
                Math.round(group.map { it.value }.average()).toDouble(), notes = NOTE,
            )
        }
        val gone = old.map { it.id }.toHashSet()
        val existing = state.measurements.filterNot { it.id in gone }
        val have = existing.map { it.id }.toHashSet()
        return state.copy(measurements = (existing + hourly.filter { it.id !in have }).sortedByDescending { it.at })
    }

    /** Adds the readings that are new, switches their measure on in the app, and returns how many were added. */
    fun merge(state: AppState, readings: List<HcReading>, zone: ZoneId): Pair<AppState, Int> {
        // Minute readings replace the hourly and 4-hour ones of earlier versions, over the period they cover.
        val hearts = readings.filter { it.type == MeasureType.HEART_RATE && it.id.startsWith(MINUTE_PREFIX) }
        val from = hearts.minOfOrNull { LocalDateTime.ofInstant(it.at, zone).truncatedTo(java.time.temporal.ChronoUnit.HOURS) }
        val cleaned = if (from == null) state else state.copy(
            measurements = state.measurements.filterNot {
                (it.id.startsWith(OLD_HEART_PREFIX) || it.id.startsWith(HOURLY_PREFIX)) && !it.at.isBefore(from)
            },
        )
        val known = cleaned.measurements.map { it.id }.toHashSet()
        val fresh = readings.filter { it.id !in known && valid(it) }.distinctBy { it.id }
        if (fresh.isEmpty()) return cleaned to 0
        // One pass, one sort: thousands of readings must not cost thousands of sorts.
        val added = fresh.map { r ->
            val scale = Math.pow(10.0, r.type.decimals.toDouble())
            Measurement(
                r.id, r.type, LocalDateTime.ofInstant(r.at, zone), Math.round(r.value * scale) / scale,
                r.value2?.let { Math.round(it).toDouble() }, notes = NOTE,
            )
        }
        val result = cleaned.copy(measurements = (cleaned.measurements + added).sortedByDescending { it.at })
        val types = fresh.map { it.type }.toSet()
        return result.copy(settings = result.settings.copy(measures = result.settings.measures + types)) to fresh.size
    }

    /** A session shorter than this is a nap, not a night: it is left out. */
    const val MIN_NIGHT_MINUTES = 3 * 60
    private const val MAX_AWAKENINGS = 10
    private const val MIN_AWAKENING_MINUTES = 3

    /**
     * Adds the nights that are new. A night already there (typed by hand, or imported before) is never touched:
     * one night per morning, the longest session of that morning. Imported nights earn no points.
     */
    fun mergeSleep(state: AppState, sessions: List<HcSleep>, zone: ZoneId): Pair<AppState, Int> {
        val known = state.sleep.map { it.date }.toHashSet()
        // A night imported by an earlier version has no phases yet: add them, and nothing else (never a night typed by hand).
        val stagesByDate = sessions
            .filter { java.time.Duration.between(it.start, it.end).toMinutes() >= MIN_NIGHT_MINUTES && it.stages.isNotEmpty() }
            .groupBy { LocalDateTime.ofInstant(it.end, zone).toLocalDate() }
            .mapValues { (_, group) -> group.maxBy { java.time.Duration.between(it.start, it.end) } }
        val enriched = state.sleep.map { n ->
            val s = stagesByDate[n.date]
            if (s != null && n.notes == NOTE && n.stages.isEmpty()) n.copy(stages = stagesOf(s, n.bedtime, n.wakeTime, zone)) else n
        }
        val base = if (enriched == state.sleep) state else state.copy(sleep = enriched)
        val nights = sessions
            .filter { java.time.Duration.between(it.start, it.end).toMinutes() >= MIN_NIGHT_MINUTES }
            .groupBy { LocalDateTime.ofInstant(it.end, zone).toLocalDate() }
            .filterKeys { it !in known }
            .map { (date, group) -> night(date, group.maxBy { java.time.Duration.between(it.start, it.end) }, zone) }
        if (nights.isEmpty()) return base to 0
        return base.copy(sleep = (base.sleep + nights).sortedByDescending { it.date }) to nights.size
    }

    /** The phases of a session, cut to the night, in order. */
    private fun stagesOf(s: HcSleep, bedtime: LocalDateTime, wake: LocalDateTime, zone: ZoneId): List<com.medipote.app.data.SleepStage> =
        s.stages
            .map { com.medipote.app.data.SleepStage(it.type, LocalDateTime.ofInstant(it.start, zone), LocalDateTime.ofInstant(it.end, zone)) }
            .map { it.copy(start = maxOf(it.start, bedtime), end = minOf(it.end, wake)) }
            .filter { it.end.isAfter(it.start) }
            .sortedBy { it.start }

    private fun night(date: java.time.LocalDate, s: HcSleep, zone: ZoneId): com.medipote.app.data.SleepNight {
        val bedtime = LocalDateTime.ofInstant(s.start, zone)
        val wake = LocalDateTime.ofInstant(s.end, zone)
        val latency = s.firstAsleep?.let { java.time.Duration.between(s.start, it).toMinutes().toInt().coerceIn(0, 120) } ?: 15
        val awakenings = s.awake
            .filter { (from, to) -> from.isAfter(s.start.plusSeconds(latency * 60L)) && to.isBefore(s.end) }
            .map { (from, to) -> com.medipote.app.data.Awakening(LocalDateTime.ofInstant(from, zone), java.time.Duration.between(from, to).toMinutes().toInt()) }
            .filter { it.minutes >= MIN_AWAKENING_MINUTES }
            .take(MAX_AWAKENINGS)
        return com.medipote.app.data.SleepNight(date = date, bedtime = bedtime, latencyMinutes = latency, wakeTime = wake, awakenings = awakenings, notes = NOTE, stages = stagesOf(s, bedtime, wake, zone))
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
