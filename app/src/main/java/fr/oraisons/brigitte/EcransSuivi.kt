package fr.oraisons.brigitte

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val moisAnnee = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
private val dateLongue = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
fun LocalDate.enFrancais(): String = format(dateLongue).let { if (dayOfMonth == 1) "1er" + it.drop(1) else it }

@Composable
private fun Page(contenu: @Composable () -> Unit) = Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
    Column(
        Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(16.dp),
    ) { contenu() }
}

@Composable
fun EcranCalendrier(v: Variante, p: Parcours, aujourdhui: LocalDate, basculer: (LocalDate) -> Unit) {
    val b = bilan(p, v, aujourdhui)
    val fin = b.dernierJour
    val premierMois = YearMonth.from(p.debut)
    val dernierMois = YearMonth.from(fin)
    val moisCourant = YearMonth.from(aujourdhui).coerceIn(premierMois, dernierMois)
    var texteMois by rememberSaveable(v, p.debut) { mutableStateOf(moisCourant.toString()) }
    val mois = YearMonth.parse(texteMois).coerceIn(premierMois, dernierMois)

    Page {
        if (peutCocher(p, v, aujourdhui, aujourdhui)) {
            val fait = aujourdhui in p.jours
            if (fait) OutlinedButton({ basculer(aujourdhui) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Check, null); Text("  Prié aujourd’hui")
            } else Button({ basculer(aujourdhui) }, Modifier.fillMaxWidth()) { Text("Cocher aujourd’hui") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ texteMois = mois.minusMonths(1).toString() }, enabled = mois > premierMois) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mois précédent")
            }
            Text(
                mois.format(moisAnnee).replaceFirstChar(Char::uppercase), Modifier.weight(1f),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge,
            )
            IconButton({ texteMois = mois.plusMonths(1).toString() }, enabled = mois < dernierMois) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Mois suivant")
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.clearAndSetSemantics { }) {
                listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.").forEach {
                    Text(
                        it, Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val decalage = mois.atDay(1).dayOfWeek.value - 1
            val cases = List<LocalDate?>(decalage) { null } + (1..mois.lengthOfMonth()).map(mois::atDay)
            cases.chunked(7).forEach { semaine ->
                Row {
                    semaine.forEach { j ->
                        Box(Modifier.weight(1f)) { if (j != null) CaseJour(j, p, v, b, aujourdhui) { basculer(j) } }
                    }
                    repeat(7 - semaine.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        Text(
            pluriel((1..mois.lengthOfMonth()).count { mois.atDay(it).let { j -> j in p.jours && j >= p.debut && j <= fin } }, "jour") + " de prière ce mois-ci. " +
                "Touchez un jour pour le cocher ou le décocher.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        if (b.joursManques > 0) Text(
            "En rouge : ${pluriel(b.joursManques, if (b.joursManques > 1) "jours manquants" else "jour manquant")} depuis le début. " +
                "Chacun repousse la fin d’un jour. Si vous aviez prié ce jour-là, touchez-le pour le cocher.",
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
        )
        if (mois != moisCourant) TextButton({ texteMois = moisCourant.toString() }) { Text("Revenir au mois en cours") }
    }
}

@Composable
private fun CaseJour(j: LocalDate, p: Parcours, v: Variante, b: Bilan, aujourdhui: LocalDate, basculer: () -> Unit) {
    val possible = peutCocher(p, v, j, aujourdhui)
    val prie = possible && j in p.jours
    val manque = manque(p, b, j, aujourdhui)
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).padding(2.dp).clip(CircleShape)
            .background(when { prie -> c.primary; manque -> c.error; else -> Color.Transparent })
            .then(if (j == aujourdhui) Modifier.border(2.dp, c.secondary, CircleShape) else Modifier)
            .toggleable(prie, enabled = possible, role = Role.Checkbox) { basculer() }
            .semantics { contentDescription = j.enFrancais(); if (manque) stateDescription = "Jour manquant" },
        Alignment.Center,
    ) {
        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${j.dayOfMonth}",
                color = when { prie -> c.onPrimary; manque -> c.onError; possible -> c.onSurface; else -> c.outline.copy(alpha = .6f) },
                fontWeight = if (j == aujourdhui) FontWeight.Bold else null,
            )
            if (prie) Icon(Icons.Default.Check, null, Modifier.width(14.dp).aspectRatio(1f), tint = c.onPrimary)
            else if (manque) Icon(Icons.Default.Close, null, Modifier.width(14.dp).aspectRatio(1f), tint = c.onError)
        }
    }
}

@Composable
fun EcranAvancee(v: Variante, p: Parcours, aujourdhui: LocalDate) {
    val b = bilan(p, v, aujourdhui)
    val c = MaterialTheme.colorScheme
    Page {
        Text("${v.titre}, pendant ${v.duree}", color = c.onSurfaceVariant)
        if (b.termine) {
            Text("Votre parcours est arrivé à son terme.", style = MaterialTheme.typography.headlineMedium)
        } else {
            Column {
                Text("Chemin parcouru", color = c.onSurfaceVariant)
                Text(b.prie.enFrancais(), style = MaterialTheme.typography.headlineMedium, color = c.secondary)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator({ b.fraction }, Modifier.fillMaxWidth().clearAndSetSemantics { }, drawStopIndicator = {})
            Row {
                Text("${pluriel(b.joursPries, "jour")} sur ${b.totalJours}", Modifier.weight(1f))
                Text(String.format(Locale.FRENCH, "%.1f %%", b.fraction * 100))
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = c.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                if (!b.termine) Ligne("Il reste", b.restant.enFrancais())
                Ligne("Jours priés", "${b.joursPries}")
                Ligne("Jours restants", "${b.joursRestants}")
                Ligne("Jours manquants", "${b.joursManques}")
                Ligne("Début", b.debut.enFrancais())
                Ligne(if (b.termine) "Dernier jour" else "Fin prévue", b.dernierJour.enFrancais())
            }
        }
        Text(if (v == Variante.UN_AN) "Mois par mois" else "Année par année", style = MaterialTheme.typography.titleLarge)
        periodes(p, v, b.dernierJour).forEach { (nom, debut, suivant) ->
            val total = (suivant.toEpochDay() - debut.toEpochDay()).toInt()
            val pries = p.jours.count { it >= debut && it < suivant && it <= aujourdhui }
            val pasCommencee = debut > aujourdhui
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(nom, Modifier.weight(1f), color = if (pasCommencee) c.outline else c.onSurface)
                    Text(if (pasCommencee) "à venir" else "$pries / $total", color = if (pasCommencee) c.outline else c.onSurface)
                }
                LinearProgressIndicator(
                    { pries.toFloat() / total }, Modifier.fillMaxWidth().clearAndSetSemantics { },
                    color = c.secondary, drawStopIndicator = {},
                )
            }
        }
    }
}

@Composable
private fun Ligne(nom: String, valeur: String) = Row {
    Text(nom, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(valeur, Modifier.padding(start = 12.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Medium)
}

/** Mois ou années comptés depuis la date de début, jusqu'à la fin prévue : il y en a plus de douze si des jours manquent. */
fun periodes(p: Parcours, v: Variante, fin: LocalDate): List<Triple<String, LocalDate, LocalDate>> {
    fun bord(n: Long) = if (v == Variante.UN_AN) p.debut.plusMonths(n) else p.debut.plusYears(n)
    return generateSequence(1L) { it + 1 }.takeWhile { bord(it - 1) <= fin }.map { n ->
        Triple((if (v == Variante.UN_AN) "Mois " else "Année ") + n, bord(n - 1), minOf(bord(n), fin.plusDays(1)))
    }.toList()
}
