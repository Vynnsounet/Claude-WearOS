package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.CustomDrink
import com.medipote.app.data.Drink
import com.medipote.app.data.WaterSettings
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.roundToInt

enum class BeverageGroup(val emoji: String, val label: String) {
    PLAIN("💧", "Eau, thé, café"),
    SODA("🥤", "Sodas"),
    JUICE("🧃", "Jus et sirops"),
    MILK("🥛", "Laits"),
    ENERGY("⚡", "Énergie et effort"),
    ALCOHOL("🍺", "Alcool"),
    MINE("⭐", "Mes boissons"),
}

/** A drink with what it holds for 100 ml, as a label would say it. */
data class Beverage(
    val id: String,
    val emoji: String,
    val label: String,
    val group: BeverageGroup,
    /** Share of water, in %. */
    val waterPct: Double,
    val kcal: Double = 0.0,
    val fat: Double = 0.0,
    val saturated: Double = 0.0,
    val carbs: Double = 0.0,
    val sugars: Double = 0.0,
    /** Sugars that count as « free » (added, or in juices and syrups): the lactose of milk and the sugars of the fruit's own pulp do not. */
    val freeSugars: Double = sugars,
    val protein: Double = 0.0,
    val salt: Double = 0.0,
    val caffeineMg: Double = 0.0,
    val alcohol: Boolean = false,
    val hot: Boolean = false,
    /** Only water and herbal tea: what « count only plain water » keeps. */
    val pure: Boolean = false,
    /** Plain water, herbal tea, tea and coffee without sugar: the drinks that earn the water points. */
    val rewarded: Boolean = false,
    val sizes: List<Int> = listOf(250),
    val custom: Boolean = false,
)

/** What a day of drinks holds. Water is the water contained (alcohol left out); the rest is the sum of what was drunk. */
data class DrinkTotals(
    val ml: Int = 0,
    val waterMl: Int = 0,
    val kcal: Double = 0.0,
    val fat: Double = 0.0,
    val saturated: Double = 0.0,
    val carbs: Double = 0.0,
    val sugars: Double = 0.0,
    val freeSugars: Double = 0.0,
    val protein: Double = 0.0,
    val salt: Double = 0.0,
    val caffeineMg: Double = 0.0,
    val drinks: Int = 0,
) {
    /** Sugar cubes (5 g each), to picture it. */
    val cubes: Double get() = freeSugars / Beverages.CUBE_G
}

/**
 * « Mes boissons »: a bank of the usual drinks with their typical values for 100 ml (generic, not brands: a brand's own label prevails),
 * the person's own drinks described with the numbers of a label, and what a day of drinks holds: water contained, energy, fat, sugars,
 * protein, salt, caffeine. Only the drinks are counted, never the food: it says nothing of the whole day's sugar.
 */
object Beverages {
    /** A sugar cube, in grams. */
    const val CUBE_G = 5.0

    /** WHO: free sugars under 10 % of the energy (about 50 g for 2 000 kcal), and under 5 % (about 25 g) for a further benefit. */
    const val WHO_FREE_SUGAR_G = 50.0
    const val WHO_FREE_SUGAR_BETTER_G = 25.0

    private fun b(
        id: String, emoji: String, label: String, group: BeverageGroup, water: Double, kcal: Double = 0.0, fat: Double = 0.0, sat: Double = 0.0,
        carbs: Double = 0.0, sugars: Double = 0.0, free: Double = sugars, protein: Double = 0.0, salt: Double = 0.0, caffeine: Double = 0.0,
        alcohol: Boolean = false, hot: Boolean = false, pure: Boolean = false, rewarded: Boolean = false, sizes: List<Int> = listOf(250),
    ) = Beverage(id, emoji, label, group, water, kcal, fat, sat, carbs, sugars, free, protein, salt, caffeine, alcohol, hot, pure, rewarded, sizes)

    val BANK: List<Beverage> = listOf(
        b("water", "💧", "Eau", BeverageGroup.PLAIN, 100.0, pure = true, rewarded = true, sizes = listOf(250, 150, 330, 500, 1000)),
        b("herbal", "🌿", "Tisane (sans sucre)", BeverageGroup.PLAIN, 99.8, kcal = 0.0, hot = true, pure = true, rewarded = true, sizes = listOf(200, 150, 250)),
        b("tea", "🍵", "Thé (sans sucre)", BeverageGroup.PLAIN, 99.5, kcal = 1.0, carbs = 0.2, caffeine = 20.0, hot = true, rewarded = true, sizes = listOf(200, 150, 250)),
        b("coffee", "☕", "Café allongé ou filtre (sans sucre)", BeverageGroup.PLAIN, 99.0, kcal = 1.0, carbs = 0.1, caffeine = 40.0, hot = true, rewarded = true, sizes = listOf(150, 200, 250)),
        b("espresso", "☕", "Expresso (sans sucre)", BeverageGroup.PLAIN, 98.0, kcal = 2.0, carbs = 0.3, caffeine = 210.0, hot = true, rewarded = true, sizes = listOf(30, 60)),
        b("cola", "🥤", "Soda au cola", BeverageGroup.SODA, 89.0, kcal = 42.0, carbs = 10.6, sugars = 10.6, caffeine = 10.0, sizes = listOf(330, 250, 500, 1000)),
        b("cola0", "🥤", "Soda au cola sans sucre", BeverageGroup.SODA, 99.5, kcal = 0.3, caffeine = 11.0, sizes = listOf(330, 250, 500, 1000)),
        b("fruitsoda", "🍊", "Soda aux fruits, limonade", BeverageGroup.SODA, 89.5, kcal = 40.0, carbs = 9.5, sugars = 9.5, sizes = listOf(330, 250, 500)),
        b("fruitsoda0", "🍋", "Soda aux fruits sans sucre", BeverageGroup.SODA, 99.0, kcal = 2.0, carbs = 0.3, sizes = listOf(330, 250, 500)),
        b("icedtea", "🧊", "Thé glacé sucré", BeverageGroup.SODA, 92.0, kcal = 30.0, carbs = 7.2, sugars = 7.0, caffeine = 4.0, sizes = listOf(330, 500)),
        b("sparkling", "🫧", "Eau gazeuse aromatisée sucrée", BeverageGroup.SODA, 94.0, kcal = 20.0, carbs = 5.0, sugars = 5.0, sizes = listOf(330, 500)),
        b("orange", "🍊", "Jus d'orange (pur jus)", BeverageGroup.JUICE, 88.0, kcal = 45.0, fat = 0.2, carbs = 10.0, sugars = 9.0, protein = 0.7, sizes = listOf(200, 250, 125)),
        b("apple", "🍎", "Jus de pomme", BeverageGroup.JUICE, 88.0, kcal = 46.0, carbs = 11.0, sugars = 10.0, protein = 0.1, sizes = listOf(200, 250, 125)),
        b("nectar", "🧃", "Nectar, jus de fruits sucré", BeverageGroup.JUICE, 86.0, kcal = 50.0, carbs = 12.0, sugars = 11.0, protein = 0.2, sizes = listOf(200, 250, 330)),
        b("smoothie", "🥭", "Smoothie de fruits", BeverageGroup.JUICE, 80.0, kcal = 55.0, fat = 0.2, carbs = 12.0, sugars = 10.0, protein = 0.6, sizes = listOf(250, 330, 200)),
        b("syrup", "🧃", "Sirop dilué (1 pour 7)", BeverageGroup.JUICE, 92.0, kcal = 32.0, carbs = 8.0, sugars = 8.0, sizes = listOf(250, 200)),
        b("milkfull", "🥛", "Lait entier", BeverageGroup.MILK, 88.0, kcal = 64.0, fat = 3.6, sat = 2.3, carbs = 4.8, sugars = 4.8, free = 0.0, protein = 3.2, salt = 0.1, sizes = listOf(250, 200, 150)),
        b("milkhalf", "🥛", "Lait demi-écrémé", BeverageGroup.MILK, 89.0, kcal = 46.0, fat = 1.6, sat = 1.0, carbs = 4.8, sugars = 4.8, free = 0.0, protein = 3.3, salt = 0.1, sizes = listOf(250, 200, 150)),
        b("milkskim", "🥛", "Lait écrémé", BeverageGroup.MILK, 90.0, kcal = 34.0, fat = 0.1, sat = 0.1, carbs = 4.9, sugars = 4.9, free = 0.0, protein = 3.4, salt = 0.1, sizes = listOf(250, 200, 150)),
        b("soy", "🌱", "Boisson au soja (nature)", BeverageGroup.MILK, 93.0, kcal = 35.0, fat = 1.8, sat = 0.3, carbs = 0.8, sugars = 0.3, protein = 3.3, salt = 0.1, sizes = listOf(250, 200)),
        b("oat", "🌾", "Boisson à l'avoine", BeverageGroup.MILK, 90.0, kcal = 45.0, fat = 1.4, sat = 0.2, carbs = 7.0, sugars = 4.0, protein = 1.0, salt = 0.1, sizes = listOf(250, 200)),
        b("hotchoc", "🍫", "Chocolat chaud (au lait)", BeverageGroup.MILK, 85.0, kcal = 77.0, fat = 2.4, sat = 1.5, carbs = 11.0, sugars = 10.0, free = 6.0, protein = 3.2, salt = 0.1, caffeine = 2.0, hot = true, sizes = listOf(250, 200, 150)),
        b("energy", "⚡", "Boisson énergisante", BeverageGroup.ENERGY, 87.0, kcal = 46.0, carbs = 11.0, sugars = 11.0, protein = 0.4, salt = 0.1, caffeine = 32.0, sizes = listOf(250, 330, 500)),
        b("energy0", "⚡", "Boisson énergisante sans sucre", BeverageGroup.ENERGY, 98.0, kcal = 3.0, carbs = 0.5, caffeine = 32.0, salt = 0.1, sizes = listOf(250, 330, 500)),
        b("sport", "🏃", "Boisson de l'effort (isotonique)", BeverageGroup.ENERGY, 93.0, kcal = 26.0, carbs = 6.2, sugars = 6.0, salt = 0.12, sizes = listOf(500, 750)),
        b("beer", "🍺", "Bière (5 %)", BeverageGroup.ALCOHOL, 92.0, kcal = 43.0, carbs = 3.6, sugars = 0.3, protein = 0.4, salt = 0.01, alcohol = true, sizes = listOf(250, 330, 500)),
        b("wine", "🍷", "Vin (12 %)", BeverageGroup.ALCOHOL, 87.0, kcal = 80.0, carbs = 0.6, sugars = 0.6, protein = 0.1, alcohol = true, sizes = listOf(125, 100, 150)),
    )

    private val BANK_BY_ID = BANK.associateBy { it.id }

    /** What a drink of the person holds: the water left out is the part that is not fat, carbohydrate, protein or salt. */
    fun of(c: CustomDrink): Beverage = Beverage(
        id = c.id, emoji = c.emoji.ifBlank { "🥤" }, label = c.name, group = BeverageGroup.MINE,
        waterPct = (c.waterPct ?: (100.0 - c.fat - c.carbs - c.protein - c.salt)).coerceIn(0.0, 100.0),
        kcal = c.kcal, fat = c.fat, saturated = c.saturated, carbs = c.carbs, sugars = c.sugars, freeSugars = c.sugars,
        protein = c.protein, salt = c.salt, caffeineMg = c.caffeineMg, alcohol = c.alcohol, hot = c.hot, sizes = listOf(250, 330, 500), custom = true,
    )

    fun find(w: WaterSettings, id: String): Beverage? = BANK_BY_ID[id] ?: w.customDrinks.firstOrNull { it.id == id }?.let(::of)

    /** The drinks the person can pick: the bank, then their own (those put away are left out). */
    fun all(w: WaterSettings): List<Beverage> = BANK + w.customDrinks.filter { !it.archived }.map(::of)

    private val PLAIN_WATER: Beverage = BANK_BY_ID.getValue("water")

    private fun beverageOf(w: WaterSettings, d: Drink): Beverage = find(w, d.kind) ?: PLAIN_WATER

    /** How much of [d] counts towards the goal: its water, nothing for alcohol, a hot one only if chosen, plain water and herbal tea only if so chosen. */
    fun counted(w: WaterSettings, d: Drink): Double {
        val b = beverageOf(w, d)
        if (b.alcohol) return 0.0
        if ((d.hot || b.hot) && !w.countHotDrinks) return 0.0
        if (w.pureOnly && !b.pure) return 0.0
        return d.ml * b.waterPct / 100.0
    }

    /** What earns the water points: plain water, herbal tea, and tea or coffee without sugar (when hot ones are counted). The sodas never do. */
    fun rewardMl(w: WaterSettings, d: Drink): Double {
        val b = beverageOf(w, d)
        if (!b.rewarded) return 0.0
        if ((d.hot || b.hot) && !w.countHotDrinks) return 0.0
        return d.ml * b.waterPct / 100.0
    }

    fun rounded(x: Double): Int = x.roundToInt()

    /** What the drinks of [date] hold. */
    fun totals(state: AppState, date: LocalDate): DrinkTotals {
        val w = state.settings.water
        val entry = Water.normalized(state.entryFor(date), w)
        return totalsOf(w, entry.drinks)
    }

    fun totalsOf(w: WaterSettings, drinks: List<Drink>): DrinkTotals {
        var t = DrinkTotals()
        for (d in drinks) {
            val b = beverageOf(w, d)
            val f = d.ml / 100.0
            t = t.copy(
                ml = t.ml + d.ml, waterMl = t.waterMl, kcal = t.kcal + b.kcal * f, fat = t.fat + b.fat * f, saturated = t.saturated + b.saturated * f,
                carbs = t.carbs + b.carbs * f, sugars = t.sugars + b.sugars * f, freeSugars = t.freeSugars + b.freeSugars * f,
                protein = t.protein + b.protein * f, salt = t.salt + b.salt * f, caffeineMg = t.caffeineMg + b.caffeineMg * f, drinks = t.drinks + 1,
            )
        }
        return t.copy(waterMl = rounded(drinks.sumOf { counted(w, it) }))
    }

    /** What one serving of [b] holds: for the size shown before it is added. */
    fun serving(b: Beverage, ml: Int): DrinkTotals {
        val f = ml / 100.0
        return DrinkTotals(
            ml = ml, waterMl = rounded(ml * b.waterPct / 100.0), kcal = b.kcal * f, fat = b.fat * f, saturated = b.saturated * f, carbs = b.carbs * f,
            sugars = b.sugars * f, freeSugars = b.freeSugars * f, protein = b.protein * f, salt = b.salt * f, caffeineMg = b.caffeineMg * f, drinks = 1,
        )
    }

    /** The day's sugar of the drinks is « high » from the WHO reference (50 g of free sugars), for the comparisons with the nights and the days. */
    fun highSugar(state: AppState, date: LocalDate): Boolean = totals(state, date).freeSugars >= WHO_FREE_SUGAR_G

    fun anyNoted(state: AppState, date: LocalDate): Boolean = Water.normalized(state.entryFor(date), state.settings.water).drinks.isNotEmpty()

    // ── Plain words ──

    private fun dec(x: Double, digits: Int = 1) = "%.${digits}f".format(Locale.FRANCE, x)

    /** « 35 g », « 4,8 g », « 0 g ». */
    fun grams(x: Double): String = if (x >= 10) "${x.roundToInt()} g" else if (x < 0.05) "0 g" else "${dec(x)} g"

    fun cubesText(freeSugarG: Double): String {
        val c = freeSugarG / CUBE_G
        val whole = c.roundToInt()
        return if (c < 0.5) "moins d'un morceau" else "≈ ${if (c >= 10 || kotlin.math.abs(c - whole) < 0.05) whole.toString() else dec(c)} morceaux de sucre"
    }

    /** The reference of the WHO, said as a reference. */
    const val WHO_TEXT = "Repère de l'OMS : moins de 10 % de l'énergie en sucres libres (environ 50 g par jour pour 2 000 kcal), et moins de 5 % (environ 25 g) pour un bénéfice de plus. " +
        "Les sucres libres sont ceux ajoutés, et ceux des jus et des sirops ; pas le lactose du lait."

    // ── Adding and removing ──

    /** Notes [ml] of [kindId] at [at]: plain water goes through the water path (it earns its points), the other drinks earn none. */
    fun add(state: AppState, kindId: String, ml: Int, now: LocalDateTime, at: LocalDateTime = now): AppState {
        if (!Water.valid(ml)) return state
        val w = state.settings.water
        val b = find(w, kindId) ?: return state
        if (b.id == "water") return Game.addDrink(state, ml, now, at).first
        val today = now.toLocalDate()
        val entry = Water.normalized(state.entryFor(today), w)
        val drink = Drink(at, ml, hot = b.hot, kind = b.id)
        val next = entry.copy(drinks = (entry.drinks + drink).sortedBy { it.at })
        return Game.saveEntry(state, next, now).first
    }

    fun saveCustom(state: AppState, drink: CustomDrink): AppState {
        val w = state.settings.water
        val clean = drink.copy(
            name = drink.name.trim().take(40), emoji = drink.emoji.trim().take(4).ifBlank { "🥤" },
            kcal = drink.kcal.coerceIn(0.0, 900.0), fat = drink.fat.coerceIn(0.0, 100.0), saturated = drink.saturated.coerceIn(0.0, 100.0),
            carbs = drink.carbs.coerceIn(0.0, 100.0), sugars = drink.sugars.coerceIn(0.0, 100.0), protein = drink.protein.coerceIn(0.0, 100.0),
            salt = drink.salt.coerceIn(0.0, 30.0), caffeineMg = drink.caffeineMg.coerceIn(0.0, 500.0), waterPct = drink.waterPct?.coerceIn(0.0, 100.0),
        )
        if (clean.name.isBlank()) return state
        val list = w.customDrinks.filter { it.id != clean.id } + clean
        return state.copy(settings = state.settings.copy(water = w.copy(customDrinks = list)))
    }

    /** Puts one of the person's drinks away (what was drunk with it keeps its numbers). */
    fun archiveCustom(state: AppState, id: String, archived: Boolean = true): AppState {
        val w = state.settings.water
        return state.copy(settings = state.settings.copy(water = w.copy(customDrinks = w.customDrinks.map { if (it.id == id) it.copy(archived = archived) else it })))
    }
}
