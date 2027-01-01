package fr.oraisons.brigitte

import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

enum class Variante(val titre: String, val duree: String, val annees: Long, val resume: String) {
    UN_AN("Les 15 oraisons", "1\u00a0an", 1, "15 oraisons sur la Passion, chacune précédée d’un Notre Père et d’un Je vous salue Marie."),
    DOUZE_ANS("Les 7 prières du Précieux Sang", "12\u00a0ans", 12, "7 offrandes du Précieux Sang, chacune suivie d’un Notre Père et d’un Je vous salue Marie."),
}

/** Un parcours compte un nombre fixe de jours de prière : chaque jour manqué repousse la fin d'un jour. */
data class Parcours(val debut: LocalDate, val jours: Set<LocalDate> = emptySet())

data class Bilan(
    val debut: LocalDate,
    /** Fin prévue si aucun autre jour ne manque, ou dernier jour prié si le parcours est terminé. */
    val dernierJour: LocalDate,
    val totalJours: Int,
    val joursPries: Int,
    /** Jours passés non cochés ; aujourd'hui n'est pas encore « manqué ». */
    val joursManques: Int,
    /** Jours de prière encore à faire, celui d'aujourd'hui compris s'il n'est pas coché. */
    val joursRestants: Int,
    val prie: Period,
    val restant: Period,
) {
    val termine get() = joursRestants == 0
    val fraction get() = joursPries.toFloat() / totalJours
}

fun totalJours(debut: LocalDate, v: Variante): Int =
    if (v == Variante.UN_AN) 365 else ChronoUnit.DAYS.between(debut, debut.plusYears(v.annees)).toInt()

fun bilan(p: Parcours, v: Variante, aujourdhui: LocalDate): Bilan {
    val total = totalJours(p.debut, v)
    val pries = p.jours.filter { it >= p.debut && it <= aujourdhui }.sorted().take(total)
    val restants = total - pries.size
    // Premier jour qu'il reste à prier.
    val prochain = if (aujourdhui in p.jours) aujourdhui.plusDays(1) else aujourdhui
    val fin = if (restants == 0) pries.last() else prochain.plusDays(restants - 1L)
    val passes = ChronoUnit.DAYS.between(p.debut, if (restants == 0) fin.plusDays(1) else prochain).toInt()
    return Bilan(
        debut = p.debut, dernierJour = fin, totalJours = total, joursPries = pries.size,
        joursManques = passes - pries.size, joursRestants = restants,
        prie = Period.between(p.debut, p.debut.plusDays(pries.size.toLong())),
        restant = if (restants == 0) Period.ZERO else Period.between(prochain, fin.plusDays(1)),
    )
}

/** Jour passé, non coché, qui repousse la fin. Il reste possible de le cocher après coup. */
fun manque(p: Parcours, b: Bilan, jour: LocalDate, aujourdhui: LocalDate) =
    jour >= p.debut && jour < aujourdhui && jour <= b.dernierJour && jour !in p.jours

/** Une fois tous les jours faits, on peut encore décocher, mais plus rien ajouter. */
fun peutCocher(p: Parcours, v: Variante, jour: LocalDate, aujourdhui: LocalDate) =
    jour >= p.debut && jour <= aujourdhui && (jour in p.jours || !bilan(p, v, aujourdhui).termine)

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
