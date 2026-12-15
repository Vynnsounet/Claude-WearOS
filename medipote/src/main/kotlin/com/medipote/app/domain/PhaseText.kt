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
        val used = HashSet<Duration>()
        val result = LinkedHashMap<SleepStageType, Int>()
        for (k in keywords) {
            if (k.type in result) continue
            // The nearest duration: after the word (« Sommeil profond 1 h 20 »), or just before it (« 1 h 20 profond »).
            val best = durations.filter { it !in used }.minByOrNull { d ->
                if (d.start >= k.end) d.start - k.end else (k.start - d.end).coerceAtLeast(0) + 25
            } ?: continue
            used += best
            result[k.type] = best.minutes
        }
        return result
    }
}
