package com.medipote.app.domain

/** A setting of the settings page, with the group it lives in and the words people use for it. */
data class SettingEntry(val group: String, val emoji: String, val label: String, val words: List<String>)

/**
 * The search field of the settings: one line per setting, so « eau », « nuit » or « batterie » opens the right group.
 * Typed words are only matched here, never kept or sent.
 */
object SettingsIndex {
    val GROUPS: Map<String, String> = linkedMapOf(
        "look" to "Apparence", "reminders" to "Rappels et notifications", "sleep" to "Sommeil", "health" to "Mesures de santé",
        "privacy" to "Confidentialité et sauvegarde", "mind" to "Ce qui m'accompagne et soutien", "watch" to "Montre",
        "game" to "Jeu et récompenses", "about" to "Aide et à propos",
    )

    val ENTRIES: List<SettingEntry> = listOf(
        SettingEntry("look", "🌓", "Thème clair, sombre ou automatique", listOf("sombre", "clair", "mode nuit", "dark", "thème")),
        SettingEntry("look", "🎨", "Couleurs et police", listOf("couleur", "accent", "police", "taille du texte", "personnaliser")),
        SettingEntry("look", "🏠", "Mon accueil : ce qui s'affiche", listOf("accueil", "cartes de l'accueil", "mise en page", "simple", "complet")),
        SettingEntry("look", "🗂️", "Mes cartes de chaque onglet", listOf("cartes", "ranger", "masquer", "onglets")),
        SettingEntry("reminders", "🍽️", "Mes repas et mon réveil", listOf("repas", "petit-déjeuner", "déjeuner", "dîner", "réveil", "coucher", "prise liée au repas")),
        SettingEntry("reminders", "⏸️", "Pause des rappels", listOf("pause", "vacances", "voyage", "silence", "week-end")),
        SettingEntry("reminders", "✈️", "Voyage et décalage horaire", listOf("voyage", "fuseau", "décalage", "jet lag")),
        SettingEntry("reminders", "🔔", "Notifications de prise", listOf("notification", "rappel", "alarme", "son", "vibration")),
        SettingEntry("reminders", "🔋", "Batterie et alarmes exactes", listOf("batterie", "optimisation", "retard", "alarme exacte", "pop-up")),
        SettingEntry("reminders", "🔕", "Heures calmes", listOf("silence", "nuit", "ne pas déranger", "heures calmes")),
        SettingEntry("reminders", "💧", "Rappels pour boire", listOf("eau", "hydratation", "boire", "verre", "objectif d'eau", "boissons chaudes", "thé")),
        SettingEntry("sleep", "🌙", "Objectif de sommeil", listOf("sommeil", "heures de sommeil", "objectif")),
        SettingEntry("sleep", "🌅", "Rappel du matin « Bien dormi ? »", listOf("rappel du matin", "bien dormi", "nuit")),
        SettingEntry("sleep", "🕯️", "Un mot le soir pour me préparer à dormir", listOf("doucement vers la nuit", "avant de dormir", "soir", "endormissement")),
        SettingEntry("sleep", "🌆", "Un seul rappel en fin de journée", listOf("fin de journée", "noter ma journée", "rappel du soir", "un seul rappel", "soir")),
        SettingEntry("sleep", "✨", "Rituels du matin et du soir, récap de la semaine", listOf("rituel", "récap", "dimanche", "semaine")),
        SettingEntry("health", "🩺", "Mesures de santé à suivre", listOf("tension", "poids", "pouls", "glycémie", "température", "saturation", "mesure")),
        SettingEntry("health", "🍃", "Suivre mes consommations", listOf("alcool", "tabac", "cigarette", "vape", "nicotine", "e-cigarette", "liquide", "cannabis", "consommation", "verres", "habitudes", "boire")),
        SettingEntry("privacy", "🔒", "Verrouillage de l'appli", listOf("code", "empreinte", "verrouiller", "sécurité", "pin")),
        SettingEntry("privacy", "🚑", "Fiche d'urgence sur l'écran verrouillé", listOf("urgence", "écran verrouillé", "secours")),
        SettingEntry("privacy", "💾", "Sauvegarde et restauration", listOf("sauvegarde", "exporter", "restaurer", "changer de téléphone", "mot de passe", "chiffrer")),
        SettingEntry("privacy", "👤", "Profil médical", listOf("profil", "allergies", "antécédents", "cycle", "date de naissance")),
        SettingEntry("privacy", "🐾", "Nom du compagnon", listOf("renommer", "nom", "compagnon")),
        SettingEntry("privacy", "🗑️", "Tout effacer", listOf("effacer", "supprimer", "réinitialiser", "remise à zéro")),
        SettingEntry("mind", "🌿", "Mes conditions, symptômes et missions", listOf("condition", "maladie", "symptômes à suivre", "missions", "accompagne")),
        SettingEntry("mind", "🔎", "Comprendre : explications et conseils", listOf("comprendre", "conseils", "explications", "alertes")),
        SettingEntry("mind", "🤗", "Mes personnes de confiance et soutien", listOf("soutien", "personnes de confiance", "cœur", "ça ne va pas", "numéros", "3114")),
        SettingEntry("watch", "⌚", "Montre connectée", listOf("montre", "wear os", "synchroniser", "vibration de la montre")),
        SettingEntry("game", "🍃", "Mode sobre : sans points ni jeu", listOf("sobre", "sans points", "sans jeu", "badges", "boutique", "série")),
        SettingEntry("game", "🎮", "Règles du jeu et récompenses", listOf("points", "défis", "série", "joker", "récompense")),
        SettingEntry("about", "👋", "Revoir le petit tour", listOf("tour", "visite", "bienvenue", "introduction")),
        SettingEntry("about", "💡", "Une idée, un souci ?", listOf("idée", "suggestion", "souci", "problème", "contact")),
        SettingEntry("about", "ℹ️", "À propos et avertissement", listOf("version", "à propos", "avertissement", "aide-mémoire")),
    )

    private fun norm(s: String) = java.text.Normalizer.normalize(s.lowercase(java.util.Locale.FRANCE), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** The settings that match [text] (every word of it, start of a word or inside), best first; nothing for less than two letters. */
    fun query(text: String): List<SettingEntry> {
        val words = norm(text).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.sumOf { it.length } < 2) return emptyList()
        return ENTRIES.mapNotNull { e ->
            val label = norm(e.label)
            val keys = e.words.map(::norm)
            var score = 0
            for (w in words) {
                score += when {
                    label.split(' ').any { it.startsWith(w) } -> 3
                    keys.any { k -> k.split(' ').any { it.startsWith(w) } } -> 2
                    label.contains(w) || keys.any { it.contains(w) } -> 1
                    else -> return@mapNotNull null
                }
            }
            e to score
        }.sortedByDescending { it.second }.map { it.first }
    }
}
