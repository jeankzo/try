package fr.oraisons.brigitte

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun EcranPriere(etapes: List<Etape>, etat: Etat, parcours: Parcours, lecteur: Lecteur, aujourdhui: LocalDate, cocher: () -> Unit) {
    val liste = rememberLazyListState()
    LaunchedEffect(lecteur.etape) { if (lecteur.etape in etapes.indices) liste.animateScrollToItem(lecteur.etape) }
    // On lit longtemps sans toucher l'écran : il ne doit pas s'éteindre tout seul.
    val vue = LocalView.current
    DisposableEffect(vue) { vue.keepScreenOn = true; onDispose { vue.keepScreenOn = false } }

    Column {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), liste,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(etapes) { i, e ->
                BlocPriere(e, etat.tailleTexte, active = i == lecteur.etape) { lecteur.lireDepuis(i, etapes, etat) }
            }
            item {
                val fait = aujourdhui in parcours.jours
                if (peutCocher(parcours, etat.variante!!, aujourdhui, aujourdhui)) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (fait) OutlinedButton(cocher) { Icon(Icons.Default.Check, null); Text("  Prié aujourd’hui") }
                        else Button(cocher) { Text("J’ai prié aujourd’hui") }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (lecteur.etape in etapes.indices) etapes[lecteur.etape].titre else "Écouter la prière",
                    Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                IconButton({ lecteur.lireDepuis(lecteur.etape - 1, etapes, etat) }, enabled = lecteur.etape > 0) {
                    Icon(Icons.Default.SkipPrevious, "Prière précédente")
                }
                FilledIconButton({ lecteur.lireOuPause(etapes, etat) }, Modifier.size(52.dp)) {
                    if (lecteur.enLecture && lecteur.etape >= 0) Icon(Icons.Default.Pause, "Mettre en pause")
                    else Icon(Icons.Default.PlayArrow, "Écouter")
                }
                IconButton({ lecteur.lireDepuis(lecteur.etape + 1, etapes, etat) }, enabled = lecteur.etape in 0 until etapes.lastIndex) {
                    Icon(Icons.Default.SkipNext, "Prière suivante")
                }
            }
        }
    }
}

@Composable
private fun BlocPriere(e: Etape, taille: Int, active: Boolean, lire: () -> Unit) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                e.titre, Modifier.semantics { heading() },
                color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.secondary,
                fontFamily = FontFamily.Serif, fontSize = (corps * 1.15f).sp, lineHeight = (corps * 1.4f).sp,
            )
            e.paragraphes.forEach {
                Text(it, fontFamily = FontFamily.Serif, fontSize = corps.sp, lineHeight = (corps * 1.5f).sp)
            }
        }
    }
}
