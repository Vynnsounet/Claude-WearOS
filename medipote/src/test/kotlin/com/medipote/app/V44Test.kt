package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.ConsumptionKind
import com.medipote.app.data.ConsumptionSettings
import com.medipote.app.data.DayEntry
import com.medipote.app.data.Drink
import com.medipote.app.data.Settings
import com.medipote.app.data.SleepNight
import com.medipote.app.data.SleepSettings
import com.medipote.app.data.VapeSettings
import com.medipote.app.domain.ConsumptionGroup
import com.medipote.app.domain.ConsumptionHabits
import com.medipote.app.domain.Consumptions
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.44: cigarette and vape apart, nicotine in mg, and the habits compared with the consumption. */
class V44Test {
    private val today = LocalDate.of(2027, 3, 20)
    private fun d(back: Int) = today.minusDays(back.toLong())

    private fun on(vape: VapeSettings = VapeSettings(), since: LocalDate? = d(85), kinds: List<ConsumptionKind> = ConsumptionKind.entries) =
        AppState(onboarded = true, settings = Settings(consumption = ConsumptionSettings(enabled = true, kinds = kinds, since = since, vape = vape), sleep = SleepSettings(sensitiveFactors = true)))

    @Test
    fun cigarettesAndVapeAreTwoThings() {
        var s = on()
        s = Consumptions.set(s, today, ConsumptionKind.TOBACCO, "", 5)
        s = Consumptions.addVape(s, today, 50, 0.0)
        assertEquals(5, Consumptions.totalOn(s, today, ConsumptionKind.TOBACCO))
        assertEquals(50, Consumptions.totalOn(s, today, ConsumptionKind.VAPE))
        assertEquals("cigarettes", ConsumptionKind.TOBACCO.label.lowercase())
        assertEquals("Vape", ConsumptionKind.VAPE.label)
    }

    @Test
    fun beforeTheSplit_whoFollowedTobaccoIsOfferedTheVape_untilTheySayNo() {
        val old = on(kinds = listOf(ConsumptionKind.ALCOHOL, ConsumptionKind.TOBACCO))
        assertEquals(listOf(ConsumptionKind.ALCOHOL, ConsumptionKind.TOBACCO, ConsumptionKind.VAPE), Consumptions.kinds(old))
        val declined = on(vape = VapeSettings(optedOut = true), kinds = listOf(ConsumptionKind.ALCOHOL, ConsumptionKind.TOBACCO))
        assertEquals(listOf(ConsumptionKind.ALCOHOL, ConsumptionKind.TOBACCO), Consumptions.kinds(declined))
        // an old save: the new fields have their defaults, and what was noted is still there as cigarettes
        val json = """{"onboarded":true,"consumptions":[{"date":"2027-03-01","kind":"TOBACCO","count":4}],"settings":{"consumption":{"enabled":true,"kinds":["TOBACCO"]}}}"""
        val back = AppRepository.JSON.decodeFromString(AppState.serializer(), json)
        assertEquals(4, Consumptions.totalOn(back, LocalDate.of(2027, 3, 1), ConsumptionKind.TOBACCO))
        assertEquals(12.0, back.settings.consumption.vape.mgMl, 0.0)
        assertTrue(ConsumptionKind.VAPE in Consumptions.kinds(back))
    }

    @Test
    fun puffsBecomeMilligramsWithTheLiquid() {
        // 50 puffs × 0,02 ml × 12 mg/ml = 12 mg
        var s = on()
        s = Consumptions.addVape(s, today, 50, 0.0)
        assertEquals(12.0, Consumptions.mgOn(s, today), 1e-9)
        assertEquals("≈ 6 à 12 cigarettes", Consumptions.equivalentText(12.0))
        assertEquals("≈ 12 mg de nicotine, soit ≈ 6 à 12 cigarettes", Consumptions.nicotineLine(12.0))
        // the liquid noted directly: 1 ml of a 12 mg/ml liquid = 12 mg more
        s = Consumptions.addVape(s, today, 0, 1.0)
        assertEquals(24.0, Consumptions.mgOn(s, today), 1e-9)
        assertEquals(1.0, Consumptions.mlOn(s, today), 1e-9)
        // a small amount is said with one decimal and the singular
        assertEquals("≈ 0,5 à 1,0 cigarette", Consumptions.equivalentText(1.0))
        assertNull(Consumptions.equivalentText(0.0))
    }

    @Test
    fun changingTheBottleDoesNotRewriteThePast() {
        var s = on()
        s = Consumptions.addVape(s, d(1), 50, 0.0)
        s = s.copy(settings = s.settings.copy(consumption = s.settings.consumption.copy(vape = VapeSettings(mgMl = 20.0))))
        s = Consumptions.addVape(s, today, 50, 0.0)
        assertEquals(12.0, Consumptions.mgOn(s, d(1)), 1e-9)
        assertEquals(20.0, Consumptions.mgOn(s, today), 1e-9)
    }

    @Test
    fun aLiquidWithoutNicotineCountsPuffsButNoMilligrams() {
        val s = Consumptions.addVape(on(VapeSettings(mgMl = 0.0)), today, 80, 0.0)
        assertEquals(80, Consumptions.totalOn(s, today, ConsumptionKind.VAPE))
        assertEquals(0.0, Consumptions.mgOn(s, today), 0.0)
        assertNull(Consumptions.nicotineLine(Consumptions.mgOn(s, today)))
    }

    @Test
    fun takingPuffsBackTakesTheirNicotineBack_andEmptyingRemovesTheLine() {
        var s = Consumptions.addVape(on(), today, 50, 0.0)
        s = Consumptions.addVape(s, today, -20, 0.0)
        assertEquals(30, Consumptions.totalOn(s, today, ConsumptionKind.VAPE))
        assertEquals(7.2, Consumptions.mgOn(s, today), 1e-9)
        s = Consumptions.addVape(s, today, -500, 0.0)
        assertTrue(s.consumptions.isEmpty())
        assertNull(s.evenings[today.toString()])
        assertEquals(0.0, Consumptions.mgOn(s, today), 0.0)
    }

    @Test
    fun cigarettesAndVapeShareOneFactorOfMaSoiree() {
        var s = on()
        s = Consumptions.set(s, today, ConsumptionKind.TOBACCO, "", 3)
        s = Consumptions.addVape(s, today, 20, 0.0)
        assertEquals(listOf("nicotine"), s.evenings[today.toString()])
        // taking the vape away keeps the factor while the cigarettes are there
        s = Consumptions.addVape(s, today, -20, 0.0)
        assertEquals(listOf("nicotine"), s.evenings[today.toString()])
        s = Consumptions.set(s, today, ConsumptionKind.TOBACCO, "", 0)
        assertNull(s.evenings[today.toString()])
    }

    @Test
    fun theWeekOfTheVapeSaysPuffsAndNicotine() {
        var s = on(since = d(3))
        s = Consumptions.addVape(s, d(1), 100, 0.0)
        val w = Consumptions.summary(s, ConsumptionKind.VAPE, today)
        assertEquals(100, w.total)
        assertEquals(24.0, w.mg, 1e-9)
        assertEquals("100 bouffées · 3 jours sans", Consumptions.weekLine(w))
        // liquid only: it still says something
        val liquid = Consumptions.addVape(on(since = d(3)), d(1), 0, 2.0)
        assertEquals("2,0 ml de liquide · 3 jours sans", Consumptions.weekLine(Consumptions.summary(liquid, ConsumptionKind.VAPE, today)))
    }

    @Test
    fun theNicotineOfTheDayComparesCigarettesAndVapeInOneUnit() {
        var s = on()
        s = Consumptions.set(s, today, ConsumptionKind.TOBACCO, "", 3)
        s = Consumptions.addVape(s, today, 50, 0.0)
        // 3 cigarettes + 12 mg at the middle of the range (1,5 mg each) = 3 + 8
        assertEquals(11.0, ConsumptionHabits.exposure(s, today, ConsumptionGroup.NICOTINE), 1e-9)
        assertEquals(2.0, ConsumptionHabits.exposure(Consumptions.set(on(), today, ConsumptionKind.ALCOHOL, "", 2), today, ConsumptionGroup.ALCOHOL), 0.0)
    }

    private fun entry(date: LocalDate, ml: Int) = DayEntry(date, drinks = listOf(Drink(date.atTime(10, 0), ml)))

    private fun night(date: LocalDate, bedHour: Int, wakeHour: Int): SleepNight {
        val bed = date.minusDays(1).atTime(bedHour, 0)
        return SleepNight(date, bed, 15, date.atTime(wakeHour, 0))
    }

    @Test
    fun theHabitsAreComparedTheDayItself_andTheDayAfter() {
        var s = on()
        val days = (2..40).map { d(it) }
        // drinks on every third day: less water that day, a later night and a later wake-up
        s = s.copy(
            journal = days.map { day -> entry(day, if (day.toEpochDay() % 3 == 0L) 900 else 1800) },
            sleep = days.map { day -> night(day.plusDays(1), 23, 7) }.map { n ->
                val evening = n.date.minusDays(1)
                if (evening.toEpochDay() % 3 == 0L) night(n.date, 25 - 24 + 1, 9).copy(bedtime = evening.plusDays(1).atTime(1, 0)) else n
            },
        )
        days.filter { it.toEpochDay() % 3 == 0L }.forEach { s = Consumptions.set(s, it, ConsumptionKind.ALCOHOL, "", 3) }
        val effects = ConsumptionHabits.effects(s, today)
        assertTrue("$effects", effects.any { it.outcome == "l'eau" && it.timing == "le jour même" && it.diff < 0 })
        assertTrue("$effects", effects.any { it.outcome == "le coucher" && it.diff > 0 })
        assertTrue("$effects", effects.any { it.outcome == "le lever" && it.timing == "le lendemain" && it.diff > 0 })
        val water = effects.first { it.outcome == "l'eau" }
        assertTrue(water.sentence.contains("d'eau de moins") && water.sentence.contains("jours avec") && water.sentence.contains("sans"))
        assertFalse("never a cause", effects.any { it.sentence.contains("cause", ignoreCase = true) && !it.sentence.contains("sans") })
    }

    @Test
    fun nothingIsSaidWithTooFewDays_orWithoutADifference() {
        var few = on().copy(journal = (2..40).map { entry(d(it), 1800) })
        (2..4).forEach { few = Consumptions.set(few, d(it), ConsumptionKind.ALCOHOL, "", 3) }
        assertTrue(ConsumptionHabits.effects(few, today).isEmpty())
        // same water with and without: no difference to say
        var same = on().copy(journal = (2..40).map { entry(d(it), 1800) })
        (2..40 step 3).forEach { same = Consumptions.set(same, d(it), ConsumptionKind.ALCOHOL, "", 3) }
        assertTrue(ConsumptionHabits.effects(same, today).isEmpty())
        // off: nothing
        assertTrue(ConsumptionHabits.effects(AppState(), today).isEmpty())
    }

    @Test
    fun theWeeksSideBySide_sayWhenTheyGoTogether() {
        var s = on()
        val moods = mutableListOf<DayEntry>()
        for (w in 0..7) for (k in 0 until 7) {
            val day = today.minusDays(((7 - w) * 7 - 1 - k).toLong().coerceAtLeast(0))
            // the more the week, the lower the mood
            moods += DayEntry(day, mental = (5 - w / 2).coerceAtLeast(1))
        }
        s = s.copy(journal = moods.distinctBy { it.date })
        for (w in 0..7) {
            val end = today.minusDays((7 - w).toLong() * 7 - 1)
            repeat(w + 1) { i -> s = Consumptions.set(s, end.minusDays(i.toLong()), ConsumptionKind.ALCOHOL, "", 2) }
        }
        val weekly = ConsumptionHabits.weekly(s, today, ConsumptionGroup.ALCOHOL)
        assertEquals(8, weekly.size)
        assertTrue(weekly.last() > weekly.first())
        val trend = ConsumptionHabits.trend(s, today)
        assertTrue("$trend", trend.any { it.metric == "ton moral" && !it.up })
        assertTrue(trend.first().sentence.contains("baisse"))
        // no variation in the consumption: no link to say
        assertTrue(ConsumptionHabits.trend(on().copy(journal = moods.distinctBy { it.date }), today).isEmpty())
    }
}
