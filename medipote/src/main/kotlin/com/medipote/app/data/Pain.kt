package com.medipote.app.data

import java.time.LocalDateTime
import kotlinx.serialization.Serializable

/**
 * One note of the pain diary: when it hurt, where (ids of [com.medipote.app.domain.PainZone]), how much from 0 to 10, and optionally what kind of
 * pain, what it stopped the person from doing, and a word. Several notes a day are normal: the diary is made to follow the pain through the day.
 */
@Serializable
data class PainEntry(
    val id: String,
    @Serializable(with = LocalDateTimeSerializer::class) val at: LocalDateTime,
    val zones: List<String>,
    /** The strongest of the places: what the note is worth out of 10 when it is taken as a whole. */
    val intensity: Int,
    /** How much each place hurt (place id → 0 to 10), when they hurt differently; a place not in here hurt as much as [intensity]. */
    val levels: Map<String, Int> = emptyMap(),
    /** Ids of [com.medipote.app.domain.Pain.KINDS]: « stabbing », « burning »… */
    val kinds: List<String> = emptyList(),
    /** Ids of [com.medipote.app.domain.Pain.IMPACTS]: what it made hard (walking, sleeping, working…). */
    val impacts: List<String> = emptyList(),
    val note: String = "",
)
