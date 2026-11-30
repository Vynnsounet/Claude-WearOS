package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.CustomDrink
import com.medipote.app.data.Drink
import com.medipote.app.data.Settings
import com.medipote.app.data.SleepNight
import com.medipote.app.data.WaterSettings
import com.medipote.app.domain.AppSearch
import com.medipote.app.domain.Beverages
import com.medipote.app.domain.DayFactors
import com.medipote.app.domain.SleepFactors
import com.medipote.app.domain.Water
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.45: the bank of drinks, the water they contain, the sugar and the nutrients of a day of drinks. */
class V45Test {
    private val day = LocalDate.of(2027, 4, 10)
    private fun at(h: Int, d: LocalDate = day): LocalDateTime = d.atTime(h, 0)
    private fun state(w: WaterSettings = WaterSettings(enabled = true)) = AppState(onboarded = true, settings = Settings(water = w))

    @Test
    fun theBankIsCoherent() {
        val ids = Beverages.BANK.map { it.id }
        assertEquals("unique ids", ids.size, ids.toSet().size)
        assertEquals("water", ids.first())
        Beverages.BANK.forEach { b ->
            assertTrue(b.id, b.waterPct in 0.0..100.0)
            assertTrue("${b.id}: sugars are part of the carbohydrates", b.sugars <= b.carbs + 0.05)
            assertTrue("${b.id}: saturated fat is part of the fat", b.saturated <= b.fat + 0.05)
            assertTrue("${b.id}: free sugars are part of the sugars", b.freeSugars <= b.sugars + 0.001)
            assertTrue(b.id, b.sizes.isNotEmpty() && b.sizes.all { it in 10..2000 })
        }
        // a few things everyone knows
        assertTrue(Beverages.BANK.first { it.id == "beer" }.alcohol && Beverages.BANK.first { it.id == "wine" }.alcohol)
        assertEquals(0.0, Beverages.BANK.first { it.id == "milkhalf" }.freeSugars, 0.0)
        assertTrue(Beverages.BANK.first { it.id == "cola" }.sugars > 9.0)
        assertEquals(0.0, Beverages.BANK.first { it.id == "cola0" }.sugars, 0.0)
        assertTrue(Beverages.BANK.first { it.id == "herbal" }.pure)
    }

    @Test
    fun aSodaCountsForItsWater_alcoholForNothing() {
        val w = WaterSettings(enabled = true, countHotDrinks = true)
        val entry = com.medipote.app.data.DayEntry(
            day, drinks = listOf(Drink(at(9), 250), Drink(at(12), 330, kind = "cola"), Drink(at(19), 250, kind = "beer"), Drink(at(15), 200, hot = true, kind = "tea")),
        )
        // 250 + 330 × 0,89 (294) + 0 (beer) + 200 × 0,995 (199)
        assertEquals(250 + 294 + 0 + 199, Water.ml(entry, w))
        // a hot drink only when the person chose so
        assertEquals(250 + 294, Water.ml(entry, w.copy(countHotDrinks = false)))
        // only water and herbal tea, on request
        val herbal = entry.copy(drinks = entry.drinks + Drink(at(16), 200, hot = true, kind = "herbal"))
        assertEquals(250 + 200, Water.ml(herbal, w.copy(pureOnly = true)))
    }

    @Test
    fun whatWasNotedBefore_isWater() {
        val old = AppRepository.JSON.decodeFromString(AppState.serializer(), """{"journal":[{"date":"2027-04-10","drinks":[{"at":"2027-04-10T09:00:00","ml":250}]}]}""")
        val d = old.journal.single().drinks.single()
        assertEquals("water", d.kind)
        assertEquals(250, Water.ml(old.journal.single(), WaterSettings()))
        assertTrue(old.settings.water.customDrinks.isEmpty())
        assertFalse(old.settings.water.pureOnly)
    }

    @Test
    fun aDayOfDrinksHoldsItsNutrients() {
        val w = WaterSettings()
        val t = Beverages.totalsOf(w, listOf(Drink(at(12), 330, kind = "cola"), Drink(at(9), 250, kind = "milkhalf"), Drink(at(15), 250, kind = "orange")))
        // cola 33 cl: 35 g of sugars; milk: 12 g of lactose, not free; juice 25 cl: 22,5 g, free
        assertEquals(34.98 + 11.25 / 1.0 * 2.0, t.freeSugars, 0.1) // 34.98 + 22.5
        assertEquals(34.98 + 12.0 + 22.5, t.sugars, 0.1)
        assertEquals(330 * 0.42 + 250 * 0.46 + 250 * 0.45, t.kcal, 0.1)
        assertEquals(250 * 0.016 + 250 * 0.002, t.fat, 0.01)
        assertEquals(250 * 0.033 + 250 * 0.007, t.protein, 0.01)
        assertEquals(3, t.drinks)
        assertEquals(830, t.ml)
        // the caffeine of a cola
        assertEquals(33.0, Beverages.totalsOf(w, listOf(Drink(at(12), 330, kind = "cola"))).caffeineMg, 0.1)
    }

    @Test
    fun theSugarIsToldInGramsAndInCubes() {
        assertEquals("35 g", Beverages.grams(34.98))
        assertEquals("4,8 g", Beverages.grams(4.8))
        assertEquals("0 g", Beverages.grams(0.0))
        assertEquals("≈ 7 morceaux de sucre", Beverages.cubesText(35.0))
        assertEquals("moins d'un morceau", Beverages.cubesText(1.0))
        val serving = Beverages.serving(Beverages.BANK.first { it.id == "cola" }, 330)
        assertEquals(7.0, serving.cubes, 0.1)
        assertEquals(294, serving.waterMl)
    }

    @Test
    fun aSodaEarnsNoPoints_butPlainWaterStillDoes() {
        val now = at(14)
        val s0 = state()
        val withSoda = Beverages.add(s0, "cola", 500, now)
        assertEquals("a soda earns nothing", s0.game.points, withSoda.game.points)
        assertEquals(1, withSoda.entryFor(day).drinks.size)
        assertEquals("cola", withSoda.entryFor(day).drinks.single().kind)
        // …and it does not push the water points: a glass of water after it earns what it always did
        val water = Beverages.add(s0, "water", 250, now)
        val waterAfterSoda = Beverages.add(withSoda, "water", 250, now.plusMinutes(5))
        assertEquals(water.game.points - s0.game.points, waterAfterSoda.game.points - withSoda.game.points)
        // a bad quantity is refused
        assertEquals(s0, Beverages.add(s0, "cola", 5, now))
        assertEquals(s0, Beverages.add(s0, "nope", 250, now))
    }

    @Test
    fun theOwnDrinkIsDescribedWithALabel() {
        var s = state()
        s = Beverages.saveCustom(
            s, CustomDrink("c:1", "  Mon latte ", kcal = 55.0, fat = 1.5, saturated = 1.0, carbs = 7.0, sugars = 6.5, protein = 3.0, salt = 0.1, caffeineMg = 20.0),
        )
        val b = Beverages.find(s.settings.water, "c:1")!!
        assertEquals("Mon latte", b.label)
        // the water is what is not fat, carbohydrate, protein or salt
        assertEquals(100.0 - 1.5 - 7.0 - 3.0 - 0.1, b.waterPct, 1e-9)
        assertEquals(6.5, b.freeSugars, 0.0)
        assertTrue(b in Beverages.all(s.settings.water))
        // out of range numbers are brought back; a drink without a name is not kept
        val clamped = Beverages.saveCustom(s, CustomDrink("c:2", "Trop", kcal = 5000.0, sugars = 300.0, waterPct = 250.0))
        assertEquals(900.0, clamped.settings.water.customDrinks.first { it.id == "c:2" }.kcal, 0.0)
        assertEquals(100.0, clamped.settings.water.customDrinks.first { it.id == "c:2" }.sugars, 0.0)
        assertEquals(s, Beverages.saveCustom(s, CustomDrink("c:3", "   ")))
        // editing keeps one line; drinking it counts its numbers
        val edited = Beverages.saveCustom(s, CustomDrink("c:1", "Mon latte", sugars = 3.0, carbs = 3.0))
        assertEquals(1, edited.settings.water.customDrinks.count { it.id == "c:1" })
        val drunk = Beverages.add(s, "c:1", 300, at(10))
        assertEquals(19.5, Beverages.totals(drunk, day).freeSugars, 0.01)
    }

    @Test
    fun aDrinkPutAwayStaysInWhatWasDrunk() {
        var s = Beverages.saveCustom(state(), CustomDrink("c:1", "Ma boisson", sugars = 10.0, carbs = 10.0, kcal = 40.0))
        s = Beverages.add(s, "c:1", 200, at(10))
        s = Beverages.archiveCustom(s, "c:1")
        assertFalse(Beverages.all(s.settings.water).any { it.id == "c:1" })
        assertEquals("what was drunk keeps its numbers", 20.0, Beverages.totals(s, day).freeSugars, 0.01)
        s = Beverages.archiveCustom(s, "c:1", archived = false)
        assertTrue(Beverages.all(s.settings.water).any { it.id == "c:1" })
    }

    @Test
    fun aSugaryDayIsAFactorOfTheNightsAndTheDays() {
        var s = state()
        s = Beverages.add(s, "cola", 700, at(15)) // 74 g of free sugars: above the WHO reference
        assertTrue(Beverages.highSugar(s, day))
        assertFalse(Beverages.highSugar(state(), day))
        // the night that follows the evening knows it
        val bed = day.atTime(23, 0)
        val night = SleepNight(day.plusDays(1), bed, 15, bed.plusHours(8))
        assertTrue("auto_sugar" in SleepFactors.automatic(s, night))
        assertEquals("Beaucoup de sucre dans les boissons", SleepFactors.autoLabel("auto_sugar"))
        // and the day itself is a day with / without it, once drinks were noted
        assertEquals(true, DayFactors.factorsOn(s, day)["sugar_high"])
        assertEquals(null, DayFactors.factorsOn(state(), day)["sugar_high"])
    }

    @Test
    fun nightsAfterSugaryDaysAreComparedWithTheOthers() {
        var s = state()
        val nights = (1..24).map { i ->
            val date = day.minusDays(i.toLong())
            val bed = date.minusDays(1).atTime(23, 0)
            // the nights after a sugary day (every second one) are shorter
            SleepNight(date, bed, 15, bed.plusMinutes(((if (i % 2 == 0) 5.5 else 7.5) * 60).toLong() + 15))
        }
        s = s.copy(sleep = nights)
        nights.filter { n -> (day.toEpochDay() - n.date.toEpochDay()) % 2 == 0L }.forEach { n -> s = Beverages.add(s, "cola", 700, n.date.minusDays(1).atTime(16, 0)) }
        val effects = SleepFactors.effects(s, nights)
        val sugar = effects.firstOrNull { it.key == "auto_sugar" }
        assertNotNull("$effects", sugar)
        assertTrue(sugar!!.sentence.contains("de moins"))
        assertEquals("Beaucoup de sucre dans les boissons", sugar.label)
    }

    @Test
    fun itIsFoundBySearch() {
        assertTrue(AppSearch.query(AppState(), "soda").any { it.id == "drinks" })
        assertTrue(AppSearch.query(AppState(), "sucre").any { it.id == "drinks" })
        assertEquals("suivi?card=suivi:habits&section=habits:drinks", (AppSearch.CATALOG.first { it.id == "drinks" }.target as com.medipote.app.domain.SearchTarget.Route).route)
    }
}
