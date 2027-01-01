package fr.oraisons.brigitte

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDate

class App : Application() {
    val depot by lazy { Depot(this) }
    override fun onCreate() {
        super.onCreate()
        Rappel.creerCanal(this)
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var lecteur: Lecteur

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lecteur = Lecteur(applicationContext)
        val depot = (application as App).depot
        Rappel.programmer(this, depot.etat.rappel)
        setContent {
            // La notification disparaît dès que le jour est coché, et son compte suit le calendrier.
            LaunchedEffect(depot.etat) { Rappel.actualiser(this@MainActivity, depot.etat) }
            val sombre = estSombre(depot.etat.apparence)
            LaunchedEffect(sombre) {
                WindowCompat.getInsetsController(window, window.decorView).run {
                    isAppearanceLightStatusBars = !sombre
                    isAppearanceLightNavigationBars = !sombre
                }
            }
            Theme(sombre) { Application(depot, lecteur) }
        }
    }

    override fun onStart() { super.onStart(); lecteur.connecter() }
    override fun onStop() { lecteur.deconnecter(); super.onStop() }
}

@Composable
fun estSombre(a: Apparence) = when (a) {
    Apparence.SYSTEME -> isSystemInDarkTheme()
    Apparence.CLAIR -> false
    Apparence.SOMBRE -> true
}

private val Clair = lightColorScheme(
    primary = Color(0xFF2B3A55), onPrimary = Color(0xFFFBF8F1),
    primaryContainer = Color(0xFFDDE2EC), onPrimaryContainer = Color(0xFF1B2639),
    secondary = Color(0xFF7A5C1E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBDDB9), onSecondaryContainer = Color(0xFF3B2B08),
    background = Color(0xFFF7F2E8), onBackground = Color(0xFF26231D),
    surface = Color(0xFFF7F2E8), onSurface = Color(0xFF26231D),
    error = Color(0xFFB3261E), onError = Color.White,
    surfaceVariant = Color(0xFFE9E2D2), onSurfaceVariant = Color(0xFF585244),
    surfaceContainer = Color(0xFFEFE8DA), surfaceContainerLow = Color(0xFFFCF9F2),
    surfaceContainerHigh = Color(0xFFEFE8DA), surfaceContainerHighest = Color(0xFFE9E2D2),
    outline = Color(0xFF8A8271), outlineVariant = Color(0xFFD5CCB9),
)
private val Sombre = darkColorScheme(
    primary = Color(0xFFB9C6DE), onPrimary = Color(0xFF1B2639),
    primaryContainer = Color(0xFF35435F), onPrimaryContainer = Color(0xFFDDE5F4),
    secondary = Color(0xFFDCC48A), onSecondary = Color(0xFF3B2B08),
    secondaryContainer = Color(0xFF4E3F1C), onSecondaryContainer = Color(0xFFF3E3BB),
    background = Color(0xFF16181F), onBackground = Color(0xFFE6E1D6),
    surface = Color(0xFF16181F), onSurface = Color(0xFFE6E1D6),
    error = Color(0xFFE5645A), onError = Color(0xFF2B0504),
    surfaceVariant = Color(0xFF2C2F39), onSurfaceVariant = Color(0xFFB9B4A8),
    surfaceContainer = Color(0xFF1E212A), surfaceContainerLow = Color(0xFF1E212A),
    surfaceContainerHigh = Color(0xFF272A34), surfaceContainerHighest = Color(0xFF2C2F39),
    outline = Color(0xFF8D897E), outlineVariant = Color(0xFF3C3F49),
)

@Composable
fun Theme(sombre: Boolean, contenu: @Composable () -> Unit) {
    val t = MaterialTheme.typography
    MaterialTheme(
        colorScheme = if (sombre) Sombre else Clair,
        typography = t.copy(
            headlineMedium = t.headlineMedium.copy(fontFamily = FontFamily.Serif),
            headlineSmall = t.headlineSmall.copy(fontFamily = FontFamily.Serif),
            titleLarge = t.titleLarge.copy(fontFamily = FontFamily.Serif),
        ),
        content = contenu,
    )
}

private enum class Onglet(val titre: String, val icone: ImageVector) {
    PRIERE("Prière", Icons.AutoMirrored.Outlined.MenuBook),
    CALENDRIER("Calendrier", Icons.Outlined.CalendarMonth),
    AVANCEE("Avancée", Icons.Outlined.Timeline),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Application(depot: Depot, lecteur: Lecteur, dateFixe: LocalDate? = null) {
    val etat = depot.etat
    var aujourdhui by remember { mutableStateOf(dateFixe ?: LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        aujourdhui = dateFixe ?: LocalDate.now()
        onPauseOrDispose { }
    }
    var onglet by rememberSaveable { mutableStateOf(Onglet.PRIERE) }
    var options by rememberSaveable { mutableStateOf(false) }
    // Variante dont on prépare le départ, depuis les options.
    var preparer by rememberSaveable { mutableStateOf<Variante?>(null) }

    val variante = etat.variante
    if (variante == null || preparer != null) {
        if (preparer != null) BackHandler { preparer = null }
        EcranDepart(
            imposee = preparer, feminin = etat.feminin, aujourdhui = aujourdhui,
            annuler = if (preparer != null) ({ preparer = null }) else null,
        ) { v, debut, dejaPries, feminin ->
            lecteur.arreter()
            depot.modifier { it.copy(feminin = feminin) }
            depot.commencer(v, debut, dejaPries, aujourdhui)
            lecteur.oublier(v)
            preparer = null; options = false; onglet = Onglet.PRIERE
        }
        return
    }
    if (options) {
        BackHandler { options = false }
        EcranOptions(depot, lecteur, aujourdhui, fermer = { options = false }, preparer = { preparer = it })
        return
    }

    val parcours = etat.parcours.getValue(variante)
    val contexte = LocalContext.current
    val etapes = remember(variante, etat.feminin) { Prieres(contexte).etapes(variante, etat.feminin) }
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(if (onglet == Onglet.PRIERE) variante.titre else onglet.titre, style = MaterialTheme.typography.titleLarge) },
                actions = { IconButton({ options = true }) { Icon(Icons.Outlined.Settings, "Options") } },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            NavigationBar {
                Onglet.entries.forEach { o ->
                    NavigationBarItem(onglet == o, { onglet = o }, { Icon(o.icone, null) }, label = { Text(o.titre) })
                }
            }
        },
    ) { marges ->
        Box(Modifier.padding(marges)) {
            when (onglet) {
                Onglet.PRIERE -> EcranPriere(etapes, etat, parcours, lecteur, aujourdhui, depot::modifier) { depot.basculer(aujourdhui, aujourdhui) }
                Onglet.CALENDRIER -> EcranCalendrier(variante, parcours, aujourdhui) { depot.basculer(it, aujourdhui) }
                Onglet.AVANCEE -> EcranAvancee(variante, parcours, aujourdhui)
            }
        }
    }
}
