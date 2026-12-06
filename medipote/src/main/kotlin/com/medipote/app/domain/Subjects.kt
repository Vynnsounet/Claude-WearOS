package com.medipote.app.domain

/** Where a thing of the app lives: the tab ([hub] is its route), the card of that tab, and the section of the card. */
data class Target(val hub: String, val card: String, val section: String?) {
    /** The route that opens it. */
    val route: String get() = "$hub?card=$card" + (section?.let { "&section=$it" } ?: "")
}

/**
 * The map of the app, by subject. Each tab is a page of cards; a card is a subject (Sommeil, Corps, Cycle…) or a thing of its
 * own (Traitements, Agenda…); a subject has sections (Noter, Chiffres, Aide…). Everything that used to be a card of its own
 * keeps its key, now as a section: old shortcuts, pins, searches and notifications still lead exactly there.
 */
object Subjects {
    const val SOINS = "treatments"
    const val SUIVI = "suivi"
    const val BILAN = "bilan"
    const val MOI = "moi"

    /** Keys that moved: where they are now. */
    private val MOVED: Map<String, Target> = mapOf(
        "soins:vaccines" to Target(SOINS, "soins:docs", "soins:vaccines"),
        "suivi:labs" to Target(SOINS, "soins:docs", "suivi:labs"),
        "suivi:calendar" to Target(SUIVI, "suivi:journal", "suivi:calendar"),
        "suivi:symptoms" to Target(SUIVI, "suivi:body", "suivi:symptoms"),
        "suivi:measures" to Target(SUIVI, "suivi:body", "suivi:measures"),
        "mieux:softday" to Target(SUIVI, "suivi:mind", "mieux:softday"),
        "mieux:feel" to Target(SUIVI, "suivi:mind", "mind:feel"),
        "mieux:rituals" to Target(SUIVI, "suivi:mind", "mind:feel"),
        "mieux:me" to Target(SUIVI, "suivi:mind", "mind:feel"),
        "suivi:timeline" to Target(BILAN, "suivi:timeline", null),
        "suivi:checkup" to Target(BILAN, "suivi:checkup", null),
        "moi:stats" to Target(BILAN, "moi:stats", null),
        "moi:year" to Target(BILAN, "moi:year", null),
        "moi:shop" to Target(MOI, "moi:companion", "moi:shop"),
        "moi:badges" to Target(MOI, "moi:companion", "moi:badges"),
    )

    /** The subject cards (their sections are in the order shown). */
    val SECTIONS: Map<String, List<String>> = mapOf(
        "soins:docs" to listOf("soins:docs", "soins:vaccines", "suivi:labs", "link:emergency", "link:report"),
        "soins:mdph" to listOf("mdph:progress", "mdph:tasks", "mdph:pros", "mdph:log", "mdph:info"),
        "suivi:sleep" to listOf("suivi:sleep", "stats:sleep", "help:sleep"),
        "suivi:body" to listOf("body:pain", "suivi:symptoms", "suivi:measures", "stats:body"),
        "suivi:cycle" to listOf("suivi:cycle", "stats:cycle"),
        "suivi:mind" to listOf("mieux:softday", "mind:feel", "stats:mind"),
        "suivi:habits" to listOf("habits:water", "habits:drinks", "habits:consumption", "stats:habits"),
        "suivi:journal" to listOf("suivi:journal", "suivi:calendar"),
        "moi:companion" to listOf("moi:shop", "moi:badges"),
    )

    /** Where [key] (a card or a section, old or new) is now. Keys that did not move stay in the tab of their prefix. */
    fun resolve(key: String): Target {
        MOVED[key]?.let { return it }
        // A section of a subject: its subject card.
        SECTIONS.entries.firstOrNull { (card, sections) -> key in sections && key != card }?.let { (card, _) ->
            return Target(hubOf(card), card, key)
        }
        return Target(hubOf(key), key, null)
    }

    private fun hubOf(card: String): String = when (card.substringBefore(':')) {
        "soins", "mdph" -> SOINS
        "moi" -> if (card == "moi:stats" || card == "moi:year") BILAN else MOI
        "bilan" -> BILAN
        "suivi", "mieux", "stats", "help", "habits", "mind" -> if (card == "suivi:timeline" || card == "suivi:checkup") BILAN else SUIVI
        else -> SUIVI
    }

    /** The colour of a card or subject (ARGB), the same everywhere it shows. */
    fun color(key: String): Long {
        val card = resolve(key).card
        return when (card) {
            "suivi:sleep" -> 0xFF5C6BC0
            "suivi:body" -> 0xFF26A69A
            "suivi:cycle", "soins:pill" -> 0xFFEC407A
            "suivi:mind" -> 0xFFFFA726
            "suivi:habits" -> 0xFF29B6F6
            "suivi:journal" -> 0xFF8D6E63
            "soins:treatments" -> 0xFF43A047
            "soins:agenda" -> 0xFF4C8DD6
            "soins:docs" -> 0xFF78909C
            "soins:mdph" -> 0xFFB0855B
            "suivi:timeline", "suivi:checkup", "moi:stats", "moi:year", "bilan:report" -> 0xFF7E57C2
            else -> 0xFFAB47BC
        }
    }

    /** The label of a section, for the chips and the search. */
    fun sectionLabel(key: String): Pair<String, String> = when (key) {
        "soins:docs" -> "📂" to "Documents"
        "soins:vaccines" -> "💉" to "Vaccins"
        "suivi:labs" -> "🧪" to "Analyses"
        "link:emergency" -> "🚑" to "Fiche d'urgence"
        "mdph:progress" -> "📍" to "Avancement"
        "mdph:tasks" -> "✅" to "À faire"
        "mdph:pros" -> "🧑‍⚕️" to "Qui voir"
        "mdph:log" -> "📒" to "Suivi"
        "mdph:info" -> "ℹ️" to "Infos"
        "link:report" -> "📄" to "Rapport médecin"
        "suivi:sleep" -> "✍️" to "Noter"
        "body:pain" -> "🩹" to "Douleurs"
        "suivi:symptoms" -> "🌡️" to "Symptômes"
        "suivi:measures" -> "🩺" to "Mesures"
        "suivi:cycle" -> "✍️" to "Cycle"
        "suivi:journal" -> "📖" to "Journal"
        "suivi:calendar" -> "🗓️" to "Calendrier"
        "mieux:softday" -> "💛" to "Journée douce"
        "mind:feel" -> "💭" to "Ressenti et soutien"
        "habits:water" -> "💧" to "Eau"
        "habits:drinks" -> "🥤" to "Boissons"
        "habits:consumption" -> "🍃" to "Mes consommations"
        "moi:shop" -> "🛍️" to "Boutique"
        "moi:badges" -> "🏅" to "Badges et défis"
        else -> when {
            key.startsWith("stats:") -> "📊" to "Chiffres"
            key.startsWith("help:") -> "💡" to "Aide"
            else -> "•" to key
        }
    }
}
