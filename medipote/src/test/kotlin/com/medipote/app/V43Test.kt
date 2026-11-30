package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.ConsumptionKind
import com.medipote.app.data.ConsumptionSettings
import com.medipote.app.data.DoseTime
import com.medipote.app.data.PillPack
import com.medipote.app.data.Settings
import com.medipote.app.data.SleepNight
import com.medipote.app.data.SleepSettings
import com.medipote.app.data.Treatment
import com.medipote.app.domain.AppSearch
import com.medipote.app.domain.Consumptions
import com.medipote.app.domain.DoctorReports
import com.medipote.app.domain.EventKind
import com.medipote.app.domain.ReportBlock
import com.medipote.app.domain.ReportPart
import com.medipote.app.domain.SettingsIndex
import com.medipote.app.domain.Timeline
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.43: following what one drinks, smokes or takes: only if chosen, never scored, never shared by itself. */
class V43Test {
    private val today = LocalDate.of(2027, 1, 20)
    private fun d(back: Int) = today.minusDays(back.toLong())

    private fun on(kinds: List<ConsumptionKind> = ConsumptionKind.entries, since: LocalDate? = d(60)) =
        AppState(onboarded = true, settings = Settings(consumption = ConsumptionSettings(enabled = true, kinds = kinds, since = since), sleep = SleepSettings(sensitiveFactors = true)))

    @Test
    fun itIsOffByDefault_andOldSavesLoad() {
        assertFalse(Consumptions.enabled(AppState()))
        assertTrue(Consumptions.kinds(AppState()).isEmpty())
        val old = AppRepository.JSON.decodeFromString(AppState.serializer(), """{"onboarded":true}""")
        assertTrue(old.consumptions.isEmpty())
        assertFalse(old.settings.consumption.enabled)
        // turned on but nothing chosen: nothing is shown
        assertFalse(Consumptions.enabled(AppState(settings = Settings(consumption = ConsumptionSettings(enabled = true, kinds = emptyList())))))
    }

    @Test
    fun aDayKeepsOneLinePerKind_zeroRemovesIt_andItRoundTrips() {
        var s = on()
        s = Consumptions.set(s, today, ConsumptionKind.ALCOHOL, "", 2)
        assertEquals(2, Consumptions.countOn(s, today, ConsumptionKind.ALCOHOL))
        s = Consumptions.add(s, today, ConsumptionKind.ALCOHOL, "", 1)
        assertEquals(3, Consumptions.totalOn(s, today, ConsumptionKind.ALCOHOL))
        s = Consumptions.add(s, today, ConsumptionKind.ALCOHOL, "", -9)
        assertEquals("never below zero", 0, Consumptions.totalOn(s, today, ConsumptionKind.ALCOHOL))
        assertTrue(s.consumptions.isEmpty())
        // a cap, so a slip of the finger is not a number
        assertEquals(Consumptions.MAX_PER_DAY, Consumptions.totalOn(Consumptions.set(on(), today, ConsumptionKind.TOBACCO, "", 5000), today, ConsumptionKind.TOBACCO))
        val full = Consumptions.set(on(), today, ConsumptionKind.CANNABIS, "", 1)
        assertEquals(full, AppRepository.JSON.decodeFromString(AppState.serializer(), AppRepository.JSON.encodeToString(AppState.serializer(), full)))
    }

    @Test
    fun otherKeepsItsOwnName() {
        var s = on()
        s = Consumptions.set(s, today, ConsumptionKind.OTHER, "  tilleul ", 1)
        s = Consumptions.set(s, today, ConsumptionKind.OTHER, "kava", 2)
        assertEquals(1, Consumptions.countOn(s, today, ConsumptionKind.OTHER, "tilleul"))
        assertEquals(3, Consumptions.totalOn(s, today, ConsumptionKind.OTHER))
        assertEquals(listOf("tilleul", "kava").toSet(), Consumptions.otherNames(s, today).toSet())
    }

    @Test
    fun aConsumptionFeedsMaSoiree_andRemovingItTakesItBack() {
        var s = on()
        s = Consumptions.set(s, d(1), ConsumptionKind.ALCOHOL, "", 1)
        assertEquals(listOf("alcohol=little"), s.evenings[d(1).toString()])
        s = Consumptions.set(s, d(1), ConsumptionKind.ALCOHOL, "", 4)
        assertEquals(listOf("alcohol=lots"), s.evenings[d(1).toString()])
        s = Consumptions.set(s, d(1), ConsumptionKind.TOBACCO, "", 3)
        assertEquals(setOf("alcohol=lots", "nicotine"), s.evenings[d(1).toString()]!!.toSet())
        s = Consumptions.set(s, d(1), ConsumptionKind.ALCOHOL, "", 0)
        assertEquals(listOf("nicotine"), s.evenings[d(1).toString()])
        s = Consumptions.set(s, d(1), ConsumptionKind.TOBACCO, "", 0)
        assertNull(s.evenings[d(1).toString()])
    }

    @Test
    fun aFactorTickedByHandIsNotTouchedByAnEmptyCount() {
        // nothing was noted here, so setting zero here changes nothing there
        val s = on().copy(evenings = mapOf(d(2).toString() to listOf("alcohol", "coffee")))
        val after = Consumptions.set(s, d(2), ConsumptionKind.ALCOHOL, "", 0)
        assertEquals(listOf("alcohol", "coffee"), after.evenings[d(2).toString()])
    }

    @Test
    fun theWeekCountsDaysWithoutFromTheDayItWasTurnedOn() {
        var s = on(since = d(3))
        s = Consumptions.set(s, d(0), ConsumptionKind.ALCOHOL, "", 2)
        s = Consumptions.set(s, d(2), ConsumptionKind.ALCOHOL, "", 1)
        val w = Consumptions.summary(s, ConsumptionKind.ALCOHOL, today)
        assertEquals(3, w.total)
        assertEquals(2, w.daysWith)
        // 4 days since it was turned on: not 7 « days without » it could not have noted
        assertEquals(4, w.days)
        assertEquals(2, w.daysWithout)
        assertEquals("3 verres · 2 jours sans", Consumptions.weekLine(w))
        assertEquals("Rien noté · 4 jours sans", Consumptions.weekLine(Consumptions.summary(on(since = d(3)), ConsumptionKind.TOBACCO, today)))
    }

    @Test
    fun theAlcoholReferenceIsPlain_andOnlyAReference() {
        val text = Consumptions.alcoholReference(Consumptions.summary(on(), ConsumptionKind.ALCOHOL, today))
        assertTrue(text.contains("10 verres par semaine") && text.contains("2 par jour"))
    }

    @Test
    fun treatmentNotesAreGeneral_andOnlyForWhatIsFollowed() {
        val pill = Treatment("p", name = "Pilule", doses = listOf(DoseTime(8 * 60)), startDate = d(100), pill = PillPack(packStart = d(10)))
        val sedative = Treatment("z", drugId = "zolpidem", name = "Zolpidem", doses = listOf(DoseTime(22 * 60)), startDate = d(100))
        val para = Treatment("para", drugId = "paracetamol", name = "Doliprane", doses = listOf(DoseTime(8 * 60)), startDate = d(100))
        val s = on().copy(treatments = listOf(pill, sedative, para))
        val notes = Consumptions.notes(s, today)
        assertTrue("$notes", notes.any { it.kind == ConsumptionKind.TOBACCO && it.treatment == pill.displayName })
        assertTrue("$notes", notes.any { it.kind == ConsumptionKind.CANNABIS && it.treatment == sedative.displayName })
        assertTrue("$notes", notes.any { it.kind == ConsumptionKind.ALCOHOL && it.treatment == sedative.displayName })
        assertTrue("$notes", notes.any { it.kind == ConsumptionKind.ALCOHOL && it.treatment == para.displayName })
        // only the kinds followed
        val onlyTobacco = Consumptions.notes(on(listOf(ConsumptionKind.TOBACCO)).copy(treatments = listOf(pill, sedative, para)), today)
        assertTrue(onlyTobacco.all { it.kind == ConsumptionKind.TOBACCO })
        // off: nothing
        assertTrue(Consumptions.notes(AppState(treatments = listOf(pill, sedative)), today).isEmpty())
    }

    @Test
    fun theHelpNumbersAreTheRealOnes() {
        val byName = Consumptions.HELP.associateBy { it.name }
        assertEquals("39 89", byName.getValue("Tabac Info Service").number)
        assertEquals("0 980 980 930", byName.getValue("Alcool Info Service").number)
        assertEquals("0 800 23 13 13", byName.getValue("Drogues Info Service").number)
        Consumptions.HELP.forEach { assertEquals(it.number.replace(" ", ""), it.dial) }
    }

    private fun night(date: LocalDate, hours: Double): SleepNight {
        val bed = date.minusDays(1).atTime(23, 0)
        return SleepNight(date, bed, 15, bed.plusMinutes((hours * 60).toLong() + 15))
    }

    @Test
    fun theNightsAndDaysComparisonUsesWhatWasNoted_butSaysNothingWithTooFewDays() {
        var s = on()
        s = s.copy(sleep = (1..24).map { night(d(it), if (it % 2 == 0) 5.5 else 7.5) })
        // drinks on the evenings before the short nights
        (1..24).filter { it % 2 == 0 }.forEach { s = Consumptions.set(s, d(it).minusDays(1), ConsumptionKind.ALCOHOL, "", 3) }
        val said = Consumptions.effects(s, today)
        assertTrue("it says what went together: $said", said.any { it.contains("Alcool") && it.contains("de moins") })
        // four evenings are not enough to say anything
        var few = on().copy(sleep = (1..24).map { night(d(it), if (it <= 4) 5.5 else 7.5) })
        (1..4).forEach { few = Consumptions.set(few, d(it).minusDays(1), ConsumptionKind.ALCOHOL, "", 3) }
        assertTrue(Consumptions.effects(few, today).isEmpty())
        // and nothing when it is off
        assertTrue(Consumptions.effects(s.copy(settings = s.settings.copy(consumption = ConsumptionSettings())), today).isEmpty())
    }

    @Test
    fun theTimelineShowsTheWeeksNoted_onlyWhenFollowed() {
        var s = on()
        s = Consumptions.set(s, d(2), ConsumptionKind.ALCOHOL, "", 2)
        s = Consumptions.set(s, d(3), ConsumptionKind.ALCOHOL, "", 1)
        val events = Timeline.events(s, d(30), today).filter { it.kind == EventKind.HABIT }
        assertTrue(events.isNotEmpty())
        assertTrue(events.any { it.title.startsWith("Alcool : ") })
        assertTrue(Timeline.events(s.copy(settings = s.settings.copy(consumption = ConsumptionSettings())), d(30), today).none { it.kind == EventKind.HABIT })
    }

    @Test
    fun theDoctorReportOnlyHasItWhenTicked() {
        var s = on().copy(sleep = (1..10).map { night(d(it), 7.0) })
        s = Consumptions.set(s, d(2), ConsumptionKind.ALCOHOL, "", 2)
        assertTrue(ReportPart.SLEEP_PRIVATE in DoctorReports.availableParts(s))
        val without = DoctorReports.build(s, today.atTime(10, 0), 30, setOf(ReportPart.SLEEP))
        assertTrue(without.sections.none { it.title == ReportPart.SLEEP_PRIVATE.label })
        val with = DoctorReports.build(s, today.atTime(10, 0), 30, setOf(ReportPart.SLEEP_PRIVATE))
        val facts = with.sections.single().blocks.filterIsInstance<ReportBlock.Facts>().single().items
        assertTrue(facts.any { it.first.startsWith("Alcool (quantités") && it.second.contains("2 sur") })
    }

    @Test
    fun itIsFoundBySearchAndInTheSettings() {
        assertTrue(AppSearch.query(AppState(), "alcool").any { it.id == "consumption" })
        assertTrue(AppSearch.query(AppState(), "cigarette").any { it.id == "consumption" })
        assertTrue(SettingsIndex.query("tabac").any { it.group == "health" })
    }

    @Test
    fun theSleepingPillsKeepTheirAlcoholWarning_besideTheirTimingAdvice() {
        // the timing advice used to replace the alcohol warning of these two: both must be there
        listOf("zolpidem", "zopiclone").forEach { id ->
            val notes = com.medipote.app.domain.Precautions.notes(id)
            assertTrue(id, notes.any { it.emoji == "🍷" })
            assertTrue(id, notes.any { it.emoji == "🌙" })
        }
    }
}
