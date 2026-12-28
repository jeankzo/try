package fr.oraisons.brigitte

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

/** Vitesses proposées pendant l'écoute ; les options permettent un réglage plus fin. */
private val VITESSES = listOf(.8f, 1f, 1.1f, 1.2f, 1.3f, 1.4f, 1.5f)
private fun Float.enVitesse() = "x" + String.format(Locale.FRENCH, "%.1f", this)

@Composable
fun EcranPriere(
    etapes: List<Etape>, etat: Etat, parcours: Parcours, lecteur: Lecteur, aujourdhui: LocalDate,
    modifier: ((Etat) -> Etat) -> Unit, cocher: () -> Unit,
) {
    val variante = etat.variante!!
    val marque = etat.marquePages[variante]?.takeIf { it in etapes.indices }
    val liste = rememberLazyListState(marque ?: 0)
    val portee = rememberCoroutineScope()
    LaunchedEffect(lecteur.etape) { if (lecteur.etape in etapes.indices) liste.animateScrollToItem(lecteur.etape) }
    // On lit longtemps sans toucher l'écran : il ne doit pas s'éteindre tout seul.
    val vue = LocalView.current
    DisposableEffect(vue) { vue.keepScreenOn = true; onDispose { vue.keepScreenOn = false } }

    Column {
        if (marque != null) BandeauMarquePage(
            nomPrecis(etapes, marque),
            aller = { portee.launch { liste.animateScrollToItem(marque) } },
            effacer = { modifier { it.marquer(null) } },
        )
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), liste,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(etapes) { i, e ->
                BlocPriere(
                    e, nomPrecis(etapes, i), etat.tailleTexte, active = i == lecteur.etape, marque = i == marque,
                    marquer = { oui -> modifier { it.marquer(if (oui) i else null) } },
                ) { lecteur.lireDepuis(i, etapes, etat) }
            }
            item {
                val fait = aujourdhui in parcours.jours
                if (peutCocher(parcours, variante, aujourdhui, aujourdhui)) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (fait) OutlinedButton(cocher) { Icon(Icons.Default.Check, null); Text("  Prié aujourd’hui") }
                        else Button(cocher) { Text("J’ai prié aujourd’hui") }
                    }
                }
            }
        }
        BarreLecture(etapes, etat, lecteur) { v -> modifier { it.copy(vitesse = v) }; lecteur.vitesse(v) }
    }
}

@Composable
private fun BandeauMarquePage(nom: String, aller: () -> Unit, effacer: () -> Unit) =
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bookmark, null, Modifier.size(20.dp))
            Text(
                nom, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(aller) { Text("Y aller") }
            TextButton(effacer) { Text("Effacer") }
        }
    }

@Composable
private fun BarreLecture(etapes: List<Etape>, etat: Etat, lecteur: Lecteur, changerVitesse: (Float) -> Unit) {
    val variante = etat.variante!!
    val enCours = lecteur.etape.takeIf { it in etapes.indices }
    // Endroit gardé d'une écoute précédente, quand rien n'est chargé dans le lecteur.
    val reprise = remember(lecteur.etape, lecteur.enLecture, etat) { lecteur.aReprendre(variante) }?.takeIf { it in etapes.indices }
    val position = enCours ?: reprise
    var menu by remember { mutableStateOf(false) }

    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                when {
                    enCours != null && lecteur.enLecture -> nomPrecis(etapes, enCours)
                    position != null -> "En pause : ${nomPrecis(etapes, position)}"
                    else -> "Écouter la prière"
                },
                Modifier.padding(horizontal = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.widthIn(max = 480.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                IconButton({ lecteur.lireDepuis(0, etapes, etat) }, enabled = position != null) {
                    Icon(Icons.Default.Replay, "Reprendre depuis le début")
                }
                IconButton({ lecteur.lireDepuis(position!! - 1, etapes, etat) }, enabled = (position ?: 0) > 0) {
                    Icon(Icons.Default.SkipPrevious, "Prière précédente")
                }
                FilledIconButton({ lecteur.lireOuPause(etapes, etat) }, Modifier.size(52.dp)) {
                    if (lecteur.enLecture && enCours != null) Icon(Icons.Default.Pause, "Mettre en pause")
                    else Icon(Icons.Default.PlayArrow, if (position != null) "Reprendre l’écoute" else "Écouter")
                }
                IconButton({ lecteur.lireDepuis(position!! + 1, etapes, etat) }, enabled = position != null && position < etapes.lastIndex) {
                    Icon(Icons.Default.SkipNext, "Prière suivante")
                }
                Box {
                    TextButton({ menu = true }, Modifier.semantics { contentDescription = "Vitesse de lecture, ${etat.vitesse.enVitesse()}" }) {
                        Text(etat.vitesse.enVitesse())
                    }
                    DropdownMenu(menu, { menu = false }) {
                        VITESSES.forEach { v ->
                            DropdownMenuItem(
                                { Text(v.enVitesse()) }, { menu = false; changerVitesse(v) },
                                trailingIcon = { if (v == etat.vitesse) Icon(Icons.Default.Check, "vitesse actuelle") },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlocPriere(
    e: Etape, nom: String, taille: Int, active: Boolean, marque: Boolean, marquer: (Boolean) -> Unit, lire: () -> Unit,
) {
    val corps = if (e.commune) taille * .85f else taille.toFloat()
    Surface(
        Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = when {
            active -> MaterialTheme.colorScheme.onSecondaryContainer
            e.commune -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onBackground
        },
    ) {
        Column(
            Modifier.clickable(onClickLabel = "écouter à partir d’ici", onClick = lire).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    e.titre, Modifier.weight(1f).semantics { heading() },
                    color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.secondary,
                    fontFamily = FontFamily.Serif, fontSize = (corps * 1.15f).sp, lineHeight = (corps * 1.4f).sp,
                )
                IconToggleButton(marque, marquer) {
                    if (marque) Icon(Icons.Default.Bookmark, "Effacer le marque-page : $nom", tint = MaterialTheme.colorScheme.secondary)
                    else Icon(Icons.Outlined.BookmarkBorder, "Poser le marque-page : $nom", tint = MaterialTheme.colorScheme.outline)
                }
            }
            e.paragraphes.forEach {
                Text(it, fontFamily = FontFamily.Serif, fontSize = corps.sp, lineHeight = (corps * 1.5f).sp)
            }
        }
    }
}
