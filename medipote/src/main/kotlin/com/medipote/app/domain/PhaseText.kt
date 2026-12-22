package com.medipote.app.domain

import com.medipote.app.data.SleepStageType
import java.text.Normalizer

/**
 * Reads the time spent in each phase of sleep out of the text of a screenshot (the sleep screen of a watch's app).
 * Tolerant on purpose: the wording and layout differ from one app to another, and the person always checks the result.
 */
object PhaseText {
    private class Duration(val start: Int, val end: Int, val minutes: Int)
    private class Keyword(val type: SleepStageType, val start: Int, val end: Int)

    private val KEYWORDS = listOf(
        SleepStageType.DEEP to Regex("profond|deep"),
        SleepStageType.LIGHT to Regex("leger|superficiel|light"),
        SleepStageType.REM to Regex("paradoxal|\\brem\\b"),
    )

    // 1 h 20 min · 1h20 · 1:20 · 1 heure 20 · 80 min · 2 h
    private val HOURS_MINUTES = Regex("(\\d{1,2})\\s*(?:h|hr|heures?|:)\\s*(\\d{1,2})\\s*(?:min|mn|m)?\\b")
    private val HOURS_ONLY = Regex("(\\d{1,2})\\s*(?:h|hr|heures?)(?![\\s\\d]*(?:min|mn))(?!\\s*\\d)")
    private val MINUTES_ONLY = Regex("(\\d{1,3})\\s*(?:min|mn|minutes?)\\b")

    /** At most this long in one phase: anything else is not a duration of sleep. */
    private const val MAX_MINUTES = 14 * 60

    private fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private val CLOCK = Regex("\\d{1,2}:\\d{2}")

    /**
     * Minutes per phase read from the rows of a screenshot (one row per line): the name and its duration must be on the same row.
     * That keeps the clock times of a graph (« 23:07 – 10:30 », « 9 h 34 ») from being taken for a phase. Without rows
     * (typed text), or when no row gives anything, falls back on [parse] — without the clock times, if there are several.
     */
    fun parseRows(text: String): Map<SleepStageType, Int> {
        val result = LinkedHashMap<SleepStageType, Int>()
        text.lines().forEach { line -> parse(line).forEach { (type, minutes) -> result.putIfAbsent(type, minutes) } }
        if (result.isNotEmpty()) return result
        if (text.lines().size > 1) return emptyMap()
        return parse(if (CLOCK.findAll(text).count() >= 2) text.replace(CLOCK, " ") else text)
    }

    /** Minutes per phase found in [text]; a phase that is not found is missing from the result. */
    fun parse(text: String): Map<SleepStageType, Int> {
        val t = fold(text)
        val durations = ArrayList<Duration>()
        val taken = ArrayList<IntRange>()
        fun add(regex: Regex, minutes: (MatchResult) -> Int) {
            for (m in regex.findAll(t)) {
                val range = m.range
                if (taken.any { it.first <= range.last && range.first <= it.last }) continue
                val value = minutes(m)
                if (value in 1..MAX_MINUTES) {
                    durations += Duration(range.first, range.last + 1, value)
                    taken += range
                }
            }
        }
        add(HOURS_MINUTES) { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
        add(MINUTES_ONLY) { it.groupValues[1].toInt() }
        add(HOURS_ONLY) { it.groupValues[1].toInt() * 60 }
        durations.sortBy { it.start }

        val keywords = KEYWORDS.flatMap { (type, regex) -> regex.findAll(t).map { Keyword(type, it.range.first, it.range.last + 1) }.toList() }
            .sortedBy { it.start }
        // Two layouts: the value after its label (« Sommeil profond 1 h 20 »), or before it (« 1 h 20 profond »).
        // The one that places more phases wins, then the one with the shortest distances; the label first on a tie.
        fun assign(valueFirst: Boolean): Pair<Map<SleepStageType, Int>, Int> {
            val used = HashSet<Duration>()
            val result = LinkedHashMap<SleepStageType, Int>()
            var distance = 0
            for (k in keywords) {
                if (k.type in result) continue
                val candidates = durations.filter { it !in used && (if (valueFirst) it.end <= k.start else it.start >= k.end) }
                val best = candidates.minByOrNull { if (valueFirst) k.start - it.end else it.start - k.end } ?: continue
                used += best
                distance += if (valueFirst) k.start - best.end else best.start - k.end
                result[k.type] = best.minutes
            }
            return result to distance
        }
        val labelFirst = assign(valueFirst = false)
        val valueFirst = assign(valueFirst = true)
        val best = when {
            valueFirst.first.size > labelFirst.first.size -> valueFirst
            valueFirst.first.size == labelFirst.first.size && valueFirst.second < labelFirst.second -> valueFirst
            else -> labelFirst
        }
        return best.first
    }
}
