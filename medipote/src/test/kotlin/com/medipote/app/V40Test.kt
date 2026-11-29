package com.medipote.app

import com.medipote.app.data.AppState
import com.medipote.app.data.Profile
import com.medipote.app.data.Settings
import com.medipote.app.domain.AppSearch
import com.medipote.app.domain.SearchTarget
import com.medipote.app.domain.Subjects
import com.medipote.app.ui.HubCatalog
import com.medipote.app.ui.Interest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.40: the app by subject: where things moved, and that every old way to reach them still leads there. */
class V40Test {
    private val hubs = setOf(Subjects.SOINS, Subjects.SUIVI, Subjects.BILAN, Subjects.MOI)

    @Test
    fun oldCardsLeadToTheirNewPlace() {
        assertEquals(Subjects.resolve("suivi:symptoms"), com.medipote.app.domain.Target("suivi", "suivi:body", "suivi:symptoms"))
        assertEquals("treatments?card=soins:docs&section=soins:vaccines", Subjects.resolve("soins:vaccines").route)
        assertEquals("treatments?card=soins:docs&section=suivi:labs", Subjects.resolve("suivi:labs").route)
        assertEquals("bilan?card=suivi:checkup", Subjects.resolve("suivi:checkup").route)
        assertEquals("moi?card=moi:companion&section=moi:shop", Subjects.resolve("moi:shop").route)
        assertEquals("suivi?card=suivi:mind&section=mieux:softday", Subjects.resolve("mieux:softday").route)
        assertEquals("suivi?card=suivi:sleep&section=stats:sleep", Subjects.resolve("stats:sleep").route)
        // a card that did not move stays put, with no section
        assertEquals("suivi?card=suivi:sleep", Subjects.resolve("suivi:sleep").route)
        assertEquals("treatments?card=soins:agenda", Subjects.resolve("soins:agenda").route)
    }

    @Test
    fun everyOldKeyStillLandsOnACardOfTheNewMap() {
        val old = listOf(
            "soins:treatments", "soins:pill", "soins:agenda", "soins:docs", "soins:vaccines", "suivi:journal", "suivi:calendar", "suivi:labs",
            "suivi:timeline", "suivi:checkup", "suivi:sleep", "suivi:measures", "suivi:cycle", "suivi:symptoms", "mieux:softday", "mieux:feel",
            "mieux:rituals", "mieux:me", "moi:stats", "moi:year", "moi:shop", "moi:badges",
        )
        val cards = HubCatalog.EVERYTHING.map { it.key }.toSet()
        for (k in old) {
            val t = Subjects.resolve(k)
            assertTrue("$k → ${t.hub}", t.hub in hubs)
            assertTrue("$k → ${t.card} is a card of the new map", t.card in cards)
        }
    }

    @Test
    fun theSectionsOfASubjectAllComeBackToIt() {
        for ((card, sections) in Subjects.SECTIONS) {
            for (s in sections) {
                val t = Subjects.resolve(s)
                assertEquals("$s of $card", card, t.card)
            }
        }
    }

    @Test
    fun everySearchResultOpensATabThatExists() {
        for (e in AppSearch.CATALOG) {
            val t = e.target as? SearchTarget.Route ?: continue
            val tab = t.route.substringBefore('?')
            if ("?card=" in t.route) assertTrue("${e.id} → $tab", tab in hubs)
        }
    }

    @Test
    fun eachSubjectHasItsOwnColour_theSameWhereverItShows() {
        val subjects = listOf("suivi:sleep", "suivi:body", "suivi:cycle", "suivi:mind", "suivi:habits", "suivi:journal", "soins:treatments")
        assertEquals(subjects.size, subjects.map { Subjects.color(it) }.toSet().size)
        // a section carries the colour of its subject
        assertEquals(Subjects.color("suivi:sleep"), Subjects.color("stats:sleep"))
        assertEquals(Subjects.color("suivi:body"), Subjects.color("suivi:symptoms"))
        assertEquals(Subjects.color("soins:docs"), Subjects.color("soins:vaccines"))
        assertNotEquals(Subjects.color("suivi:mind"), Subjects.color("suivi:body"))
    }

    @Test
    fun theMapHasFourTabs_andMieuxEtreIsGone() {
        val pages = HubCatalog.cards(AppState(profile = Profile("A", menstruating = true)))
        assertEquals(listOf("Soins", "Suivi", "Bilan", "Moi"), pages.map { it.first })
        val suivi = pages.first { it.first == "Suivi" }.second.map { it.key }
        assertEquals(listOf("suivi:sleep", "suivi:body", "suivi:cycle", "suivi:mind", "suivi:habits", "suivi:journal"), suivi)
        assertEquals(listOf("moi:stats", "suivi:timeline", "suivi:checkup", "moi:year"), pages.first { it.first == "Bilan" }.second.map { it.key })
        // the cycle subject only shows for someone who has a cycle
        val without = HubCatalog.cards(AppState(profile = Profile("A", menstruating = false))).first { it.first == "Suivi" }.second.map { it.key }
        assertTrue("suivi:cycle" !in without)
    }

    @Test
    fun soberModePutsTheCompanionAway() {
        assertTrue("moi:companion" in HubCatalog.hidden(Settings(sober = true)))
        assertTrue("moi:companion" !in HubCatalog.hidden(Settings()))
    }

    @Test
    fun whatYouChoseDecidesWhichSubjectsShow() {
        val sleepOnly = Interest.hiddenFor(setOf(Interest.SLEEP))
        assertTrue("suivi:mind" in sleepOnly && "suivi:cycle" in sleepOnly)
        assertTrue("suivi:sleep" !in sleepOnly && "suivi:habits" !in sleepOnly && "soins:treatments" !in sleepOnly)
        val mental = Interest.hiddenFor(setOf(Interest.MENTAL))
        assertTrue("suivi:mind" !in mental && "suivi:body" !in mental && "suivi:sleep" in mental)
    }
}
