package fr.oraisons.brigitte

import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

enum class Variante(val titre: String, val duree: String, val annees: Long, val resume: String) {
    UN_AN("Les 15 oraisons", "1\u00a0an", 1, "15 oraisons sur la Passion, chacune précédée d’un Notre Père et d’un Je vous salue Marie."),
    DOUZE_ANS("Les 7 prières du Précieux Sang", "12\u00a0ans", 12, "7 offrandes du Précieux Sang, chacune suivie d’un Notre Père et d’un Je vous salue Marie."),
}

/** Un parcours : la date de fin est fixe. Un jour non coché manque, sans rien décaler. */
data class Parcours(val debut: LocalDate, val jours: Set<LocalDate> = emptySet())

data class Bilan(
    val debut: LocalDate,
    val dernierJour: LocalDate,
    val totalJours: Int,
    val joursPries: Int,
    /** Jours passés non cochés ; aujourd'hui n'est pas encore « manqué ». */
    val joursManques: Int,
    val joursEcoules: Int,
    val joursRestants: Int,
    val ecoule: Period,
    val restant: Period,
    val termine: Boolean,
) {
    val fraction get() = joursEcoules.toFloat() / totalJours
}

fun dernierJour(debut: LocalDate, v: Variante): LocalDate = debut.plusYears(v.annees).minusDays(1)

/** Un jour est « écoulé » s'il est passé, ou si c'est aujourd'hui et qu'il est coché. */
fun bilan(p: Parcours, v: Variante, aujourdhui: LocalDate): Bilan {
    val fin = dernierJour(p.debut, v)
    val lendemainFin = fin.plusDays(1)
    val total = ChronoUnit.DAYS.between(p.debut, lendemainFin).toInt()
    val pries = p.jours.count { it >= p.debut && it <= fin && it <= aujourdhui }
    val borne = (if (aujourdhui in p.jours) aujourdhui.plusDays(1) else aujourdhui)
        .coerceIn(p.debut, lendemainFin)
    val ecoules = ChronoUnit.DAYS.between(p.debut, borne).toInt()
    return Bilan(
        debut = p.debut, dernierJour = fin, totalJours = total, joursPries = pries,
        joursManques = ecoules - pries, joursEcoules = ecoules, joursRestants = total - ecoules,
        ecoule = Period.between(p.debut, borne), restant = Period.between(borne, lendemainFin),
        termine = ecoules == total,
    )
}

fun peutCocher(p: Parcours, v: Variante, jour: LocalDate, aujourdhui: LocalDate) =
    jour >= p.debut && jour <= aujourdhui && jour <= dernierJour(p.debut, v)

fun pluriel(n: Int, mot: String) = if (n < 2 || mot.endsWith("s")) "$n $mot" else "$n ${mot}s"

fun Period.enFrancais(): String {
    val parts = buildList {
        if (years > 0) add(pluriel(years, "an"))
        if (months > 0) add(pluriel(months, "mois"))
        if (days > 0) add(pluriel(days, "jour"))
    }
    return when (parts.size) {
        0 -> "0 jour"
        1 -> parts[0]
        else -> parts.dropLast(1).joinToString(", ") + " et " + parts.last()
    }
}
