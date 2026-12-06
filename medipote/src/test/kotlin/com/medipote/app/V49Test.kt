package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.PainEntry
import com.medipote.app.domain.DoctorReports
import com.medipote.app.domain.Pain
import com.medipote.app.domain.PainPlaces
import com.medipote.app.domain.PainZone
import com.medipote.app.domain.ReportBlock
import com.medipote.app.domain.ReportPart
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.49: a finer body (finer places under each zone, a search) and an intensity for each place of a note. */
class V49Test {
    private val today = LocalDate.of(2027, 8, 3)
    private fun at(h: Int, back: Int = 0): LocalDateTime = today.minusDays(back.toLong()).atTime(h, 0)

    @Test
    fun theBodyHasAboutAHundredAndTwentyFinerPlaces() {
        assertTrue("${PainPlaces.DETAILS.size}", PainPlaces.DETAILS.size >= 110)
        assertEquals("unique ids", PainPlaces.ALL.size, PainPlaces.ALL.map { it.id }.toSet().size)
        assertEquals(PainZone.entries.size, PainPlaces.ZONES.size)
        // every finer place belongs to a zone of the figure, and is of its region
        PainPlaces.DETAILS.forEach { d ->
            val zone = PainZone.entries.firstOrNull { it.id == d.parent }
            assertNotNull(d.id, zone)
            assertEquals(d.id, zone!!.group, d.group)
        }
        assertEquals(7, PainPlaces.childrenOf(PainZone.HAND_R.id).size)
        assertEquals("p_hand_r", PainPlaces.zoneIdOf("p_hand_r:thumb"))
        assertEquals("p_hand_r", PainPlaces.zoneIdOf("p_hand_r"))
        assertEquals(null, PainPlaces.zoneIdOf("nope"))
    }

    @Test
    fun theNamesAgreeWithTheSide() {
        fun label(id: String) = PainPlaces.byId(id)!!.label
        assertEquals("Pouce droit", label("p_hand_r:thumb")); assertEquals("Pouce gauche", label("p_hand_l:thumb"))
        assertEquals("Paume droite", label("p_hand_r:palm")); assertEquals("Paume gauche", label("p_hand_l:palm"))
        assertEquals("Dos de la main droite", label("p_hand_r:back"))
        assertEquals("Rotule droite", label("p_knee_r:kneecap")); assertEquals("Creux du genou gauche", label("p_knee_l:hollow"))
        assertEquals("Tendon d'Achille droit", label("p_ankle_r:achilles")); assertEquals("Cheville gauche, côté intérieur", label("p_ankle_l:inner"))
        assertEquals("Lombaires basses (L4–L5)", label("p_lumbar:lower"))
        assertEquals("Coccyx", label("p_sacrum:coccyx"))
        assertEquals("Omoplate droite", label("p_shoulder_r:scapula"))
    }

    @Test
    fun aSearchFindsAPlaceByItsName() {
        assertTrue(PainPlaces.search("pouce droit").any { it.id == "p_hand_r:thumb" })
        assertFalse(PainPlaces.search("pouce droit").any { it.id == "p_hand_l:thumb" })
        assertTrue(PainPlaces.search("lombaires basses").any { it.id == "p_lumbar:lower" })
        assertTrue("accents and case do not matter", PainPlaces.search("COTE droit").any { it.id == "p_lumbar:side_r" })
        assertTrue(PainPlaces.search("genou").size >= 8)
        assertTrue(PainPlaces.search("").isEmpty())
        assertTrue(PainPlaces.search("a").isEmpty())
        assertTrue(PainPlaces.search("zzzzzz").isEmpty())
    }

    @Test
    fun eachPlaceOfANoteHasItsOwnIntensity() {
        val e = PainEntry("a", at(14), listOf("p_cervical", "p_lumbar"), 3, mapOf("p_cervical" to 6, "p_lumbar" to 8))
        val s = Pain.save(AppState(), e)
        val n = s.painLog.single()
        assertEquals("the note is worth its strongest place", 8, n.intensity)
        assertEquals(6, Pain.level(n, "p_cervical"))
        assertEquals(8, Pain.level(n, "p_lumbar"))
        assertEquals("Cervicales, nuque (6/10), Bas du dos (lombaires) (8/10)", Pain.placesWithLevels(n))
        // a place without its own level hurt as much as the note
        val old = PainEntry("o", at(9), listOf("p_cervical", "p_lumbar"), 5)
        assertEquals(5, Pain.level(old, "p_lumbar"))
        assertEquals("Cervicales, nuque, Bas du dos (lombaires)", Pain.placesWithLevels(old))
        // the same level everywhere is not repeated
        val same = Pain.save(AppState(), PainEntry("s", at(10), listOf("p_cervical", "p_lumbar"), 7, mapOf("p_cervical" to 7, "p_lumbar" to 7))).painLog.single()
        assertEquals("Cervicales, nuque, Bas du dos (lombaires)", Pain.placesWithLevels(same))
    }

    @Test
    fun theLevelsAreCleaned() {
        val e = PainEntry("a", at(14), listOf("p_cervical"), 2, mapOf("p_cervical" to 14, "p_lumbar" to 9, "nope" to 3))
        val n = Pain.save(AppState(), e).painLog.single()
        assertEquals(mapOf("p_cervical" to 10), n.levels)
        assertEquals(10, n.intensity)
    }

    @Test
    fun theSummaryCountsEachPlaceWithItsOwnLevel() {
        var s = AppState()
        s = Pain.save(s, PainEntry("1", at(14), listOf("p_cervical", "p_lumbar"), 8, mapOf("p_cervical" to 6, "p_lumbar" to 8)))
        s = Pain.save(s, PainEntry("2", at(18), listOf("p_cervical", "p_lumbar"), 9, mapOf("p_cervical" to 4, "p_lumbar" to 9)))
        s = Pain.save(s, PainEntry("3", at(9, 1), listOf("p_hand_r:thumb"), 5))
        val sum = Pain.summary(s, today, 30)
        val cervical = sum.zones.first { it.zone.id == "p_cervical" }
        assertEquals(2, cervical.count)
        assertEquals(5.0, cervical.average, 1e-9)
        assertEquals(6, cervical.max)
        val lumbar = sum.zones.first { it.zone.id == "p_lumbar" }
        assertEquals(8.5, lumbar.average, 1e-9)
        assertEquals(9, lumbar.max)
        assertEquals("Pouce droit", sum.zones.first { it.zone.id == "p_hand_r:thumb" }.zone.label)
        // the notes are worth their peaks
        assertEquals(7.333, sum.average!!, 0.01)
        assertEquals(9, sum.max)
    }

    @Test
    fun theReportShowsEachPlaceWithItsLevel() {
        var s = AppState(onboarded = true)
        s = Pain.save(s, PainEntry("1", at(14), listOf("p_cervical", "p_lumbar"), 8, mapOf("p_cervical" to 6, "p_lumbar" to 8)))
        s = Pain.save(s, PainEntry("2", at(9, 2), listOf("p_knee_l"), 4))
        val report = DoctorReports.build(s, today.atTime(10, 0), 90, setOf(ReportPart.PAIN))
        val tables = report.sections.single().blocks.filterIsInstance<ReportBlock.Table>()
        val notes = tables.last()
        assertTrue(notes.rows.any { it[1] == "Cervicales, nuque (6/10), Bas du dos (lombaires) (8/10)" && it[2] == "8" })
        assertTrue("a note with one level is not repeated", notes.rows.any { it[1] == "Genou gauche" && it[2] == "4" })
        assertTrue(tables.first().rows.any { it[0] == "Cervicales, nuque" && it[2] == "6.0/10" || it[0] == "Cervicales, nuque" && it[2] == "6,0/10" })
    }

    @Test
    fun oldNotesLoad_andTheLevelsRoundTrip() {
        val old = AppRepository.JSON.decodeFromString(
            AppState.serializer(),
            """{"painLog":[{"id":"x","at":"2027-08-03T14:00:00","zones":["p_lumbar"],"intensity":7}]}""",
        )
        assertEquals(7, Pain.level(old.painLog.single(), "p_lumbar"))
        assertTrue(old.painLog.single().levels.isEmpty())
        val s = Pain.save(AppState(), PainEntry("a", at(14), listOf("p_cervical", "p_lumbar"), 8, mapOf("p_cervical" to 6, "p_lumbar" to 8)))
        assertEquals(s, AppRepository.JSON.decodeFromString(AppState.serializer(), AppRepository.JSON.encodeToString(AppState.serializer(), s)))
    }
}
