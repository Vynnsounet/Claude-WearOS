package com.medipote.sync

import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One dose of today or tomorrow, as the watch shows it. */
@Serializable
data class WatchDose(
    val key: String,
    val name: String,
    /** "1 comprimé", "2 gélules"… */
    val quantity: String,
    /** Planned time, ISO local date-time. */
    val time: String,
    val taken: Boolean = false,
    val withFood: Boolean = false,
    /** For a time window: when it closes, ISO local date-time. Null for a dose at a fixed time. */
    val until: String? = null,
) {
    val at: LocalDateTime get() = LocalDateTime.parse(time)

    /** When the dose stops being on time: the end of its window, else its time. */
    val endsAt: LocalDateTime get() = until?.let(LocalDateTime::parse) ?: at

    /** "08:00", or "10:00–12:00" for a window. */
    val label: String get() = "%02d:%02d".format(at.hour, at.minute) + (until?.let { "–%02d:%02d".format(endsAt.hour, endsAt.minute) } ?: "")
}

/** A reminder the watch rings by itself, even when the phone is far away. */
@Serializable
data class WatchReminder(
    val kind: String,
    /** When to ring, ISO local date-time. */
    val time: String,
    /** For doses: the planned time of the doses it is about. */
    val ref: String = "",
    val title: String = "",
    val text: String = "",
) {
    val at: LocalDateTime get() = LocalDateTime.parse(time)
    val key: String get() = "$kind|$time|$ref"

    companion object {
        const val DOSE = "DOSE"
        const val FOLLOW_UP = "FOLLOW_UP"
        const val WINDOW_END = "WINDOW_END"
        const val WATER = "WATER"
        const val PRODUCT = "PRODUCT"

        /** Rings with the title and text the phone gives (like [PRODUCT]): the pill's time limit, the end-of-day note, a task of the MDPH file. */
        const val PILL_LIMIT = "PILL_LIMIT"
        const val DAY_END = "DAY_END"
        const val MDPH = "MDPH"

        /** The kinds that carry their own words, and ring only on a watch that says it knows them (hello « 2 »). */
        val WORDED = setOf(PRODUCT, PILL_LIMIT, DAY_END, MDPH)
    }
}

/** An as-needed medication that can be logged from the watch. */
@Serializable
data class WatchPrn(val id: String, val name: String, val quantity: String, val lastTakenAt: String? = null)

/** The period product being worn, with its timer. */
@Serializable
data class WatchProduct(val label: String, val emoji: String, val since: String, val changeAt: String, val maxAt: String)

/** A symptom the person follows, with today's strength (0 = not noted). */
@Serializable
data class WatchSymptom(val id: String, val emoji: String, val name: String, val intensity: Int = 0)

/** A small mission for a hard day, to tick on the watch. */
@Serializable
data class WatchMission(val id: String, val emoji: String, val text: String)

/** A thing the person follows and may note from the wrist (cigarettes, vape, alcohol…), with today's count and the step of one tap. */
@Serializable
data class WatchConsumption(val kind: String, val emoji: String, val label: String, val today: Int = 0, val step: Int = 1, val unit: String = "")

/** A place of the body that can be picked on the watch to note a pain: the ones used lately first. */
@Serializable
data class WatchPainPlace(val id: String, val label: String)

/** Everything the watch needs, sent by the phone each time something changes. */
@Serializable
data class WatchSnapshot(
    val version: Int = 1,
    val generatedAt: String,
    val petName: String = "",
    val userName: String = "",
    val streak: Int = 0,
    val points: Int = 0,
    val petLine: String = "",
    val doses: List<WatchDose> = emptyList(),
    val reminders: List<WatchReminder> = emptyList(),
    val waterEnabled: Boolean = false,
    /** The day [glasses] is about: the count starts again at midnight. */
    val waterDate: String = "",
    val glasses: Int = 0,
    val goal: Int = 8,
    /** The day's water in millilitres and the goal, when the phone counts that way (0 = only glasses are known). */
    val waterMl: Int = 0,
    val goalMl: Int = 0,
    /** The size of the person's glass, for the one-tap glass of the watch. */
    val glassMl: Int = 0,
    val prn: List<WatchPrn> = emptyList(),
    val product: WatchProduct? = null,
    val lastHeartRate: Int? = null,
    val lastHeartRateAt: String? = null,
    val lastOxygen: Int? = null,
    val lastOxygenAt: String? = null,
    val lastRespiration: Int? = null,
    val lastRespirationAt: String? = null,
    val lastSystolic: Int? = null,
    val lastDiastolic: Int? = null,
    val lastPressureAt: String? = null,
    /** A nap being timed: when "I'm falling asleep" was pressed (phone or watch). */
    val napSince: String? = null,
    /** Minutes of nap noted today, to show at a glance. */
    val napMinutesToday: Int = 0,
    /** The symptoms followed (empty until the person turns them on). */
    val symptoms: List<WatchSymptom> = emptyList(),
    /** A few gentle missions for today (empty when the gentle day is off). */
    val missions: List<WatchMission> = emptyList(),
    /** Small victories noted today. */
    val winsToday: Int = 0,
    /** The day [consumptions] and [painToday] are about: they start again at midnight. */
    val countsDate: String = "",
    /** What the person follows (empty until they turn it on in the app). */
    val consumptions: List<WatchConsumption> = emptyList(),
    /** Places to pick for a pain note, the most used lately first. */
    val painPlaces: List<WatchPainPlace> = emptyList(),
    /** The strongest pain noted today out of 10 (null = none noted). */
    val painToday: Int? = null,
) {
    val generated: LocalDateTime get() = LocalDateTime.parse(generatedAt)
}

/** Something done on the watch, for the phone to record. [id] makes it safe to receive twice. */
@Serializable
data class WatchAction(
    val id: String,
    val type: String,
    /** When it was done on the watch, ISO local date-time. */
    val at: String,
    val doseKeys: List<String> = emptyList(),
    val treatmentId: String = "",
    val value: Double = 0.0,
    /** A second number when one is not enough: the diastolic pressure of a [BLOOD_PRESSURE]. */
    val value2: Double = 0.0,
) {
    val time: LocalDateTime get() = LocalDateTime.parse(at)

    companion object {
        const val TAKE = "TAKE"
        const val WATER = "WATER"
        const val PRN = "PRN"
        const val HEART_RATE = "HEART_RATE"

        /** Breaths per minute, counted on the watch. */
        const val RESPIRATION = "RESPIRATION"

        /** Blood pressure typed on the watch: [value] systolic, [value2] diastolic (mmHg). */
        const val BLOOD_PRESSURE = "BLOOD_PRESSURE"

        /** Oxygen saturation (%) typed on the watch: no public API gives apps the watch's own sensor. */
        const val OXYGEN = "OXYGEN"

        /** A nap that just ended: [value] minutes, ending at the time of the gesture. */
        const val NAP = "NAP"
        const val NAP_START = "NAP_START"
        const val NAP_STOP = "NAP_STOP"
        const val NAP_CANCEL = "NAP_CANCEL"
        const val PRODUCT_CHANGED = "PRODUCT_CHANGED"

        /** A symptom's strength for today: [treatmentId] is the symptom, [value] 1 to 5 (0 removes it). */
        const val SYMPTOM = "SYMPTOM"

        /** A mission done: [treatmentId] is the mission. */
        const val MISSION = "MISSION"

        /** A consumption noted: [treatmentId] is the kind, [value] how many more (or fewer, if negative). */
        const val CONSUMPTION = "CONSUMPTION"

        /** A pain noted now: [treatmentId] is the place, [value] 0 to 10. */
        const val PAIN = "PAIN"
    }
}

/** Names and encoding shared by both apps. */
object WatchSync {
    /** Data item: the latest snapshot, phone to watch. */
    const val PATH_SNAPSHOT = "/medipote/snapshot"

    /** Data items: one per action, watch to phone; deleted by the phone once recorded. */
    const val PATH_ACTIONS = "/medipote/action"

    /** Message, watch to phone: "I'm here"; payload "1" when the watch can show reminders itself. */
    const val PATH_HELLO = "/medipote/hello"
    const val KEY_JSON = "json"
    const val KEY_PET = "pet"

    /** Hello payload of a watch that rings its reminders itself (« 1 »), and also the pill's limit, the end of the day and the MDPH tasks (« 2 »). */
    const val HELLO_REMINDERS = '1'
    const val HELLO_REMINDERS_EXTRA = '2'

    /** Declared by the watch app (res/values/wear.xml), looked up by the phone. */
    const val CAPABILITY_WATCH = "medipote_watch"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(snapshot: WatchSnapshot): String = json.encodeToString(WatchSnapshot.serializer(), snapshot)
    fun decodeSnapshot(text: String): WatchSnapshot? = runCatching { json.decodeFromString(WatchSnapshot.serializer(), text) }.getOrNull()
    fun encode(action: WatchAction): String = json.encodeToString(WatchAction.serializer(), action)
    fun decodeAction(text: String): WatchAction? = runCatching { json.decodeFromString(WatchAction.serializer(), text) }.getOrNull()
}

enum class WatchDoseState { TAKEN, UPCOMING, DUE, LATE }

/** The watch's own rules: what to ring, what to show, and how an action changes the screen at once. */
object WatchPlanner {
    /** A dose is "due" from 30 minutes before its time, like on the phone. */
    const val EARLY_MINUTES = 30L
    const val LATE_MINUTES = 30L

    fun state(dose: WatchDose, now: LocalDateTime): WatchDoseState = when {
        dose.taken -> WatchDoseState.TAKEN
        now.isBefore(dose.at.minusMinutes(EARLY_MINUTES)) -> WatchDoseState.UPCOMING
        now.isAfter(dose.endsAt.plusMinutes(LATE_MINUTES)) -> WatchDoseState.LATE
        else -> WatchDoseState.DUE
    }

    /** Doses to show for [date]: that day's, plus older ones still waiting. */
    fun dosesOn(snapshot: WatchSnapshot, date: LocalDate): List<WatchDose> =
        snapshot.doses.filter { it.at.toLocalDate() == date || (it.at.toLocalDate().isBefore(date) && !it.taken) }.sortedBy { it.time }

    /** The dose to put forward: the first one not taken that is due or late, else the next one today. */
    fun next(snapshot: WatchSnapshot, now: LocalDateTime): WatchDose? {
        val today = dosesOn(snapshot, now.toLocalDate()).filter { !it.taken }
        return today.firstOrNull { state(it, now) != WatchDoseState.UPCOMING } ?: today.firstOrNull()
    }

    /** « 1,2 L », « 850 ml ». */
    fun litres(ml: Int): String = if (ml >= 1000) "%.2f".format(java.util.Locale.FRANCE, ml / 1000.0).trimEnd('0').trimEnd(',') + " L" else "$ml ml"

    /** The day's water: « 1,2 L / 2 L » when the phone counts in millilitres, else « 3 / 8 verres ». */
    fun waterText(snapshot: WatchSnapshot, date: LocalDate): String =
        if (snapshot.goalMl > 0 && snapshot.waterDate == date.toString()) "${litres(snapshot.waterMl)} / ${litres(snapshot.goalMl)}"
        else if (snapshot.goalMl > 0) "${litres(0)} / ${litres(snapshot.goalMl)}"
        else "${glasses(snapshot, date)} / ${snapshot.goal} verres"

    private fun waterDone(snapshot: WatchSnapshot, date: LocalDate): Boolean =
        if (snapshot.goalMl > 0) (if (snapshot.waterDate == date.toString()) snapshot.waterMl else 0) >= snapshot.goalMl
        else glasses(snapshot, date) >= snapshot.goal

    fun glasses(snapshot: WatchSnapshot, date: LocalDate): Int = if (snapshot.waterDate == date.toString()) snapshot.glasses else 0

    /** The doses a dose reminder is about, still to take. */
    fun dosesOf(snapshot: WatchSnapshot, reminder: WatchReminder): List<WatchDose> =
        snapshot.doses.filter { it.time == reminder.ref && !it.taken }

    /** Whether a reminder still has something to say when it rings. */
    fun relevant(snapshot: WatchSnapshot, reminder: WatchReminder, now: LocalDateTime): Boolean = when (reminder.kind) {
        WatchReminder.DOSE, WatchReminder.FOLLOW_UP, WatchReminder.WINDOW_END -> dosesOf(snapshot, reminder).isNotEmpty()
        WatchReminder.WATER -> snapshot.waterEnabled && !waterDone(snapshot, now.toLocalDate())
        WatchReminder.PRODUCT -> snapshot.product != null
        // The phone only plans these while they still have something to say, and sends a new list at each change.
        WatchReminder.PILL_LIMIT, WatchReminder.DAY_END, WatchReminder.MDPH -> true
        else -> false
    }

    /** Reminders to schedule on the watch: still ahead and still useful. */
    fun pending(snapshot: WatchSnapshot, now: LocalDateTime): List<WatchReminder> =
        snapshot.reminders.filter { it.at.isAfter(now) && (it.kind == WatchReminder.WATER || relevant(snapshot, it, now)) }
            .distinctBy { it.key }.sortedBy { it.time }

    /** Title and text of a reminder, from what is still to do. */
    fun message(snapshot: WatchSnapshot, reminder: WatchReminder, now: LocalDateTime): Pair<String, String> = when (reminder.kind) {
        WatchReminder.DOSE, WatchReminder.FOLLOW_UP, WatchReminder.WINDOW_END -> {
            val doses = dosesOf(snapshot, reminder)
            val list = doses.joinToString(", ") { "${it.name} (${it.quantity})" }
            val window = doses.firstOrNull { it.until != null }
            when {
                reminder.kind == WatchReminder.WINDOW_END -> "Il reste un peu de temps ⏳" to "$list, jusqu'à ${"%02d:%02d".format(window?.endsAt?.hour ?: 0, window?.endsAt?.minute ?: 0)}"
                reminder.kind == WatchReminder.FOLLOW_UP -> "Pas encore pris ?" to list
                window != null -> "Tu peux prendre 💊" to "$list, jusqu'à ${"%02d:%02d".format(window.endsAt.hour, window.endsAt.minute)}"
                else -> "C'est l'heure 💊" to list
            }
        }
        WatchReminder.WATER -> "Un verre d'eau ? 💧" to "${waterText(snapshot, now.toLocalDate())} aujourd'hui"
        else -> reminder.title to reminder.text
    }

    /** What was noted of [c] today: nothing once the day has changed. */
    fun consumedToday(snapshot: WatchSnapshot, c: WatchConsumption, date: LocalDate): Int = if (snapshot.countsDate == date.toString()) c.today else 0

    /** The strongest pain noted today, if any. */
    fun painOn(snapshot: WatchSnapshot, date: LocalDate): Int? = if (snapshot.countsDate == date.toString()) snapshot.painToday else null

    /** « 3 cigarettes aujourd'hui »-like short text, plain and without any judgement. */
    fun consumptionText(snapshot: WatchSnapshot, c: WatchConsumption, date: LocalDate): String = "${consumedToday(snapshot, c, date)} aujourd'hui"

    /** The snapshot as it is on [date]: the day's counts start again at zero when the day has changed. */
    private fun rolled(snapshot: WatchSnapshot, date: LocalDate): WatchSnapshot =
        if (snapshot.countsDate == date.toString()) snapshot
        else snapshot.copy(countsDate = date.toString(), consumptions = snapshot.consumptions.map { it.copy(today = 0) }, painToday = null)

    /** Shows an action's effect on the watch right away, before the phone answers. */
    fun apply(snapshot: WatchSnapshot, action: WatchAction): WatchSnapshot = when (action.type) {
        WatchAction.TAKE -> snapshot.copy(doses = snapshot.doses.map { if (it.key in action.doseKeys) it.copy(taken = true) else it })
        WatchAction.WATER -> {
            val date = action.time.toLocalDate()
            val ml = if (snapshot.waterDate == date.toString()) snapshot.waterMl else 0
            snapshot.copy(
                waterDate = date.toString(), glasses = (glasses(snapshot, date) + action.value.toInt()).coerceAtLeast(0),
                waterMl = if (snapshot.goalMl > 0) (ml + action.value.toInt() * snapshot.glassMl).coerceAtLeast(0) else 0,
            )
        }
        WatchAction.PRN -> snapshot.copy(prn = snapshot.prn.map { if (it.id == action.treatmentId) it.copy(lastTakenAt = action.at) else it })
        WatchAction.HEART_RATE -> snapshot.copy(lastHeartRate = action.value.toInt(), lastHeartRateAt = action.at)
        WatchAction.OXYGEN -> snapshot.copy(lastOxygen = action.value.toInt(), lastOxygenAt = action.at)
        WatchAction.RESPIRATION -> snapshot.copy(lastRespiration = action.value.toInt(), lastRespirationAt = action.at)
        WatchAction.BLOOD_PRESSURE -> snapshot.copy(lastSystolic = action.value.toInt(), lastDiastolic = action.value2.toInt(), lastPressureAt = action.at)
        WatchAction.NAP -> snapshot.copy(napMinutesToday = snapshot.napMinutesToday + action.value.toInt())
        WatchAction.NAP_START -> if (snapshot.napSince == null) snapshot.copy(napSince = action.at) else snapshot
        WatchAction.NAP_CANCEL -> snapshot.copy(napSince = null)
        WatchAction.NAP_STOP -> {
            val since = snapshot.napSince?.let(LocalDateTime::parse)
            val minutes = since?.let { java.time.Duration.between(it, action.time).toMinutes().toInt() } ?: 0
            // Counted here only when it is a real nap (the phone applies the same limits).
            snapshot.copy(napSince = null, napMinutesToday = snapshot.napMinutesToday + if (minutes in 1..240) minutes else 0)
        }
        WatchAction.PRODUCT_CHANGED -> snapshot.copy(reminders = snapshot.reminders.filterNot { it.kind == WatchReminder.PRODUCT })
        WatchAction.CONSUMPTION -> {
            val day = rolled(snapshot, action.time.toLocalDate())
            day.copy(consumptions = day.consumptions.map { if (it.kind == action.treatmentId) it.copy(today = (it.today + action.value.toInt()).coerceAtLeast(0)) else it })
        }
        WatchAction.PAIN -> {
            val day = rolled(snapshot, action.time.toLocalDate())
            day.copy(painToday = maxOf(day.painToday ?: 0, action.value.toInt().coerceIn(0, 10)))
        }
        else -> snapshot
    }

    /** "il y a 5 min", "il y a 2 h", "hier"… */
    fun ago(from: LocalDateTime, now: LocalDateTime): String {
        val minutes = java.time.Duration.between(from, now).toMinutes().coerceAtLeast(0)
        return when {
            minutes < 1 -> "à l'instant"
            minutes < 60 -> "il y a $minutes min"
            minutes < 24 * 60 -> "il y a ${minutes / 60} h"
            else -> "il y a ${minutes / (24 * 60)} j"
        }
    }
}

/** Heart rate from the watch's sensor: a steady value out of noisy readings. */
object HeartRate {
    const val MIN_READINGS = 8
    const val MIN_BPM = 30
    const val MAX_BPM = 220

    fun valid(bpm: Float): Boolean = bpm >= MIN_BPM && bpm <= MAX_BPM

    /** The median of the last readings once there are enough of them and they agree; null while still settling. */
    fun steady(readings: List<Float>): Int? {
        val good = readings.filter(::valid).takeLast(MIN_READINGS)
        if (good.size < MIN_READINGS) return null
        val sorted = good.sorted()
        if (sorted.last() - sorted.first() > 12f) return null
        return Math.round((sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2f)
    }
}

/** Oxygen saturation typed on the watch (from a pulse oximeter or the watch's own health app). */
object Oxygen {
    const val MIN = 70
    const val MAX = 100
    const val DEFAULT = 96

    fun clamp(value: Int): Int = value.coerceIn(MIN, MAX)

    /** The same gentle wording as the phone's measurements; null when there is nothing to say. */
    fun advice(value: Int): String? = when {
        value < 92 -> "Basse (sous 92 %) : refais la mesure et contacte un médecin si elle reste basse."
        value < 95 -> "Un peu basse (sous 95 %)."
        else -> null
    }
}

/** Breaths per minute: counted for [SECONDS] seconds on the watch, then doubled. */
object Respiration {
    const val MIN = 4
    const val MAX = 60
    const val DEFAULT = 16
    const val SECONDS = 30

    fun clamp(value: Int): Int = value.coerceIn(MIN, MAX)

    /** Breaths counted during [SECONDS] seconds, as a rate per minute. */
    fun rate(counted: Int): Int = clamp(counted * (60 / SECONDS))

    /** Adult reference at rest (12 to 20), the same as on the phone; null when there is nothing to say. */
    fun advice(value: Int): String? = when {
        value > 20 -> "Rapide pour une respiration au repos (plus de 20, repères d'adulte)."
        value < 12 -> "Lente pour une respiration au repos (moins de 12, repères d'adulte)."
        else -> null
    }
}

/** Blood pressure typed on the watch, from an arm monitor. */
object BloodPressure {
    const val SYS_MIN = 60
    const val SYS_MAX = 260
    const val SYS_DEFAULT = 120
    const val DIA_MIN = 30
    const val DIA_MAX = 160
    const val DIA_DEFAULT = 80

    fun clampSystolic(value: Int): Int = value.coerceIn(SYS_MIN, SYS_MAX)
    fun clampDiastolic(value: Int): Int = value.coerceIn(DIA_MIN, DIA_MAX)

    /** True when the two numbers can be a pressure (the first one is the bigger). */
    fun valid(systolic: Int, diastolic: Int): Boolean = diastolic < systolic

    fun advice(systolic: Int, diastolic: Int): String? = when {
        systolic >= 180 || diastolic >= 110 -> "Très élevée : refais une mesure au calme et appelle ton médecin si elle reste à ce niveau."
        systolic >= 135 || diastolic >= 85 -> "Au-dessus des repères pour une mesure à domicile (135/85)."
        systolic < 90 || diastolic < 60 -> "Basse (sous 90/60)."
        else -> null
    }
}

/** Naps timed or noted on the watch. */
object NapTimer {
    val DURATIONS = listOf(20, 30, 45, 60)
    const val MAX_MINUTES = 240

    fun minutes(since: LocalDateTime, now: LocalDateTime): Int = java.time.Duration.between(since, now).toMinutes().toInt().coerceAtLeast(0)

    fun label(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${"%02d".format(minutes % 60)}"
    }
}

/** Calm breathing on the watch: in for 4 seconds, out for 6 (the longer breath out is what soothes). */
object Calm {
    const val INHALE_MS = 4_000L
    const val EXHALE_MS = 6_000L
    const val CYCLE_MS = INHALE_MS + EXHALE_MS
    const val HELP_NUMBER = "3114"

    data class State(val inhale: Boolean, val progress: Float, val secondsLeft: Int)

    fun at(elapsedMillis: Long): State {
        val t = Math.floorMod(elapsedMillis, CYCLE_MS)
        return if (t < INHALE_MS) State(true, t.toFloat() / INHALE_MS, ((INHALE_MS - t + 999) / 1000).toInt())
        else (t - INHALE_MS).let { State(false, it.toFloat() / EXHALE_MS, ((EXHALE_MS - it + 999) / 1000).toInt()) }
    }

    /** 0.5 when empty, 1 when full. */
    fun fill(state: State): Float = if (state.inhale) 0.5f + 0.5f * state.progress else 1f - 0.5f * state.progress
}
