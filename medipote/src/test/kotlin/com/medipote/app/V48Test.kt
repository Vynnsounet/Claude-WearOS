package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.PainEntry
import com.medipote.app.data.SleepNight
import com.medipote.app.domain.AppSearch
import com.medipote.app.domain.BodyView
import com.medipote.app.domain.DayFactors
import com.medipote.app.domain.DoctorReports
import com.medipote.app.domain.Pain
import com.medipote.app.domain.PainGroup
import com.medipote.app.domain.PainMoment
import com.medipote.app.domain.PainZone
import com.medipote.app.domain.ReportBlock
import com.medipote.app.domain.ReportPart
import com.medipote.app.ui.pain.painRect
import com.medipote.app.ui.pain.painZoneAt
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.48: the pain diary: where, when and how much out of 10, followed over time and ready for a doctor. */
class V48Test {
    private val today = LocalDate.of(2027, 7, 20)
    private fun at(back: Int, h: Int, m: Int = 0): LocalDateTime = today.minusDays(back.toLong()).atTime(h, m)
    private fun e(id: String, at: LocalDateTime, zones: List<String>, n: Int, kinds: List<String> = emptyList(), impacts: List<String> = emptyList(), note: String = "") =
        PainEntry(id, at, zones, n, emptyMap(), kinds, impacts, note)

    @Test
    fun theBodyIsFineEnoughForTheBackTheArmsAndTheLegs() {
        val back = PainZone.entries.filter { it.group == PainGroup.BACK }.map { it.label }
        assertTrue(back.any { it.contains("lombaires") })
        assertTrue(back.any { it.contains("dorsales hautes") } && back.any { it.contains("dorsales basses") })
        assertTrue(PainZone.CERVICAL.label.contains("Cervicales"))
        // the arms: shoulder, upper arm, elbow, forearm, wrist, hand, right and left
        listOf("Épaule", "Bras", "Coude", "Avant-bras", "Poignet", "Main").forEach { part ->
            assertTrue(part, PainZone.entries.count { it.group == PainGroup.ARMS && it.label.startsWith(part) } >= 2)
        }
        // the legs: hip, thigh, knee, leg, ankle, foot, right and left
        listOf("Hanche", "Cuisse", "Genou", "Jambe", "Cheville", "Pied").forEach { part ->
            assertTrue(part, PainZone.entries.count { it.group == PainGroup.LEGS && it.label.startsWith(part) } >= 2)
        }
        assertEquals("unique ids", PainZone.entries.size, PainZone.entries.map { it.id }.toSet().size)
        assertTrue(PainZone.WHOLE.views.isEmpty())
    }

    @Test
    fun everyPlaceCanBeTouchedOnTheFigure() {
        for (zone in PainZone.entries) {
            for (view in zone.views) {
                val r = painRect(zone, view)
                assertNotNull("$zone $view", r)
                assertTrue("$zone in the drawing", r!!.left >= 0f && r.right <= 100f && r.top >= 0f && r.bottom <= 220f)
                assertEquals("touching the middle of $zone from $view", zone, painZoneAt(view, (r.left + r.right) / 2, (r.top + r.bottom) / 2))
            }
        }
        // right is the person's own: on the front it is on the viewer's left, on the back on the right
        assertTrue(painRect(PainZone.KNEE_R, BodyView.FRONT)!!.left < 50f)
        assertTrue(painRect(PainZone.KNEE_R, BodyView.BACK)!!.left > 50f)
        // the back's own places do not exist on the front
        assertNull(painRect(PainZone.LUMBAR, BodyView.FRONT).takeIf { BodyView.FRONT in PainZone.LUMBAR.views })
        assertNull(painZoneAt(BodyView.FRONT, 50f, 80f).takeIf { it == PainZone.LUMBAR })
    }

    @Test
    fun aNoteNeedsAPlace_andIsCleaned() {
        val s = AppState()
        assertEquals("a note without a place is not kept", s, Pain.save(s, e("a", at(0, 14), emptyList(), 5)))
        val saved = Pain.save(s, e("a", at(0, 14), listOf("p_cervical", "p_cervical", "nope"), 14, listOf("stabbing", "x"), listOf("walk", "y"), "  très fort  "))
        val n = saved.painLog.single()
        assertEquals(listOf("p_cervical"), n.zones)
        assertEquals(10, n.intensity)
        assertEquals(listOf("stabbing"), n.kinds)
        assertEquals(listOf("walk"), n.impacts)
        assertEquals("très fort", n.note)
        // editing keeps one line; deleting takes it out
        val edited = Pain.save(saved, n.copy(intensity = 3))
        assertEquals(1, edited.painLog.size)
        assertEquals(3, edited.painLog.single().intensity)
        assertTrue(Pain.delete(edited, "a").painLog.isEmpty())
    }

    @Test
    fun severalNotesADay_inTheOrderOfTheDay() {
        var s = AppState()
        s = Pain.save(s, e("1", at(0, 14), listOf("p_cervical"), 8))
        s = Pain.save(s, e("2", at(0, 18), listOf("p_lumbar"), 6))
        s = Pain.save(s, e("3", at(0, 8), listOf("p_cervical"), 4))
        assertEquals(listOf("3", "1", "2"), Pain.on(s, today).map { it.id })
        assertEquals(listOf<Int?>(null, null, 8), Pain.dailyMax(s, today, 3))
    }

    @Test
    fun theSummaryTellsHowOftenHowMuchWhereAndWhen() {
        var s = AppState()
        s = Pain.save(s, e("1", at(0, 14), listOf("p_cervical"), 8, listOf("stabbing"), listOf("work")))
        s = Pain.save(s, e("2", at(0, 19), listOf("p_cervical", "p_lumbar"), 6, impacts = listOf("work")))
        s = Pain.save(s, e("3", at(2, 3), listOf("p_lumbar"), 7, impacts = listOf("sleep")))
        s = Pain.save(s, e("4", at(40, 10), listOf("p_knee_l"), 9))
        val sum = Pain.summary(s, today, 30)
        assertEquals(3, sum.entries)
        assertEquals(2, sum.daysWithPain)
        assertEquals(7.0, sum.average!!, 1e-9)
        assertEquals(8, sum.max)
        assertEquals(2, sum.strong)
        assertEquals(PainZone.CERVICAL.id, sum.zones.first().zone.id)
        assertEquals(2, sum.zones.first().count)
        assertEquals(7.0, sum.zones.first().average, 1e-9)
        assertEquals(PainMoment.AFTERNOON, PainMoment.of(at(0, 14)))
        assertEquals(PainMoment.NIGHT, PainMoment.of(at(2, 3)))
        assertEquals("work", sum.impacts.first().first)
        assertEquals(2, sum.impacts.first().second)
        // a longer look takes the older note in
        assertEquals(4, Pain.summary(s, today, 90).entries)
        val lines = Pain.lines(sum)
        assertTrue(lines.first().startsWith("3 notes sur 2 jours avec douleur"))
        assertTrue(lines.any { it.contains("cervicales") && it.contains("en moyenne") })
        assertTrue(lines.any { it.contains("travailler") || it.contains("dormir") })
        // nothing noted: nothing to say
        assertTrue(Pain.lines(Pain.summary(AppState(), today, 30)).isEmpty())
    }

    @Test
    fun theWordsGoWithTheNumber() {
        assertEquals("pas de douleur", Pain.word(0))
        assertEquals("légère", Pain.word(2))
        assertEquals("modérée", Pain.word(5))
        assertEquals("forte", Pain.word(8))
        assertEquals("très forte", Pain.word(10))
        assertEquals("Cervicales, nuque, Bas du dos (lombaires)", Pain.zoneLabels(listOf("p_cervical", "p_lumbar")))
    }

    @Test
    fun oldSavesLoad_andTheDiaryRoundTrips() {
        val old = AppRepository.JSON.decodeFromString(AppState.serializer(), """{"onboarded":true}""")
        assertTrue(old.painLog.isEmpty())
        val s = Pain.save(AppState(), e("a", at(0, 14), listOf("p_lumbar"), 7, listOf("burning"), listOf("walk"), "après le marché"))
        assertEquals(s, AppRepository.JSON.decodeFromString(AppState.serializer(), AppRepository.JSON.encodeToString(AppState.serializer(), s)))
    }

    private fun night(date: LocalDate, hours: Double): SleepNight {
        val bed = date.minusDays(1).atTime(23, 0)
        return SleepNight(date, bed, 15, bed.plusMinutes((hours * 60).toLong() + 15))
    }

    @Test
    fun theComparisonOfTheDaysIncludesThePain() {
        var s = AppState(onboarded = true)
        val dates = (1..45).map { today.minusDays(it.toLong()) }
        // every third night is short, and the pain is stronger the day after
        s = s.copy(sleep = dates.map { d -> night(d, if (d.toEpochDay() % 3 == 0L) 4.5 else 7.5) })
        dates.forEach { d -> s = Pain.save(s, e("p${d.toEpochDay()}", d.atTime(15, 0), listOf("p_lumbar"), if (d.toEpochDay() % 3 == 0L) 8 else 3)) }
        val said = DayFactors.effects(s, today).filter { it.outcome == "pain" }
        assertTrue("$said", said.any { it.key == "night_short" && it.worse && it.diff > 3.0 })
        val sentence = said.first { it.key == "night_short" }.sentence
        assertTrue(sentence.contains("Douleur") && sentence.contains("/10") && sentence.contains("jours avec"))
        // with no note of pain, the comparison does not exist
        assertTrue(DayFactors.effects(s.copy(painLog = emptyList()), today).none { it.outcome == "pain" })
    }

    @Test
    fun theReportCarriesTheDiary_onlyWhenThereIsOne() {
        assertFalse(ReportPart.PAIN in DoctorReports.availableParts(AppState()))
        var s = AppState(onboarded = true)
        s = Pain.save(s, e("1", at(0, 14), listOf("p_cervical"), 8, listOf("stabbing"), listOf("work"), "au bureau"))
        s = Pain.save(s, e("2", at(1, 18), listOf("p_lumbar", "p_hip_r"), 6))
        s = Pain.save(s, e("3", at(5, 9), listOf("p_lumbar"), 7))
        assertTrue(ReportPart.PAIN in DoctorReports.availableParts(s))
        val report = DoctorReports.build(s, today.atTime(10, 0), 180, setOf(ReportPart.PAIN))
        val section = report.sections.single()
        assertEquals("Journal de douleur", section.title)
        val facts = section.blocks.filterIsInstance<ReportBlock.Facts>().single().items.toMap()
        assertEquals("3", facts["Notes"])
        assertEquals("8/10", facts["Intensité la plus forte"])
        val tables = section.blocks.filterIsInstance<ReportBlock.Table>()
        assertEquals(listOf("Zone", "Notes", "Intensité moyenne", "Plus forte"), tables.first().headers)
        val notes = tables.last()
        assertEquals(3, notes.rows.size)
        assertTrue("the latest first", notes.rows.first()[1].contains("Cervicales"))
        assertTrue(section.blocks.filterIsInstance<ReportBlock.Chart>().isNotEmpty())
        assertTrue(section.blocks.filterIsInstance<ReportBlock.Paragraph>().last().text.contains("pas un diagnostic"))
        // without the part ticked, nothing of it
        assertTrue(DoctorReports.build(s, today.atTime(10, 0), 180, setOf(ReportPart.SLEEP)).sections.none { it.title == "Journal de douleur" })
    }

    @Test
    fun itIsFoundBySearch() {
        assertTrue(AppSearch.query(AppState(), "douleur").any { it.id == "pain" })
        assertTrue(AppSearch.query(AppState(), "mdph").any { it.id == "pain" })
        assertEquals("suivi?card=suivi:body&section=body:pain", (AppSearch.CATALOG.first { it.id == "pain" }.target as com.medipote.app.domain.SearchTarget.Route).route)
    }
}
