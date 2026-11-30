package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.DayEntry
import com.medipote.app.data.DoseLog
import com.medipote.app.data.Drink
import com.medipote.app.data.GameState
import com.medipote.app.data.PointEvent
import com.medipote.app.data.TakeStatus
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

enum class PetMood { HAPPY, CONTENT, HUNGRY, UNWELL, SICK, SLEEPING }

data class PetCondition(
    val health: Int,
    val mood: PetMood,
    val dueCount: Int,
    val overdueCount: Int,
    val message: String,
)

/** [previousStreak]: the streak that just ended (to cheer a new start), 0 when it continues. */
data class CheckInReward(
    val streak: Int,
    val points: Int,
    val milestoneBonus: Int,
    val previousStreak: Int = 0,
    val best: Int = streak,
    /** The weekly joker kept the streak going over a missed day. */
    val jokerUsed: Boolean = false,
) {
    val total: Int get() = points + milestoneBonus
}

/** [lowStock] is set when this dose made the treatment's stock fall to its warning level. */
data class WaterReward(val glassPoints: Int, val goalBonus: Int) {
    val total: Int get() = glassPoints + goalBonus
}

data class GiveResult(val state: AppState, val log: DoseLog, val perfectDayBonus: Int, val lowStock: com.medipote.app.data.Treatment? = null)

private const val HISTORY_LIMIT = 300

object Game {

    fun addPoints(game: GameState, amount: Int, reason: String, at: LocalDateTime): GameState = game.copy(
        points = (game.points + amount).coerceAtLeast(0),
        totalEarned = game.totalEarned + amount.coerceAtLeast(0),
        history = (listOf(PointEvent(at, amount, reason)) + game.history).take(HISTORY_LIMIT),
    )

    /**
     * Daily login streak. The first opening of each day gives +5 points per consecutive
     * day (capped at +50), plus a bonus on milestone days. Returns null if already counted today.
     */
    /** The joker can be used once per calendar week (Monday to Sunday). */
    fun jokerAvailable(game: GameState, today: LocalDate): Boolean {
        val used = game.jokerUsedOn ?: return true
        return Challenges.weekStart(used) != Challenges.weekStart(today)
    }

    /** First opening of the streak's day (which starts at 4:00, see [Rules.gameDay]). */
    fun checkIn(game: GameState, now: LocalDateTime): Pair<GameState, CheckInReward>? {
        val today = Rules.gameDay(now)
        if (game.lastCheckIn == today) return null
        val continues = game.lastCheckIn == today.minusDays(1)
        // One missed day a week is forgiven: the joker keeps the streak.
        val joker = !continues && game.lastCheckIn == today.minusDays(2) && game.streak > 0 && jokerAvailable(game, today)
        val streak = if (continues || joker) game.streak + 1 else 1
        val broken = if (streak == 1 && game.streak > 1) game.streak else 0
        val best = maxOf(game.bestStreak, streak)
        val reward = CheckInReward(streak, Rules.streakReward(streak), Rules.STREAK_MILESTONES[streak] ?: 0, broken, best, joker)
        var updated = game.copy(streak = streak, bestStreak = best, lastCheckIn = today, jokerUsedOn = if (joker) today else game.jokerUsedOn)
        updated = addPoints(updated, reward.points, "Connexion quotidienne (série de $streak j)", now)
        if (reward.milestoneBonus > 0) {
            updated = addPoints(updated, reward.milestoneBonus, "Palier de série : $streak jours", now)
        }
        return updated to reward
    }

    /**
     * Records that the dose was given to the pet at [now] and awards points. With [early], a dose
     * planned later today can be marked as already taken (status EARLY, fewer points).
     */
    fun give(state: AppState, item: DoseItem, now: LocalDateTime, early: Boolean = false): GiveResult? {
        if (!item.canGive && !(early && item.canMarkEarly(now))) return null
        return record(state, item.occurrence, now, now, afterwards = false)
    }

    /** How far back a forgotten dose can still be noted. */
    const val CATCH_UP_DAYS = 14L

    /**
     * Notes afterwards a dose that was taken but not recorded (forgotten in the app): it counts as
     * taken at [takenAt], with the points of that time. Only for doses not yet given, up to
     * [CATCH_UP_DAYS] back, and never in the future.
     */
    fun catchUp(state: AppState, item: DoseItem, takenAt: LocalDateTime, now: LocalDateTime): GiveResult? {
        if (item.state == DoseState.TAKEN || item.log != null) return null
        if (takenAt.isAfter(now) || item.occurrence.date.isBefore(now.toLocalDate().minusDays(CATCH_UP_DAYS))) return null
        // A time before midnight of the day before makes no sense for that dose.
        if (takenAt.isBefore(item.occurrence.date.minusDays(1).atStartOfDay())) return null
        return record(state, item.occurrence, takenAt, now, afterwards = true)
    }

    /**
     * Removes a dose recorded by mistake: it goes back to "not given", its points are taken back
     * and its quantity returns to the stock.
     */
    fun undo(state: AppState, key: String, now: LocalDateTime): AppState {
        val log = state.doseLogs.firstOrNull { it.key == key } ?: return state
        val t = state.treatments.firstOrNull { it.id == log.treatmentId }
        val minute = log.scheduled.hour * 60 + log.scheduled.minute
        val quantity = t?.let { tr -> tr.doses.firstOrNull { it.minuteOfDay == minute && it.appliesOn(log.scheduled.toLocalDate()) }?.let { tr.quantityOn(log.scheduled.toLocalDate(), it) } } ?: 0.0
        val treatments = state.treatments.map { if (it.id == log.treatmentId && it.stock != null) it.copy(stock = it.stock + quantity) else it }
        val game = if (log.points > 0) addPoints(state.game, -log.points, "Prise annulée : ${t?.displayName ?: "?"}", now) else state.game
        return state.copy(doseLogs = state.doseLogs - log, treatments = treatments, game = game)
    }

    private fun record(state: AppState, occ: com.medipote.app.domain.DoseOccurrence, takenAt: LocalDateTime, now: LocalDateTime, afterwards: Boolean): GiveResult {
        val status = Rules.statusFor(occ.scheduled, occ.windowEnd, takenAt)
        val points = Rules.pointsFor(status)
        val log = DoseLog(occ.key, occ.treatment.id, occ.scheduled, takenAt, status, points)
        val label = when (status) {
            TakeStatus.ON_TIME -> "à l'heure"
            TakeStatus.LATE -> "en retard"
            TakeStatus.VERY_LATE -> "très en retard"
            TakeStatus.EARLY -> "pris en avance"
        } + if (afterwards) " (noté après coup)" else ""
        var game = addPoints(state.game, points, "${occ.treatment.displayName} $label", now)
        // Growth: start from the history the first time, then one point per dose given on time.
        if (status == TakeStatus.ON_TIME) game = game.copy(growth = Evolution.points(state) + 1)
        val logs = state.doseLogs + log

        // Stock: one dose less; warn once when it reaches the warning level.
        var lowStock: com.medipote.app.data.Treatment? = null
        val treatments = state.treatments.map { t ->
            if (t.id != occ.treatment.id || t.stock == null) return@map t
            val updated = t.copy(stock = (t.stock - occ.quantity).coerceAtLeast(0.0))
            if (updated.isLowStock && !t.isLowStock) lowStock = updated
            updated
        }

        // Perfect-day bonus: every dose of that day given on time.
        var bonus = 0
        val day = occ.date
        if (day !in game.perfectDays) {
            val byKey = logs.associateBy { it.key }
            val dayDoses = Schedule.occurrencesOn(state.treatments, day)
            val allOnTime = dayDoses.isNotEmpty() && dayDoses.all { byKey[it.key]?.status == TakeStatus.ON_TIME }
            if (allOnTime) {
                bonus = Rules.PERFECT_DAY_BONUS
                game = addPoints(game, bonus, "Journée parfaite", now).copy(perfectDays = game.perfectDays + day)
            }
        }
        return GiveResult(state.copy(doseLogs = logs, game = game, treatments = treatments), log, bonus, lowStock)
    }

    /**
     * Gives every dose planned at [time] that isn't given yet (the "Taken" button of a reminder).
     * Returns the new state and the points won, or null when there was nothing to give.
     */
    fun giveAllAt(state: AppState, time: LocalDateTime, now: LocalDateTime): Pair<AppState, Int>? {
        var s = state
        var points = 0
        var given = 0
        val items = Schedule.itemsOn(state.treatments, state.doseLogs.associateBy { it.key }, time.toLocalDate(), now)
            .filter { it.occurrence.scheduled == time }
        for (item in items) {
            val fresh = Schedule.itemsOn(s.treatments, s.doseLogs.associateBy { it.key }, time.toLocalDate(), now)
                .first { it.occurrence.key == item.occurrence.key }
            val r = give(s, fresh, now) ?: give(s, fresh, now, early = true) ?: continue
            s = r.state
            points += r.log.points + r.perfectDayBonus
            given++
        }
        if (given == 0) return null
        return s.copy(snoozes = s.snoozes.filterNot { it.doseTime == time }) to points
    }

    /** Saves a journal entry; the first filled-in entry of a day earns a small bonus. */
    fun saveEntry(state: AppState, entry: DayEntry, now: LocalDateTime): Pair<AppState, Int> {
        val journal = state.journal.filterNot { it.date == entry.date }.let { if (entry.isEmpty) it else it + entry }
            .sortedByDescending { it.date }
        var game = state.game
        var bonus = 0
        val rewardable = entry.hasJournal || entry.hasCycleData
        if (rewardable && entry.date == now.toLocalDate() && entry.date !in game.journalRewardDays) {
            bonus = Rules.JOURNAL_BONUS
            game = addPoints(game, bonus, "Journal du jour", now).copy(journalRewardDays = game.journalRewardDays + entry.date)
        }
        return state.copy(journal = journal, game = game) to bonus
    }

    /**
     * Notes a drink of [ml] today (at [at], now by default). Each 250 ml earns points, past the goal too (up to twice the
     * goal), and reaching the goal earns a bonus, each only once a day: removing a drink never takes points back,
     * and noting it again doesn't pay twice.
     */
    fun addDrink(state: AppState, ml: Int, now: LocalDateTime, at: LocalDateTime = now, hot: Boolean = false): Pair<AppState, WaterReward> {
        if (!Water.valid(ml)) return state to WaterReward(0, 0)
        val today = now.toLocalDate()
        val entry = Water.normalized(state.entryFor(today), state.settings.water)
        val drinks = (entry.drinks + Drink(at, ml, hot)).sortedBy { it.at }
        return settleWater(state, entry.copy(drinks = drinks), now)
    }

    /** Takes back the drink at [index] of today (as listed, oldest first), e.g. a tap made by mistake. */
    fun removeDrink(state: AppState, index: Int, now: LocalDateTime): Pair<AppState, WaterReward> {
        val entry = Water.normalized(state.entryFor(now.toLocalDate()), state.settings.water)
        if (index !in entry.drinks.indices) return state to WaterReward(0, 0)
        return settleWater(state, entry.copy(drinks = entry.drinks.filterIndexed { i, _ -> i != index }), now)
    }

    /** Takes back the last drink noted today. */
    fun undoDrink(state: AppState, now: LocalDateTime): Pair<AppState, WaterReward> {
        val entry = Water.normalized(state.entryFor(now.toLocalDate()), state.settings.water)
        return if (entry.drinks.isEmpty()) state to WaterReward(0, 0) else removeDrink(state, entry.drinks.lastIndex, now)
    }

    /** One glass of the person's own size more (or less: the last drink goes): what the notification, widget and watch use. */
    fun addWater(state: AppState, delta: Int, now: LocalDateTime): Pair<AppState, WaterReward> =
        if (delta > 0) addDrink(state, state.settings.water.glassMl * delta, now) else undoDrink(state, now)

    private fun settleWater(state: AppState, entry: DayEntry, now: LocalDateTime): Pair<AppState, WaterReward> {
        val today = now.toLocalDate()
        val w = state.settings.water
        val goal = Water.goalMl(w)
        // The points are for water (and herbal tea…): a soda counts for the goal's progress, never for the reward.
        val ml = Water.rewardMl(entry, w)
        val newlyRewarded = (minOf(ml / Water.UNIT_ML, Water.rewardedUnits(goal)) - entry.waterRewarded).coerceAtLeast(0)
        val glassPoints = newlyRewarded * Rules.WATER_GLASS_POINTS
        val updatedEntry = entry.copy(waterRewarded = entry.waterRewarded + newlyRewarded)
        // Water alone doesn't count as a journal entry, so this never earns the journal bonus.
        var updated = saveEntry(state, updatedEntry, now).first
        if (glassPoints > 0) updated = updated.copy(game = addPoints(updated.game, glassPoints, "Eau", now))
        var bonus = 0
        if (ml >= goal && today !in updated.game.waterRewardDays) {
            bonus = Rules.WATER_BONUS
            updated = updated.copy(
                game = addPoints(updated.game, bonus, "Objectif d'hydratation atteint", now)
                    .copy(waterRewardDays = updated.game.waterRewardDays + today),
            )
        }
        return updated to WaterReward(glassPoints, bonus)
    }

    /** The first cuddle of the day earns a small bonus. Returns the points won (0 if already cuddled today). */
    fun cuddle(state: AppState, now: LocalDateTime): Pair<AppState, Int> {
        val today = now.toLocalDate()
        if (today in state.game.cuddleDays) return state to 0
        val days = (state.game.cuddleDays + today).sorted().takeLast(60).toSet()
        val game = addPoints(state.game, Rules.CUDDLE_BONUS, "Câlin du jour", now).copy(cuddleDays = days)
        return state.copy(game = game) to Rules.CUDDLE_BONUS
    }

    /** The pet's health reflects the last two days of doses and anything overdue right now. */
    fun petCondition(state: AppState, now: LocalDateTime): PetCondition {
        val logs = state.doseLogs.associateBy { it.key }
        val today = now.toLocalDate()
        val name = state.game.petName
        var health = 100
        var due = 0
        var overdue = 0
        var overdueLong = 0
        var dueName: String? = null
        for (offset in 2 downTo 0) {
            val date = today.minusDays(offset.toLong())
            for (item in Schedule.itemsOn(state.treatments, logs, date, now)) {
                when (item.state) {
                    DoseState.MISSED -> health -= 12
                    DoseState.OVERDUE -> {
                        overdue++
                        val late = Duration.between(item.occurrence.scheduled, now).toMinutes()
                        if (late > Rules.LATE_MINUTES) {
                            overdueLong++
                            health -= 30
                        } else {
                            health -= 15
                        }
                        dueName = dueName ?: item.occurrence.treatment.name
                    }
                    DoseState.DUE -> {
                        due++
                        dueName = dueName ?: item.occurrence.treatment.name
                    }
                    DoseState.TAKEN -> when (item.log?.status) {
                        TakeStatus.LATE -> health -= 1
                        TakeStatus.VERY_LATE -> health -= 3
                        else -> Unit
                    }
                    DoseState.UPCOMING -> Unit
                }
            }
        }
        health = health.coerceIn(5, 100)
        val hour = now.hour
        val mood = when {
            overdueLong > 0 || health < 40 -> PetMood.SICK
            overdue > 0 || health < 70 -> PetMood.UNWELL
            due > 0 -> PetMood.HUNGRY
            hour >= 23 || hour < 6 -> PetMood.SLEEPING
            health >= 90 -> PetMood.HAPPY
            else -> PetMood.CONTENT
        }
        val message = when (mood) {
            PetMood.SICK -> "$name se sent très mal… $dueName se fait attendre depuis longtemps !".takeIf { dueName != null }
                ?: "$name est encore fragile après les prises oubliées. Prends-en soin !"
            PetMood.UNWELL -> if (dueName != null) "$name commence à se sentir mal : $dueName est en retard."
            else "$name se remet doucement. Les prochaines prises à l'heure vont l'aider."
            PetMood.HUNGRY -> "C'est l'heure ! $name attend $dueName."
            PetMood.SLEEPING -> "$name dort paisiblement. Chut…"
            PetMood.HAPPY -> "$name est en pleine forme !"
            PetMood.CONTENT -> "$name va bien."
        }
        return PetCondition(health, mood, due, overdue, message)
    }

    fun hasCheckedInToday(game: GameState, today: LocalDate) = game.lastCheckIn == today
}
