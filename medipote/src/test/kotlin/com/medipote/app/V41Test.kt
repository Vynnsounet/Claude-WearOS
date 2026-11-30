package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.Settings
import com.medipote.app.domain.SettingsIndex
import com.medipote.app.ui.components.isLongHint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.41: explanations behind an (i), sections that fold and stay folded, a search in the settings. */
class V41Test {
    @Test
    fun aLongExplanationGoesBehindAnInfo_aShortOneAndAWarningStayVisible() {
        assertFalse(isLongHint(null))
        assertFalse(isLongHint("Sur 24 heures glissantes"))
        assertTrue(isLongHint("Une notification régulière tant que l'objectif du jour n'est pas atteint, jamais la nuit"))
        // a warning is never tucked away
        assertFalse(isLongHint("⚠️ Pendant la pause, tu ne seras pas prévenu·e des prises : à n'utiliser que si tu es sûr·e de toi."))
    }

    @Test
    fun theSettingsSearchFindsByTheWordsPeopleUse() {
        fun groups(q: String) = SettingsIndex.query(q).map { it.group }
        assertTrue("reminders" in groups("eau"))
        assertTrue("reminders" in groups("batterie"))
        assertTrue("look" in groups("sombre"))
        assertTrue("privacy" in groups("sauvegarde"))
        assertTrue("sleep" in groups("sommeil"))
        // accents and case do not matter
        assertEquals(groups("hydratation"), groups("HYDRATATION"))
        assertTrue("watch" in groups("montre"))
        assertTrue("game" in groups("sobre"))
        // two words must both match
        assertTrue(SettingsIndex.query("eau batterie").isEmpty())
        // too short, or nothing typed: nothing
        assertTrue(SettingsIndex.query("").isEmpty())
        assertTrue(SettingsIndex.query("e").isEmpty())
        assertTrue(SettingsIndex.query("zzzzzz").isEmpty())
    }

    @Test
    fun everySettingLeadsToARealGroup() {
        SettingsIndex.ENTRIES.forEach { assertTrue(it.label, it.group in SettingsIndex.GROUPS) }
        // and every group has something to find
        SettingsIndex.GROUPS.keys.forEach { g -> assertTrue(g, SettingsIndex.ENTRIES.any { it.group == g }) }
    }

    @Test
    fun foldedSectionsAreRemembered_andOldSavesLoad() {
        val s = AppState(settings = Settings(closedFolds = setOf("stat:Durée de sommeil")))
        val back = AppRepository.JSON.decodeFromString(AppState.serializer(), AppRepository.JSON.encodeToString(AppState.serializer(), s))
        assertEquals(setOf("stat:Durée de sommeil"), back.settings.closedFolds)
        val old = AppRepository.JSON.decodeFromString(AppState.serializer(), """{"onboarded":true}""")
        assertTrue(old.settings.closedFolds.isEmpty())
    }
}
