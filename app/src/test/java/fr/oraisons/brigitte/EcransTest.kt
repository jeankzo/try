package fr.oraisons.brigitte

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w393dp-h851dp-xhdpi")
class EcransTest {
    @get:Rule val regle = createAndroidComposeRule<ComponentActivity>()
    private val c get() = RuntimeEnvironment.getApplication()
    private val jour = LocalDate.of(2026, 12, 26)

    private fun capture(nom: String) {
        val f = File("build/captures/$nom.png").apply { parentFile!!.mkdirs() }
        regle.waitForIdle()
        val vue = regle.activity.window.decorView
        val image = Bitmap.createBitmap(vue.width, vue.height, Bitmap.Config.ARGB_8888)
        regle.runOnUiThread { vue.draw(Canvas(image)) }
        f.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun lancer(d: Depot, sombre: Boolean = false) =
        regle.setContent { Theme(sombre) { Application(d, Lecteur(c), jour) } }

    @Test fun parcoursComplet() {
        val d = Depot(c)
        lancer(d)
        regle.onNodeWithText("Commencer").performScrollTo().assertIsNotEnabled()
        regle.onNodeWithText("Les 15 oraisons, chaque jour pendant 1\u00a0an").performScrollTo().performClick()
        capture("1-depart")
        regle.onNodeWithText("Commencer").performScrollTo().performClick()
        assertEquals(Variante.UN_AN, d.etat.variante)
        regle.onNode(hasScrollToIndexAction()).performScrollToIndex(46)
        regle.onNodeWithText("J’ai prié aujourd’hui").performClick()
        assertTrue(jour in d.etat.parcours.getValue(Variante.UN_AN).jours)
        regle.onNodeWithText("Calendrier").performClick()
        regle.onNodeWithContentDescription("26 décembre 2026").assertIsOn().performClick().assertIsOff()
        regle.onNodeWithContentDescription("27 décembre 2026").assertIsNotEnabled()
        assertTrue(d.etat.parcours.getValue(Variante.UN_AN).jours.isEmpty())
    }

    private fun entame(v: Variante, debut: LocalDate) = Depot(c).apply {
        commencer(v, debut, true, jour)
        basculer(LocalDate.of(2026, 12, 8), jour)
        basculer(LocalDate.of(2026, 12, 17), jour)
    }

    @Test fun ecransUnAn() {
        lancer(entame(Variante.UN_AN, LocalDate.of(2026, 9, 3)))
        regle.onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        capture("2-priere")
        regle.onNodeWithText("Calendrier").performClick(); capture("3-calendrier")
        regle.onNodeWithContentDescription("Mois précédent").performClick()
        regle.onNodeWithText("Novembre 2026").assertExists()
        regle.onNodeWithText("Avancée").performClick(); capture("4-avancee")
        regle.onNodeWithText("4 septembre 2027").assertExists() // 364 jours plus tard, et deux jours manquants
        regle.onNodeWithContentDescription("Options").performClick(); capture("5-options")
        regle.onNodeWithText("Les 7 prières du Précieux Sang (12\u00a0ans)").performScrollTo(); capture("6-options-bas")
    }

    @Test fun jourManquantEnRougePuisCorrige() {
        val d = entame(Variante.UN_AN, LocalDate.of(2026, 9, 3))
        lancer(d)
        regle.onNodeWithText("Calendrier").performClick()
        regle.onNodeWithText("En rouge : 2 jours manquants", substring = true).assertExists()
        regle.onNodeWithContentDescription("17 décembre 2026")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Jour manquant"))
            .assertIsOff().performClick().assertIsOn()
        regle.onNodeWithText("En rouge : 1 jour manquant ", substring = true).assertExists()
        assertTrue(LocalDate.of(2026, 12, 17) in d.etat.parcours.getValue(Variante.UN_AN).jours)
    }

    @Test fun ecransDouzeAnsSombre() {
        lancer(entame(Variante.DOUZE_ANS, LocalDate.of(2023, 5, 14)), sombre = true)
        capture("7-priere-sombre")
        regle.onNodeWithText("Calendrier").performClick(); capture("7b-calendrier-sombre")
        regle.onNodeWithText("Avancée").performClick(); capture("8-avancee-sombre")
        assertEquals(1, regle.onAllNodesWithText("15 mai 2035").fetchSemanticsNodes().size)
    }

    @Test fun marquePageRepriseEtVitesse() {
        val d = entame(Variante.UN_AN, LocalDate.of(2026, 9, 3))
        Reprises(c).noter(Variante.UN_AN, Position(17, 8000, d.etat.voix.name))
        lancer(d)
        regle.onNodeWithText("En pause : Sixième oraison").assertExists()
        regle.onNodeWithContentDescription("Reprendre l’écoute").assertExists()
        regle.onNode(hasScrollToIndexAction()).performScrollToIndex(14)
        regle.onNodeWithContentDescription("Poser le marque-page : Cinquième oraison").performClick()
        assertEquals(14, d.etat.marquePages[Variante.UN_AN])
        capture("9-marque-page")
        regle.onNodeWithText("Effacer").performClick()
        assertTrue(d.etat.marquePages.isEmpty())
        regle.onNodeWithText("Y aller").assertDoesNotExist()
        regle.onNodeWithContentDescription("Vitesse de lecture, x1,0").performClick()
        regle.onNodeWithText("x1,5").performClick()
        assertEquals(1.5f, d.etat.vitesse)
    }
}
