package fr.oraisons.brigitte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SuiviTest {
    private val debut = LocalDate.of(2026, 1, 15)
    private fun jours(n: Int, d: LocalDate = debut) = (0 until n).map { d.plusDays(it.toLong()) }.toSet()

    @Test fun durees() {
        fun b(d: LocalDate, v: Variante) = bilan(Parcours(d), v, d)
        assertEquals(LocalDate.of(2027, 1, 14), b(debut, Variante.UN_AN).dernierJour)
        assertEquals(LocalDate.of(2038, 1, 14), b(debut, Variante.DOUZE_ANS).dernierJour)
        assertEquals(365, b(debut, Variante.UN_AN).joursRestants)
        assertEquals(4383, b(debut, Variante.DOUZE_ANS).joursRestants)
        // Toujours 365 jours, même avec un 29 février.
        assertEquals(365, b(LocalDate.of(2028, 1, 1), Variante.UN_AN).totalJours)
        assertEquals("1 an", b(debut, Variante.UN_AN).restant.enFrancais())
    }

    @Test fun unJourManqueRepousseLaFinPuisSeCorrige() {
        val jour = debut.plusDays(9)
        val trou = debut.plusDays(4)
        val complet = bilan(Parcours(debut, jours(10)), Variante.UN_AN, jour)
        val p = Parcours(debut, jours(10) - trou)
        val troue = bilan(p, Variante.UN_AN, jour)
        assertEquals(LocalDate.of(2027, 1, 14), complet.dernierJour)
        assertEquals(LocalDate.of(2027, 1, 15), troue.dernierJour)
        assertEquals(355, complet.joursRestants)
        assertEquals(356, troue.joursRestants)
        assertEquals(1, troue.joursManques)
        assertTrue(manque(p, troue, trou, jour))
        assertFalse(manque(p, troue, debut, jour))
        assertTrue(peutCocher(p, Variante.UN_AN, trou, jour))
        assertEquals(complet, bilan(p.copy(jours = p.jours + trou), Variante.UN_AN, jour))
    }

    @Test fun aujourdhuiNonCocheNEstPasManque() {
        val p = Parcours(debut, jours(3))
        val b = bilan(p, Variante.UN_AN, debut.plusDays(3))
        assertEquals(0, b.joursManques)
        assertEquals(362, b.joursRestants)
        assertFalse(manque(p, b, debut.plusDays(3), debut.plusDays(3)))
        assertFalse(manque(p, b, debut.minusDays(1), debut.plusDays(3)))
    }

    @Test fun finDuParcours() {
        val dernier = debut.plusDays(364)
        assertTrue(bilan(Parcours(debut, jours(365)), Variante.UN_AN, dernier).termine)
        // Un jour manqué : le parcours continue le lendemain et s'achève alors.
        val troue = Parcours(debut, jours(365) - debut)
        assertFalse(bilan(troue, Variante.UN_AN, dernier).termine)
        assertTrue(peutCocher(troue, Variante.UN_AN, dernier.plusDays(1), dernier.plusDays(1)))
        val fini = troue.copy(jours = troue.jours + dernier.plusDays(1))
        val plusTard = LocalDate.of(2028, 5, 1)
        val b = bilan(fini, Variante.UN_AN, plusTard)
        assertTrue(b.termine)
        assertEquals(dernier.plusDays(1), b.dernierJour)
        assertEquals(1, b.joursManques)
        // Après la fin, aucun jour n'est manquant ni à cocher, mais on peut encore décocher.
        assertFalse(manque(fini, b, dernier.plusDays(5), plusTard))
        assertFalse(peutCocher(fini, Variante.UN_AN, dernier.plusDays(5), plusTard))
        assertTrue(peutCocher(fini, Variante.UN_AN, dernier, plusTard))
    }

    @Test fun joursCochables() {
        val p = Parcours(debut)
        assertFalse(peutCocher(p, Variante.UN_AN, debut.minusDays(1), debut))
        assertTrue(peutCocher(p, Variante.UN_AN, debut, debut))
        assertFalse(peutCocher(p, Variante.UN_AN, debut.plusDays(1), debut))
    }

    @Test fun periodesJusquALaFinRepoussee() {
        val sans = periodes(Parcours(debut), Variante.UN_AN, debut.plusDays(364))
        assertEquals(12, sans.size)
        val avec = periodes(Parcours(debut), Variante.UN_AN, debut.plusDays(366))
        assertEquals(Triple("Mois 13", LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 17)), avec.last())
    }

    @Test fun dureesEnFrancais() {
        assertEquals("0 jour", Period.ZERO.enFrancais())
        assertEquals("1 an, 2 mois et 1 jour", Period.of(1, 2, 1).enFrancais())
        assertEquals("3 ans et 1 mois", Period.of(3, 1, 0).enFrancais())
        assertEquals("1er mars 2026", LocalDate.of(2026, 3, 1).enFrancais())
        assertEquals("11 mars 2026", LocalDate.of(2026, 3, 11).enFrancais())
    }

    @Test fun rappel() {
        val midi = LocalDateTime.of(2026, 3, 1, 12, 0)
        assertEquals(LocalDateTime.of(2026, 3, 1, 20, 30), Rappel.prochain(1230, midi))
        assertEquals(LocalDateTime.of(2026, 3, 2, 12, 0), Rappel.prochain(720, midi))
    }

    @Test fun suiviConserveEtSauvegardeRelue() {
        val c = RuntimeEnvironment.getApplication()
        val d = Depot(c)
        d.commencer(Variante.DOUZE_ANS, debut, true, debut.plusDays(5))
        d.basculer(debut.plusDays(2), debut.plusDays(5))
        d.basculer(debut.plusDays(6), debut.plusDays(5)) // futur : ignoré
        d.commencer(Variante.UN_AN, debut.plusDays(5), false, debut.plusDays(5))
        d.modifier { it.copy(rappel = 480, voix = Voix.BENOIT, feminin = false) }
        assertEquals(jours(5) - debut.plusDays(2), d.etat.parcours.getValue(Variante.DOUZE_ANS).jours)
        assertEquals(d.etat, Depot(c).etat)
        assertEquals(d.etat, Etat.depuisJson(d.etat.versJson()))
    }

    @Test fun fichierIllisibleMisDeCote() {
        val c = RuntimeEnvironment.getApplication()
        File(c.filesDir, "suivi.json").writeText("{abîmé")
        assertEquals(Etat(), Depot(c).etat)
        assertTrue(c.filesDir.list()!!.any { it.startsWith("suivi-illisible") })
    }

    @Test fun textesEtAudioComplets() {
        val c = RuntimeEnvironment.getApplication()
        val prieres = Prieres(c)
        for (feminin in listOf(true, false)) {
            val an = prieres.etapes(Variante.UN_AN, feminin)
            val douze = prieres.etapes(Variante.DOUZE_ANS, feminin)
            for ((l, n) in listOf(an to 15, douze to 7)) {
                assertEquals(n, l.count { it.cle == "pater" })
                assertEquals(n, l.count { it.cle == "ave" })
            }
            assertEquals(16, an.count { !it.commune })
            assertEquals(listOf("o15", "fin"), an.takeLast(2).map { it.cle })
            assertEquals("Prière finale", an.last().titre)
            assertTrue(an.last().paragraphes.single().startsWith("Par cette amère Passion"))
            assertFalse(an[44].paragraphes.any { "Par cette amère Passion" in it })
            assertEquals(8, douze.count { !it.commune })
            assertFalse((an + douze).any { e -> e.paragraphes.any { '{' in it || '|' in it } })
            for (v in Voix.entries) for (e in an + douze)
                c.assets.openFd(fichierAudio(v, e.cle, feminin)).use { assertTrue(it.length > 5000) }
        }
    }

    @Test fun prieresAuVouvoiement() {
        val pater = Prieres(RuntimeEnvironment.getApplication()).etapes(Variante.UN_AN, true).first { it.cle == "pater" }
        assertTrue(pater.paragraphes[0].startsWith("Notre Père, qui êtes aux cieux"))
        assertTrue(pater.paragraphes[1].startsWith("Donnez-nous aujourd’hui notre pain de chaque jour"))
    }

    @Test fun marquePageParVarianteEtConserve() {
        val c = RuntimeEnvironment.getApplication()
        val d = Depot(c)
        d.commencer(Variante.UN_AN, debut, false, debut)
        d.modifier { it.marquer(17) }
        d.commencer(Variante.DOUZE_ANS, debut, false, debut)
        d.modifier { it.marquer(4) }
        assertEquals(mapOf(Variante.UN_AN to 17, Variante.DOUZE_ANS to 4), Depot(c).etat.marquePages)
        d.modifier { it.marquer(null) }
        assertEquals(mapOf(Variante.UN_AN to 17), Depot(c).etat.marquePages)
    }

    @Test fun sauvegardeDeLaVersion1Relue() {
        val e = Etat.depuisJson(
            """{"format":1,"variante":"UN_AN","parcours":{"UN_AN":{"debut":"2026-01-15","jours":["2026-01-15"]}},
            "voix":"GILLES","vitesse":1.3,"tailleTexte":20,"feminin":true,"apparence":"SYSTEME"}""",
        )
        assertEquals(setOf(debut), e.parcours.getValue(Variante.UN_AN).jours)
        assertTrue(e.marquePages.isEmpty())
        assertEquals(1.3f, e.vitesse)
    }

    @Test fun vitesseJusquaUnEtDemi() {
        val e = Etat(vitesse = 1.5f)
        assertEquals(1.5f, Etat.depuisJson(e.versJson()).vitesse)
    }

    @Test fun nomsPrecis() {
        val c = RuntimeEnvironment.getApplication()
        val an = Prieres(c).etapes(Variante.UN_AN, true)
        val douze = Prieres(c).etapes(Variante.DOUZE_ANS, true)
        assertEquals("Notre Père (avant « Sixième oraison »)", nomPrecis(an, 15))
        assertEquals("Je vous salue Marie (après « 7. Le côté transpercé »)", nomPrecis(douze, 21))
        assertEquals("Première oraison", nomPrecis(an, 2))
        assertEquals(46, an.indices.map { nomPrecis(an, it) }.toSet().size)
    }

    @Test fun positionAudioConservee() {
        val c = RuntimeEnvironment.getApplication()
        Reprises(c).noter(Variante.UN_AN, Position(5, 12_345, "CECILE"))
        assertEquals(Position(5, 12_345, "CECILE"), Reprises(c).lire(Variante.UN_AN))
        assertEquals(null, Reprises(c).lire(Variante.DOUZE_ANS))
        Reprises(c).oublier(Variante.UN_AN)
        assertEquals(null, Reprises(c).lire(Variante.UN_AN))
    }
}
