package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.DoseTime
import com.medipote.app.data.PillPack
import com.medipote.app.data.PillType
import com.medipote.app.data.Settings
import com.medipote.app.data.Treatment
import com.medipote.app.domain.AppSearch
import com.medipote.app.domain.Lateness
import com.medipote.app.domain.PackPhase
import com.medipote.app.domain.Pause
import com.medipote.app.domain.PillMissed
import com.medipote.app.domain.PillSituation
import com.medipote.app.domain.PillTone
import com.medipote.app.domain.Schedule
import com.medipote.app.domain.DoseState
import com.medipote.app.notifications.AlarmKind
import com.medipote.app.notifications.ReminderPlanner
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.46: a forgotten pill: the time left by type, where in the pack, what to do, and the reminders before the limit. */
class V46Test {
    private val day = LocalDate.of(2027, 5, 10)

    private fun pill(type: PillType? = null, drug: String? = null, active: Int = 21, brk: Int = 7, placebo: Boolean = false, start: LocalDate = day, minute: Int = 21 * 60) =
        Treatment("p", drugId = drug, name = "Pilule", doses = listOf(DoseTime(minute)), startDate = start, pill = PillPack(active, brk, placebo, start, type))

    private fun advice(
        type: PillType = PillType.COMBINED, phase: PackPhase = PackPhase.START, late: Lateness = Lateness.BEYOND, sex: Boolean? = false, vomit: Boolean = false,
    ) = PillMissed.advise(PillSituation(type, phase, late, sex, vomit))

    @Test
    fun theTimeLeftDependsOnTheTypeOfPill() {
        assertEquals(12, PillType.COMBINED.windowHours)
        assertEquals(12, PillType.DESOGESTREL.windowHours)
        assertEquals(3, PillType.LEVONORGESTREL.windowHours)
        assertEquals(24, PillType.DROSPIRENONE.windowHours)
        assertEquals("unknown: the shortest one", 3, PillType.UNKNOWN.windowHours)
        val at = day.atTime(21, 0)
        assertEquals(day.plusDays(1).atTime(9, 0), PillMissed.deadline(at, PillType.COMBINED))
        assertEquals(day.atTime(23, 30), PillMissed.soonAt(at, PillType.LEVONORGESTREL))
        assertEquals(day.plusDays(1).atTime(8, 0), PillMissed.soonAt(at, PillType.COMBINED))
    }

    @Test
    fun theTypeIsWorkedOutForWhatWasSetUpBefore() {
        assertEquals(PillType.DESOGESTREL, PillMissed.typeOf(pill(drug = "desogestrel", active = 28, brk = 0)))
        assertEquals(PillType.COMBINED, PillMissed.typeOf(pill(drug = "levonorgestrel_ee")))
        assertEquals(PillType.COMBINED, PillMissed.typeOf(pill()))
        assertEquals("no pause and no name: the cautious one", PillType.UNKNOWN, PillMissed.typeOf(pill(active = 28, brk = 0)))
        assertEquals(PillType.LEVONORGESTREL, PillMissed.typeOf(pill(type = PillType.LEVONORGESTREL, drug = "desogestrel")))
        val old = AppRepository.JSON.decodeFromString(PillPack.serializer(), """{"activeDays":28,"breakDays":0,"packStart":"2027-05-01"}""")
        assertNull(old.type)
    }

    @Test
    fun thePhaseOfThePackComesFromTheDay() {
        val p21 = PillPack(21, 7, false, day)
        fun at(i: Int) = PillMissed.phase(p21, day.plusDays(i.toLong()))
        assertEquals(PackPhase.START, at(0)); assertEquals(PackPhase.START, at(6))
        assertEquals(PackPhase.MIDDLE, at(7)); assertEquals(PackPhase.MIDDLE, at(13))
        assertEquals(PackPhase.END, at(14)); assertEquals(PackPhase.END, at(20))
        assertEquals(PackPhase.BREAK, at(21)); assertEquals(PackPhase.BREAK, at(27))
        assertEquals("the next pack starts again", PackPhase.START, at(28))
        // 24 + 4: the last week of pills is the seven before the pause
        val p24 = PillPack(24, 4, false, day)
        assertEquals(PackPhase.MIDDLE, PillMissed.phase(p24, day.plusDays(16))); assertEquals(PackPhase.END, PillMissed.phase(p24, day.plusDays(17)))
        assertEquals(PackPhase.BREAK, PillMissed.phase(p24, day.plusDays(24)))
    }

    @Test
    fun insideTheTimeLeft_nothingMoreToDo() {
        val a = advice(late = Lateness.WITHIN)
        assertEquals(PillTone.FINE, a.tone)
        assertEquals(0, a.condomDays)
        assertFalse(a.emergency || a.emergencyIfSex || a.pregnancyTest || a.skipBreak)
        assertTrue(a.steps.first().contains("Prends le comprimé oublié maintenant"))
    }

    @Test
    fun pastTheTimeLeft_aCondomForSevenDays_andTheEmergencyOnlyAtTheStart() {
        val start = advice(phase = PackPhase.START, sex = true)
        assertEquals(PillTone.QUICK, start.tone)
        assertEquals(7, start.condomDays)
        assertTrue(start.emergency)
        assertTrue(start.steps.any { it.contains("préservatif") && it.contains("7 jours") })
        // no sex: a precaution, no emergency
        val noSex = advice(phase = PackPhase.START, sex = false)
        assertEquals(PillTone.CAUTION, noSex.tone)
        assertFalse(noSex.emergency || noSex.emergencyIfSex)
        assertEquals(7, noSex.condomDays)
        // the person does not say: it is said as a condition
        val unsaid = advice(phase = PackPhase.START, sex = null)
        assertTrue(unsaid.emergencyIfSex && !unsaid.emergency && unsaid.pregnancyTest)
    }

    @Test
    fun inTheMiddleOfThePack_onePillIsNotAnEmergency_twoAre() {
        val one = advice(phase = PackPhase.MIDDLE, late = Lateness.BEYOND, sex = true)
        assertFalse(one.emergency)
        assertEquals(7, one.condomDays)
        assertTrue(one.steps.any { it.contains("7 comprimés d'avant") })
        val two = advice(phase = PackPhase.MIDDLE, late = Lateness.TWO_OR_MORE, sex = true)
        assertTrue(two.emergency)
        assertTrue(two.steps.first().contains("dernier comprimé oublié"))
    }

    @Test
    fun atTheEndOfThePack_thePauseIsSkipped() {
        val a = advice(phase = PackPhase.END, late = Lateness.BEYOND, sex = true)
        assertTrue(a.skipBreak)
        assertFalse(a.emergency)
        assertTrue(a.steps.any { it.contains("sans pause ni placebos") })
        assertTrue(advice(phase = PackPhase.END, late = Lateness.TWO_OR_MORE, sex = true).emergency)
    }

    @Test
    fun aPlaceboOrABreakDay_hasNothingToCatchUp() {
        val a = advice(phase = PackPhase.BREAK, late = Lateness.TWO_OR_MORE, sex = true)
        assertEquals(PillTone.FINE, a.tone)
        assertEquals(0, a.condomDays)
        assertFalse(a.emergency)
        assertTrue(a.steps.any { it.contains("sans retarder") })
    }

    @Test
    fun aPillWithoutAPause_losesItsProtectionOnceTheTimeIsPast() {
        for (t in listOf(PillType.DESOGESTREL, PillType.LEVONORGESTREL, PillType.DROSPIRENONE, PillType.UNKNOWN)) {
            val fine = advice(type = t, phase = PackPhase.START, late = Lateness.WITHIN)
            assertEquals("$t", PillTone.FINE, fine.tone)
            val late = advice(type = t, phase = PackPhase.MIDDLE, late = Lateness.BEYOND, sex = true)
            assertTrue("$t", late.emergency)
            assertEquals(7, late.condomDays)
            assertFalse("$t: no pause to skip", late.skipBreak)
        }
    }

    @Test
    fun aVomitingCountsAsAForgottenPill() {
        val a = advice(late = Lateness.WITHIN, vomit = true)
        assertEquals(7, a.condomDays)
        assertTrue(a.steps.any { it.contains("vomi") })
    }

    @Test
    fun whatTheAppAlreadyKnows_preSelectsTheAnswer() {
        val t = pill(minute = 8 * 60)
        val s = AppState(onboarded = true, treatments = listOf(t))
        // today's pill, six hours late
        val late = PillMissed.detect(s, day.atTime(14, 0))
        assertEquals(360, late.lateMinutes)
        assertEquals(Lateness.WITHIN, PillMissed.guess(PillType.COMBINED, late))
        assertEquals(Lateness.BEYOND, PillMissed.guess(PillType.LEVONORGESTREL, late))
        // nothing late, nothing forgotten: it asks
        assertNull(PillMissed.guess(PillType.COMBINED, PillMissed.detect(s, day.atTime(7, 0))))
        // two days forgotten
        val d = PillMissed.detect(s, day.plusDays(2).atTime(7, 0))
        assertTrue(d.missedCount >= 2)
        assertEquals(Lateness.TWO_OR_MORE, PillMissed.guess(PillType.COMBINED, d))
    }

    @Test
    fun aPillCanStillBeLoggedWithinItsTimeLeft_pastMidnight() {
        // 21:00 pill, 12 h left: 08:00 the next morning is late, not forgotten
        val s = AppState(onboarded = true, treatments = listOf(pill(minute = 21 * 60, start = day.minusDays(3))))
        val logs = emptyMap<String, com.medipote.app.data.DoseLog>()
        fun stateAt(h: Int, m: Int = 0) = Schedule.itemsOn(s.treatments, logs, day, day.plusDays(1).atTime(h, m)).single().state
        assertEquals(DoseState.OVERDUE, stateAt(8))
        assertEquals(DoseState.MISSED, stateAt(9, 30))
    }

    @Test
    fun theRemindersComeBeforeAndAtTheLimit_andNotOnceTaken() {
        val s = AppState(onboarded = true, treatments = listOf(pill(minute = 9 * 60, start = day.minusDays(2))), settings = Settings(notificationsEnabled = true))
        val now = day.atTime(7, 0)
        val alarms = ReminderPlanner.plan(s, now).filter { it.kind == AlarmKind.PILL_LIMIT }
        // 9:00 pill, 12 h: a word at 20:00, the limit at 21:00
        assertTrue(alarms.any { it.time == day.atTime(20, 0) && it.ref.startsWith("soon|") })
        assertTrue(alarms.any { it.time == day.atTime(21, 0) && it.ref.startsWith("late|") })
        // the pill taken: nothing
        val taken = com.medipote.app.data.DoseLog(
            "p@$day@540", "p", day.atTime(9, 0), day.atTime(9, 5), com.medipote.app.data.TakeStatus.ON_TIME, 0,
        )
        val after = ReminderPlanner.plan(s.copy(doseLogs = listOf(taken)), now).filter { it.kind == AlarmKind.PILL_LIMIT }
        assertTrue(after.none { it.time.toLocalDate() == day })
        // a pause of the soft reminders does not silence them; a pause with the doses does
        assertFalse(Pause.silences(com.medipote.app.data.ReminderPause(), AlarmKind.PILL_LIMIT))
        assertTrue(Pause.silences(com.medipote.app.data.ReminderPause(doses = true), AlarmKind.PILL_LIMIT))
    }

    @Test
    fun theHelpNumberAndTheEmergencyAreThereAndFindable() {
        assertEquals("0 800 08 11 11", PillMissed.HELP_NUMBER)
        assertEquals("0800081111", PillMissed.HELP_DIAL)
        assertTrue(PillMissed.EMERGENCY.any { it.contains("sans ordonnance") })
        assertTrue(PillMissed.EMERGENCY.any { it.contains("3 jours") && it.contains("5 jours") })
        assertTrue(PillMissed.SOURCES.contains("à faire relire par un professionnel"))
        assertTrue(AppSearch.query(AppState(), "pilule oubliée").any { it.id == "pill_missed" })
        assertTrue(AppSearch.query(AppState(), "contraception d'urgence").any { it.id == "pill_missed" })
        assertNotNull(AppSearch.CATALOG.firstOrNull { it.id == "pill_missed" })
    }
}
