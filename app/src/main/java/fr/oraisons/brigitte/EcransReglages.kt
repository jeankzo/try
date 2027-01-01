package fr.oraisons.brigitte

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

@Composable
private fun Choix(texte: String, detail: String?, choisi: Boolean, action: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(choisi, role = Role.RadioButton, onClick = action).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(choisi, null)
    Column(Modifier.padding(start = 12.dp)) {
        Text(texte)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Section(titre: String, contenu: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth()) {
    Text(
        titre, Modifier.padding(bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary,
    )
    contenu()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoixDate(initiale: LocalDate, aujourdhui: LocalDate, fermer: () -> Unit, choisir: (LocalDate) -> Unit) {
    fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val etat = rememberDatePickerState(
        initialSelectedDateMillis = initiale.millis(),
        yearRange = aujourdhui.year - 13..aujourdhui.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= aujourdhui.millis()
        },
    )
    DatePickerDialog(
        fermer,
        confirmButton = {
            TextButton({
                etat.selectedDateMillis?.let { choisir(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                fermer()
            }) { Text("Valider") }
        },
        dismissButton = { TextButton(fermer) { Text("Annuler") } },
    ) { DatePicker(etat) }
}

@Composable
fun EcranDepart(
    imposee: Variante?, feminin: Boolean, aujourdhui: LocalDate, annuler: (() -> Unit)?,
    commencer: (Variante, LocalDate, Boolean, Boolean) -> Unit,
) {
    var variante by rememberSaveable { mutableStateOf(imposee) }
    var jourDebut by rememberSaveable { mutableStateOf(aujourdhui.toEpochDay()) }
    var dejaPries by rememberSaveable { mutableStateOf(true) }
    var accordFeminin by rememberSaveable { mutableStateOf(feminin) }
    var calendrier by remember { mutableStateOf(false) }
    val debut = LocalDate.ofEpochDay(jourDebut)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.systemBarsPadding(), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(24.dp),
                Arrangement.spacedBy(24.dp),
            ) {
                Text("Oraisons de sainte Brigitte", style = MaterialTheme.typography.headlineMedium)
                Section(if (imposee == null) "Quelle prière choisissez-vous ?" else "Votre prière") {
                    (if (imposee == null) Variante.entries else listOf(imposee)).forEach { v ->
                        Choix("${v.titre}, chaque jour pendant ${v.duree}", v.resume, variante == v) { variante = v }
                    }
                }
                Section("Quand commencez-vous ?") {
                    Text(if (debut == aujourdhui) "Aujourd’hui, ${debut.enFrancais()}" else "Le ${debut.enFrancais()}")
                    TextButton({ calendrier = true }) { Text("J’ai déjà commencé : choisir une autre date") }
                    if (debut < aujourdhui) Row(
                        Modifier.fillMaxWidth().toggleable(dejaPries, role = Role.Checkbox) { dejaPries = it }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(dejaPries, null)
                        Text("Cocher tous les jours passés comme priés", Modifier.padding(start = 12.dp))
                    }
                }
                Section("Le texte vous fait parler") {
                    Choix("Au féminin", null, accordFeminin) { accordFeminin = true }
                    Choix("Au masculin", null, !accordFeminin) { accordFeminin = false }
                }
                Button({ commencer(variante!!, debut, dejaPries && debut < aujourdhui, accordFeminin) }, Modifier.fillMaxWidth(), enabled = variante != null) {
                    Text("Commencer")
                }
                if (annuler != null) TextButton(annuler, Modifier.fillMaxWidth()) { Text("Annuler") }
            }
        }
    }
    if (calendrier) ChoixDate(debut, aujourdhui, { calendrier = false }) { jourDebut = it.toEpochDay() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranOptions(depot: Depot, lecteur: Lecteur, aujourdhui: LocalDate, fermer: () -> Unit, preparer: (Variante) -> Unit) {
    val e = depot.etat
    val variante = e.variante!!
    val c = LocalContext.current
    fun message(t: String) = Toast.makeText(c, t, Toast.LENGTH_LONG).show()
    var calendrier by remember { mutableStateOf(false) }
    var recommencer by remember { mutableStateOf(false) }
    var aRestaurer by remember { mutableStateOf<Etat?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) message("Les notifications sont bloquées : le rappel ne pourra pas s’afficher. Autorisez-les dans les réglages du téléphone.")
    }
    fun choisirHeure() {
        val m = e.rappel ?: (20 * 60)
        TimePickerDialog(c, { _, h, min ->
            depot.modifier { it.copy(rappel = h * 60 + min) }
            Rappel.programmer(c, h * 60 + min)
            if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }, m / 60, m % 60, true).show()
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(depot.etat.versJson().toByteArray()) }
        }.onSuccess { message("Sauvegarde enregistrée.") }.onFailure { message("La sauvegarde n’a pas pu être enregistrée.") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            Etat.depuisJson(c.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
                .also { require(it.variante != null) }
        }.onSuccess { aRestaurer = it }.onFailure { message("Ce fichier n’est pas une sauvegarde de l’application.") }
    }

    Scaffold(topBar = {
        TopAppBar(
            { Text("Options", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { IconButton(fermer) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
        )
    }) { marges ->
        Box(Modifier.padding(marges).fillMaxSize(), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                Arrangement.spacedBy(20.dp),
            ) {
                Section("Voix") {
                    Voix.entries.forEach { v ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                Choix(v.nom, v.description, e.voix == v) {
                                    lecteur.arreter()
                                    depot.modifier { it.copy(voix = v) }
                                }
                            }
                            IconButton({ lecteur.extrait(v, e.vitesse) }) { Icon(Icons.Default.PlayArrow, "Écouter un extrait de ${v.nom}") }
                        }
                    }
                    Text("Vitesse : " + String.format(Locale.FRENCH, "%.1f", e.vitesse), Modifier.padding(top = 8.dp))
                    Slider(
                        e.vitesse, { x ->
                            val arrondi = Math.round(x * 10) / 10f
                            depot.modifier { it.copy(vitesse = arrondi) }
                            lecteur.vitesse(arrondi)
                        },
                        Modifier.semantics { contentDescription = "Vitesse de lecture" }, valueRange = VITESSE_MIN..VITESSE_MAX, steps = 7,
                    )
                }
                HorizontalDivider()
                Section("Texte") {
                    Text("Ô Jésus, douceur des cœurs", fontFamily = FontFamily.Serif, fontSize = e.tailleTexte.sp, lineHeight = (e.tailleTexte * 1.5f).sp)
                    Slider(
                        e.tailleTexte.toFloat(), { x -> depot.modifier { it.copy(tailleTexte = Math.round(x)) } },
                        Modifier.semantics { contentDescription = "Taille du texte" }, valueRange = 16f..34f, steps = 8,
                    )
                    Choix("Prières au féminin", null, e.feminin) { lecteur.arreter(); depot.modifier { it.copy(feminin = true) } }
                    Choix("Prières au masculin", null, !e.feminin) { lecteur.arreter(); depot.modifier { it.copy(feminin = false) } }
                }
                HorizontalDivider()
                Section("Apparence") {
                    Apparence.entries.forEach { a -> Choix(a.nom, null, e.apparence == a) { depot.modifier { it.copy(apparence = a) } } }
                }
                HorizontalDivider()
                Section("Rappel quotidien") {
                    Row(
                        Modifier.fillMaxWidth().toggleable(e.rappel != null, role = Role.Switch) { actif ->
                            if (actif) choisirHeure() else { depot.modifier { it.copy(rappel = null) }; Rappel.programmer(c, null) }
                        }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            e.rappel?.let { "Vers %d h %02d. La notification reste affichée jusqu’à ce que le jour soit coché.".format(it / 60, it % 60) } ?: "Aucun rappel",
                            Modifier.weight(1f),
                        )
                        Switch(e.rappel != null, null)
                    }
                    if (e.rappel != null) TextButton(::choisirHeure) { Text("Changer l’heure") }
                }
                HorizontalDivider()
                Section("Parcours") {
                    Variante.entries.forEach { v ->
                        val p = e.parcours[v]
                        Choix(
                            "${v.titre} (${v.duree})",
                            if (p == null) "Pas encore commencé" else "Commencé le ${p.debut.enFrancais()}", v == variante,
                        ) {
                            if (v != variante) {
                                if (p == null) preparer(v) else { lecteur.arreter(); depot.modifier { it.copy(variante = v) } }
                            }
                        }
                    }
                    Text(
                        "Passer de l’une à l’autre conserve les deux suivis.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton({ calendrier = true }) { Text("Corriger la date de début") }
                    TextButton({ recommencer = true }) { Text("Recommencer ce parcours à zéro") }
                }
                HorizontalDivider()
                Section("Sauvegarde") {
                    Text("Votre suivi reste sur ce téléphone. Enregistrez une copie de temps en temps, surtout avant de changer d’appareil.")
                    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ exporter.launch("oraisons-$aujourdhui.json") }) { Text("Enregistrer") }
                        OutlinedButton({ importer.launch(arrayOf("*/*")) }) { Text("Restaurer") }
                    }
                }
                HorizontalDivider()
                Section("À propos") {
                    Text(
                        "Ces prières sont traditionnellement attribuées à sainte Brigitte de Suède. Des « promesses » leur sont souvent " +
                            "attachées ; en 1954, le Saint-Office a averti que leur origine surnaturelle n’est pas établie. " +
                            "Elles ne sont donc pas reproduites ici.\n\n" +
                            "Voix de synthèse : modèle Kyutai TTS 1.6B (CC BY 4.0), d’après des lecteurs français du corpus CML-TTS, " +
                            "issu des livres audio LibriVox (CC BY 4.0). Les prénoms sont fictifs.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }

    val p = e.parcours.getValue(variante)
    if (calendrier) ChoixDate(p.debut, aujourdhui, { calendrier = false }) { d ->
        depot.modifier { it.copy(parcours = it.parcours + (variante to p.copy(debut = d))) }
    }
    if (recommencer) Confirmation(
        "Recommencer à zéro ?", "Le suivi (${pluriel(p.jours.size, "jour")} de prière) de « ${variante.titre} » sera effacé quand vous appuierez sur « Commencer ».", "Recommencer",
        { recommencer = false },
    ) { preparer(variante) }
    aRestaurer?.let { sauvegarde ->
        Confirmation(
            "Restaurer cette sauvegarde ?", "Elle remplacera le suivi et les réglages actuels.", "Restaurer", { aRestaurer = null },
        ) {
            lecteur.arreter()
            depot.modifier { sauvegarde }
            Rappel.programmer(c, sauvegarde.rappel)
            message("Suivi restauré.")
        }
    }
}

@Composable
private fun Confirmation(titre: String, texte: String, action: String, fermer: () -> Unit, faire: () -> Unit) = AlertDialog(
    fermer,
    title = { Text(titre) }, text = { Text(texte) },
    confirmButton = { TextButton({ fermer(); faire() }) { Text(action) } },
    dismissButton = { TextButton(fermer) { Text("Annuler") } },
)
