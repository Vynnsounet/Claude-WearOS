package com.medipote.sync

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchSyncTest {
    private val day = java.time.LocalDate.of(2026, 11, 12)
    private fun at(h: Int, m: Int = 0) = day.atTime(h, m)

    private val snapshot = WatchSnapshot(
        generatedAt = at(7).toString(), petName = "Pilou", streak = 6,
        doses = listOf(
            WatchDose("a", "Lévothyroxine 75 µg", "1 comprimé", at(7, 30).toString(), taken = true),
            WatchDose("b", "Metformine 1000 mg", "1 comprimé", at(8).toString()),
            WatchDose("c", "Amlodipine 5 mg", "1 gélule", at(12).toString()),
            WatchDose("d", "Metformine 1000 mg", "1 comprimé", at(8).plusDays(1).toString()),
        ),
        reminders = listOf(
            WatchReminder(WatchReminder.DOSE, at(8).toString(), at(8).toString()),
            WatchReminder(WatchReminder.FOLLOW_UP, at(8, 30).toString(), at(8).toString()),
            WatchReminder(WatchReminder.DOSE, at(12).toString(), at(12).toString()),
            WatchReminder(WatchReminder.WATER, at(11).toString()),
            WatchReminder(WatchReminder.WATER, at(9).plusDays(1).toString()),
        ),
        waterEnabled = true, waterDate = day.toString(), glasses = 7, goal = 8,
        prn = listOf(WatchPrn("ibu", "Ibuprofène 400 mg", "1 comprimé")),
    )

    @Test
    fun snapshotsAndActionsSurviveTheTrip() {
        assertEquals(snapshot, WatchSync.decodeSnapshot(WatchSync.encode(snapshot)))
        val action = WatchAction("id", WatchAction.TAKE, at(8, 2).toString(), doseKeys = listOf("b"))
        assertEquals(action, WatchSync.decodeAction(WatchSync.encode(action)))
        assertNull(WatchSync.decodeSnapshot("not json"))
        // A newer phone app may send fields this watch doesn't know.
        assertEquals("Pilou", WatchSync.decodeSnapshot("""{"generatedAt":"2026-11-12T07:00","petName":"Pilou","future":1}""")?.petName)
    }

    @Test
    fun theWatchRingsOnlyForWhatIsStillToDo() {
        assertEquals(5, WatchPlanner.pending(snapshot, at(7)).size)
        // The 8:00 dose taken on the watch: its reminder and its follow-up go away at once.
        val taken = WatchPlanner.apply(snapshot, WatchAction("1", WatchAction.TAKE, at(7, 50).toString(), doseKeys = listOf("b")))
        assertEquals(listOf(at(11), at(12), at(9).plusDays(1)), WatchPlanner.pending(taken, at(7, 51)).map { it.at })
        assertFalse(WatchPlanner.relevant(taken, snapshot.reminders[0], at(8)))
        assertTrue(WatchPlanner.relevant(snapshot, snapshot.reminders[0], at(8)))
        assertEquals("C'est l'heure 💊" to "Metformine 1000 mg (1 comprimé)", WatchPlanner.message(snapshot, snapshot.reminders[0], at(8)))
        // Water: no reminder once the goal is reached, and the count starts again the next day.
        val full = WatchPlanner.apply(snapshot, WatchAction("2", WatchAction.WATER, at(10).toString(), value = 1.0))
        assertEquals(8, WatchPlanner.glasses(full, day))
        assertFalse(WatchPlanner.relevant(full, snapshot.reminders[3], at(11)))
        assertEquals(0, WatchPlanner.glasses(full, day.plusDays(1)))
        assertTrue(WatchPlanner.relevant(full, snapshot.reminders[4], at(9).plusDays(1)))
        val next = WatchPlanner.apply(full, WatchAction("3", WatchAction.WATER, at(9).plusDays(1).toString(), value = 1.0))
        assertEquals(1, WatchPlanner.glasses(next, day.plusDays(1)))
    }

    @Test
    fun dosesHaveAStateAndANextOne() {
        assertEquals(WatchDoseState.TAKEN, WatchPlanner.state(snapshot.doses[0], at(9)))
        assertEquals(WatchDoseState.UPCOMING, WatchPlanner.state(snapshot.doses[1], at(7)))
        assertEquals(WatchDoseState.DUE, WatchPlanner.state(snapshot.doses[1], at(7, 45)))
        assertEquals(WatchDoseState.LATE, WatchPlanner.state(snapshot.doses[1], at(9)))
        assertEquals("b", WatchPlanner.next(snapshot, at(9))?.key)
        assertEquals(listOf("a", "b", "c"), WatchPlanner.dosesOn(snapshot, day).map { it.key })
        // The next day, yesterday's doses still waiting stay in sight.
        assertEquals(listOf("b", "c", "d"), WatchPlanner.dosesOn(snapshot, day.plusDays(1)).map { it.key })
        assertEquals("il y a 5 min", WatchPlanner.ago(at(7), at(7, 5)))
        assertEquals("il y a 3 h", WatchPlanner.ago(at(7), at(10, 20)))
    }

    @Test
    fun oxygenIsShownAtOnceAndKeepsWithinRange() {
        val saved = WatchPlanner.apply(snapshot, WatchAction("o", WatchAction.OXYGEN, at(9).toString(), value = 97.0))
        assertEquals(97, saved.lastOxygen)
        assertEquals(at(9).toString(), saved.lastOxygenAt)
        assertEquals(70, Oxygen.clamp(12))
        assertEquals(100, Oxygen.clamp(130))
        assertNull(Oxygen.advice(96))
        assertEquals("Un peu basse (sous 95 %).", Oxygen.advice(93))
        assertTrue(Oxygen.advice(90)!!.startsWith("Basse"))
        // A snapshot from an older phone app, without these fields, still reads.
        assertNull(WatchSync.decodeSnapshot("""{"generatedAt":"2026-11-12T07:00"}""")?.lastOxygen)
    }

    @Test
    fun napsShowAtOnceOnTheWatch() {
        val started = WatchPlanner.apply(snapshot, WatchAction("a", WatchAction.NAP_START, at(14, 10).toString()))
        assertEquals(at(14, 10).toString(), started.napSince)
        // A second "I fall asleep" doesn't restart it.
        assertEquals(started, WatchPlanner.apply(started, WatchAction("b", WatchAction.NAP_START, at(14, 20).toString())))
        val woke = WatchPlanner.apply(started, WatchAction("c", WatchAction.NAP_STOP, at(14, 40).toString()))
        assertNull(woke.napSince)
        assertEquals(30, woke.napMinutesToday)
        // A few seconds, or a timer forgotten overnight, count for nothing.
        val tooShort = WatchPlanner.apply(started, WatchAction("d", WatchAction.NAP_STOP, at(14, 10).plusSeconds(20).toString()))
        assertEquals(0, tooShort.napMinutesToday)
        assertEquals(0, WatchPlanner.apply(started, WatchAction("e", WatchAction.NAP_STOP, at(23, 0).toString())).napMinutesToday)
        assertNull(WatchPlanner.apply(started, WatchAction("f", WatchAction.NAP_CANCEL, at(14, 12).toString())).napSince)
        assertEquals(45, WatchPlanner.apply(snapshot, WatchAction("g", WatchAction.NAP, at(15).toString(), value = 45.0)).napMinutesToday)
        assertEquals("1 h 30", NapTimer.label(90))
    }

    @Test
    fun calmBreathingBreathesOutLongerThanIn() {
        assertTrue(Calm.EXHALE_MS > Calm.INHALE_MS)
        assertTrue(Calm.at(0).inhale)
        assertEquals(4, Calm.at(0).secondsLeft)
        assertTrue(Calm.at(3_999).inhale)
        assertFalse(Calm.at(4_000).inhale)
        assertEquals(6, Calm.at(4_000).secondsLeft)
        assertTrue(Calm.at(10_000).inhale)
        assertEquals(0.5f, Calm.fill(Calm.at(0)), 0.001f)
        assertEquals(1f, Calm.fill(Calm.at(4_000)), 0.001f)
        assertEquals("3114", Calm.HELP_NUMBER)
    }

    @Test
    fun heartRateWaitsForSteadyReadings() {
        assertNull(HeartRate.steady(listOf(70f, 71f, 72f)))
        assertNull(HeartRate.steady(listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)))
        assertEquals(72, HeartRate.steady(listOf(0f, 110f, 70f, 71f, 72f, 72f, 73f, 72f, 71f, 74f)))
        // Still moving around: not yet.
        assertNull(HeartRate.steady(listOf(60f, 65f, 70f, 75f, 80f, 85f, 90f, 95f)))
    }

    @Test
    fun anOlderSnapshotWithoutSymptomsStillLoads() {
        // A phone from before 1.20 sends no symptoms, missions or wins: they default to nothing.
        val old = """{"version":1,"generatedAt":"2026-11-12T08:00:00","petName":"Pilou"}"""
        val s = WatchSync.decodeSnapshot(old)!!
        assertTrue(s.symptoms.isEmpty() && s.missions.isEmpty())
        assertEquals(0, s.winsToday)
        val withThem = s.copy(symptoms = listOf(WatchSymptom("fatigue", "😴", "Fatigue", 3)), missions = listOf(WatchMission("tea", "🍵", "Boire")), winsToday = 2)
        assertEquals(withThem, WatchSync.decodeSnapshot(WatchSync.encode(withThem)))
        val action = WatchAction("x", WatchAction.SYMPTOM, "2026-11-12T08:00:00", treatmentId = "fatigue", value = 4.0)
        assertEquals(action, WatchSync.decodeAction(WatchSync.encode(action)))
    }

    // ---- 1.18: pill limit, end of day and MDPH rings; consumptions and pain from the wrist ----

    private val followed = WatchSnapshot(
        generatedAt = at(9).toString(), countsDate = day.toString(), painToday = 4,
        consumptions = listOf(
            WatchConsumption("TOBACCO", "🚬", "Cigarettes", today = 3, step = 1, unit = "cigarette"),
            WatchConsumption("VAPE", "💨", "Vape", today = 20, step = 10, unit = "bouffées"),
        ),
        painPlaces = listOf(WatchPainPlace("p_lumbar", "Bas du dos (lombaires)")),
    )

    @Test
    fun theWordedRemindersRingWithTheirOwnWords() {
        val r = WatchReminder(WatchReminder.DAY_END, at(21).toString(), "", "Ta journée 🌆", "Une minute pour ta journée, si tu veux.")
        val s = followed.copy(reminders = listOf(r))
        assertTrue(WatchPlanner.relevant(s, r, at(20)))
        assertEquals("Ta journée 🌆" to "Une minute pour ta journée, si tu veux.", WatchPlanner.message(s, r, at(21)))
        for (kind in listOf(WatchReminder.PILL_LIMIT, WatchReminder.MDPH)) {
            val w = WatchReminder(kind, at(22).toString(), "x", "Titre", "Texte")
            assertTrue(kind, WatchPlanner.relevant(s, w, at(20)))
            assertEquals(kind, "Titre" to "Texte", WatchPlanner.message(s, w, at(22)))
        }
        // Only what is still ahead is scheduled.
        assertEquals(listOf(r), WatchPlanner.pending(s, at(20)))
        assertTrue(WatchPlanner.pending(s, at(22)).isEmpty())
        assertEquals(setOf("PRODUCT", "PILL_LIMIT", "DAY_END", "MDPH"), WatchReminder.WORDED)
        assertEquals('2', WatchSync.HELLO_REMINDERS_EXTRA)
    }

    @Test
    fun aConsumptionNotedOnTheWristShowsAtOnce_andNeverGoesBelowZero() {
        val a = WatchAction("1", WatchAction.CONSUMPTION, at(10).toString(), treatmentId = "TOBACCO", value = 1.0)
        val one = WatchPlanner.apply(followed, a)
        assertEquals(4, one.consumptions.first { it.kind == "TOBACCO" }.today)
        assertEquals(20, one.consumptions.first { it.kind == "VAPE" }.today)
        val vape = WatchPlanner.apply(one, WatchAction("2", WatchAction.CONSUMPTION, at(10, 5).toString(), treatmentId = "VAPE", value = 10.0))
        assertEquals(30, vape.consumptions.first { it.kind == "VAPE" }.today)
        val low = WatchPlanner.apply(followed, WatchAction("3", WatchAction.CONSUMPTION, at(10).toString(), treatmentId = "TOBACCO", value = -10.0))
        assertEquals(0, low.consumptions.first { it.kind == "TOBACCO" }.today)
        assertEquals("3 aujourd'hui", WatchPlanner.consumptionText(followed, followed.consumptions.first(), day))
    }

    @Test
    fun theDaysCountsStartAgainAtMidnight() {
        val tomorrow = day.plusDays(1)
        assertEquals(0, WatchPlanner.consumedToday(followed, followed.consumptions.first(), tomorrow))
        assertEquals(null, WatchPlanner.painOn(followed, tomorrow))
        assertEquals(4, WatchPlanner.painOn(followed, day))
        val next = WatchPlanner.apply(followed, WatchAction("4", WatchAction.CONSUMPTION, tomorrow.atTime(8, 0).toString(), treatmentId = "VAPE", value = 10.0))
        assertEquals(tomorrow.toString(), next.countsDate)
        assertEquals(0, next.consumptions.first { it.kind == "TOBACCO" }.today)
        assertEquals(10, next.consumptions.first { it.kind == "VAPE" }.today)
        assertEquals(null, next.painToday)
    }

    @Test
    fun aPainNotedOnTheWristRaisesTheDaysStrongest_andKeepsTheHigher() {
        val six = WatchPlanner.apply(followed, WatchAction("5", WatchAction.PAIN, at(11).toString(), treatmentId = "p_lumbar", value = 6.0))
        assertEquals(6, six.painToday)
        assertEquals(6, WatchPlanner.apply(six, WatchAction("6", WatchAction.PAIN, at(12).toString(), treatmentId = "p_lumbar", value = 2.0)).painToday)
        assertEquals(10, WatchPlanner.apply(six, WatchAction("7", WatchAction.PAIN, at(12).toString(), treatmentId = "p_lumbar", value = 30.0)).painToday)
        val first = WatchPlanner.apply(WatchSnapshot(generatedAt = at(9).toString()), WatchAction("8", WatchAction.PAIN, at(9).toString(), treatmentId = "p_head", value = 0.0))
        assertEquals(0, first.painToday)
    }

    @Test
    fun anOlderSnapshotWithoutTheNewThingsStillLoads_andTheNewOnesRoundTrip() {
        val s = WatchSync.decodeSnapshot("""{"generatedAt":"2026-11-12T08:00:00"}""")!!
        assertTrue(s.consumptions.isEmpty() && s.painPlaces.isEmpty())
        assertEquals(null, s.painToday)
        assertEquals(followed, WatchSync.decodeSnapshot(WatchSync.encode(followed)))
        val action = WatchAction("p", WatchAction.PAIN, at(9).toString(), treatmentId = "p_lumbar", value = 7.0)
        assertEquals(action, WatchSync.decodeAction(WatchSync.encode(action)))
    }

    @Test
    fun respirationAndPressureTypedOnTheWatchAreVisibleAtOnce() {
        val r = WatchPlanner.apply(snapshot, WatchAction("r", WatchAction.RESPIRATION, at(9).toString(), value = 18.0))
        assertEquals(18, r.lastRespiration)
        assertEquals(at(9).toString(), r.lastRespirationAt)
        val bp = WatchPlanner.apply(snapshot, WatchAction("p", WatchAction.BLOOD_PRESSURE, at(9, 5).toString(), value = 128.0, value2 = 82.0))
        assertEquals(128, bp.lastSystolic)
        assertEquals(82, bp.lastDiastolic)
        // The second number survives the trip.
        val action = WatchAction("p", WatchAction.BLOOD_PRESSURE, at(9, 5).toString(), value = 128.0, value2 = 82.0)
        assertEquals(action, WatchSync.decodeAction(WatchSync.encode(action)))
        // An action from an older watch has no second number.
        assertEquals(0.0, WatchSync.decodeAction("{\"id\":\"x\",\"type\":\"WATER\",\"at\":\"${at(9)}\"}")!!.value2, 0.0)
    }

    @Test
    fun respirationIsCountedOverThirtySecondsThenDoubled() {
        assertEquals(16, Respiration.rate(8))
        assertEquals(Respiration.MIN, Respiration.rate(0))
        assertEquals(Respiration.MAX, Respiration.rate(500))
        assertEquals(null, Respiration.advice(16))
        assertTrue(Respiration.advice(26)!!.startsWith("Rapide"))
        assertTrue(Respiration.advice(9)!!.startsWith("Lente"))
    }

    @Test
    fun bloodPressureNeedsTheBigNumberFirst() {
        assertTrue(BloodPressure.valid(120, 80))
        assertFalse(BloodPressure.valid(80, 80))
        assertEquals(null, BloodPressure.advice(120, 78))
        assertTrue(BloodPressure.advice(142, 90)!!.contains("135/85"))
        assertTrue(BloodPressure.advice(85, 55)!!.startsWith("Basse"))
        assertEquals(BloodPressure.SYS_MAX, BloodPressure.clampSystolic(999))
    }
}
