package com.medipote.app

import com.medipote.app.data.AppState
import com.medipote.app.data.ConsumptionKind
import com.medipote.app.data.ConsumptionSettings
import com.medipote.app.data.DayEndSettings
import com.medipote.app.data.DoseTime
import com.medipote.app.data.PainEntry
import com.medipote.app.data.Settings
import com.medipote.app.data.Treatment
import com.medipote.app.domain.Consumptions
import com.medipote.app.domain.Mdph
import com.medipote.app.domain.Pain
import com.medipote.app.wear.WatchBridge
import com.medipote.sync.WatchAction
import com.medipote.sync.WatchReminder
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.51: what the phone tells the watch (more rings, consumptions, pain places) and what it records from it. */
class V51Test {
    private val day = LocalDate.of(2027, 9, 14)
    private fun at(h: Int, m: Int = 0, d: LocalDate = day) = d.atTime(h, m)

    private val base = AppState(onboarded = true)

    @Test
    fun theEndOfDayRingsOnTheWatchToo_andNotOnceTheDayIsNoted() {
        val s = base.copy(settings = Settings(dayEnd = DayEndSettings(enabled = true, minute = 21 * 60)))
        val rings = WatchBridge.snapshot(s, at(10)).reminders.filter { it.kind == WatchReminder.DAY_END }
        assertEquals(listOf(at(21), at(21, 0, day.plusDays(1))), rings.map { it.at })
        assertEquals("Ta journée 🌆", rings.first().title)
        assertTrue(rings.first().text.startsWith("Une minute pour ta journée"))
        // Off: nothing to ring.
        assertTrue(WatchBridge.snapshot(base, at(10)).reminders.none { it.kind == WatchReminder.DAY_END })
    }

    @Test
    fun aTaskOfTheMdphFileRingsOnTheWatchWithItsWords_untilItIsDone() {
        var f = Mdph.start(base, day, listOf("rqth")).mdph!!
        f = Mdph.setDue(f, "t_reports", day.plusDays(1))
        val s = base.copy(mdph = f)
        val ring = WatchBridge.snapshot(s, at(10)).reminders.single { it.kind == WatchReminder.MDPH }
        assertEquals(at(9, 0, day.plusDays(1)), ring.at)
        assertEquals("Dossier MDPH 🧾", ring.title)
        assertEquals(f.tasks.first { it.id == "t_reports" }.text, ring.text)
        val done = s.copy(mdph = Mdph.setTask(f, "t_reports", true, day))
        assertTrue(WatchBridge.snapshot(done, at(10)).reminders.none { it.kind == WatchReminder.MDPH })
    }

    @Test
    fun theWatchOnlyHearsOfWhatIsFollowed_withTheVapeInTens() {
        assertTrue(WatchBridge.snapshot(base, at(10)).consumptions.isEmpty())
        val s = base.copy(settings = Settings(consumption = ConsumptionSettings(enabled = true, kinds = listOf(ConsumptionKind.TOBACCO, ConsumptionKind.VAPE, ConsumptionKind.OTHER))))
        val list = WatchBridge.snapshot(s, at(10)).consumptions
        assertEquals(listOf("TOBACCO", "VAPE"), list.map { it.kind })
        assertEquals(listOf(1, 10), list.map { it.step })
        assertEquals(day.toString(), WatchBridge.snapshot(s, at(10)).countsDate)
    }

    @Test
    fun aConsumptionNotedOnTheWatchIsRecordedAtItsTime_onlyForAFollowedKind() {
        val s = base.copy(settings = Settings(consumption = ConsumptionSettings(enabled = true, kinds = listOf(ConsumptionKind.TOBACCO, ConsumptionKind.VAPE))))
        val one = WatchBridge.apply(s, WatchAction("a", WatchAction.CONSUMPTION, at(9).toString(), treatmentId = "TOBACCO", value = 1.0), at(10))
        assertEquals(1, Consumptions.totalOn(one, day, ConsumptionKind.TOBACCO))
        val puffs = WatchBridge.apply(one, WatchAction("b", WatchAction.CONSUMPTION, at(9, 5).toString(), treatmentId = "VAPE", value = 10.0), at(10))
        assertEquals(10, Consumptions.totalOn(puffs, day, ConsumptionKind.VAPE))
        // Taken back, never below zero.
        val back = WatchBridge.apply(puffs, WatchAction("c", WatchAction.CONSUMPTION, at(9, 6).toString(), treatmentId = "VAPE", value = -10.0), at(10))
        assertEquals(0, Consumptions.totalOn(back, day, ConsumptionKind.VAPE))
        assertEquals(0, Consumptions.totalOn(WatchBridge.apply(base, WatchAction("d", WatchAction.CONSUMPTION, at(9).toString(), treatmentId = "TOBACCO", value = 1.0), at(10)), day, ConsumptionKind.TOBACCO))
        // « Autre » needs a name: not from the wrist. A made-up kind is ignored.
        assertEquals(one, WatchBridge.apply(one, WatchAction("e", WatchAction.CONSUMPTION, at(9).toString(), treatmentId = "OTHER", value = 1.0), at(10)))
        assertEquals(one, WatchBridge.apply(one, WatchAction("f", WatchAction.CONSUMPTION, at(9).toString(), treatmentId = "NOPE", value = 1.0), at(10)))
    }

    @Test
    fun painPlacesAreTheLatestFirst_thenUsualOnes_andANoteFromTheWristGoesToTheDiary() {
        val usual = WatchBridge.snapshot(base, at(10)).painPlaces
        assertEquals("p_head", usual.first().id)
        assertEquals(usual.map { it.id }.distinct(), usual.map { it.id })
        val diary = Pain.save(base, PainEntry("x", at(8, 0, day.minusDays(1)), listOf("p_knee_r"), 5))
        assertEquals("p_knee_r", WatchBridge.snapshot(diary, at(10)).painPlaces.first().id)
        assertEquals(null, WatchBridge.snapshot(diary, at(10)).painToday)

        val noted = WatchBridge.apply(diary, WatchAction("w", WatchAction.PAIN, at(9, 30).toString(), treatmentId = "p_lumbar", value = 6.0), at(10))
        val entry = Pain.on(noted, day).single()
        assertEquals(listOf("p_lumbar"), entry.zones)
        assertEquals(6, entry.intensity)
        assertEquals(at(9, 30), entry.at)
        assertEquals(WatchBridge.FROM_WATCH, entry.note)
        assertEquals(6, WatchBridge.snapshot(noted, at(10)).painToday)
        // Delivered twice: still one note.
        assertEquals(1, Pain.on(WatchBridge.apply(noted, WatchAction("w", WatchAction.PAIN, at(9, 30).toString(), treatmentId = "p_lumbar", value = 6.0), at(10)), day).size)
        // An unknown place is ignored; the level is kept between 0 and 10.
        assertEquals(diary, WatchBridge.apply(diary, WatchAction("z", WatchAction.PAIN, at(9).toString(), treatmentId = "nope", value = 5.0), at(10)))
        assertEquals(10, Pain.on(WatchBridge.apply(base, WatchAction("y", WatchAction.PAIN, at(9).toString(), treatmentId = "p_head", value = 99.0), at(10)), day).single().intensity)
    }

    @Test
    fun thePillLimitRingsOnTheWatchWithTheTextOfThePhone() {
        val pill = Treatment("pill", name = "Pilule", doses = listOf(DoseTime(8 * 60)), startDate = day.minusDays(30), pill = com.medipote.app.data.PillPack(21, 7, false, day.minusDays(10)))
        val s = base.copy(treatments = listOf(pill))
        val rings = WatchBridge.snapshot(s, at(7)).reminders.filter { it.kind == WatchReminder.PILL_LIMIT }
        assertTrue(rings.isNotEmpty())
        assertTrue(rings.all { it.title.isNotBlank() && it.text.isNotBlank() })
        assertFalse(rings.any { it.ref.isEmpty() })
    }
}
