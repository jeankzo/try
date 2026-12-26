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
        assertEquals(LocalDate.of(2027, 1, 14), dernierJour(debut, Variante.UN_AN))
        assertEquals(LocalDate.of(2038, 1, 14), dernierJour(debut, Variante.DOUZE_ANS))
        assertEquals(365, bilan(Parcours(debut), Variante.UN_AN, debut).totalJours)
        assertEquals(4383, bilan(Parcours(debut), Variante.DOUZE_ANS, debut).totalJours)
        // Une année qui contient un 29 février.
        assertEquals(366, bilan(Parcours(LocalDate.of(2028, 1, 1)), Variante.UN_AN, LocalDate.of(2028, 1, 1)).totalJours)
    }

    @Test fun unJourManqueNeRepoussePasLaFin() {
        val jour = debut.plusDays(9)
        val complet = bilan(Parcours(debut, jours(10)), Variante.UN_AN, jour)
        val troue = bilan(Parcours(debut, jours(10) - debut.plusDays(4)), Variante.UN_AN, jour)
        assertEquals(complet.dernierJour, troue.dernierJour)
        assertEquals(complet.joursRestants, troue.joursRestants)
        assertEquals(0, complet.joursManques)
        assertEquals(1, troue.joursManques)
        assertEquals(9, troue.joursPries)
    }

    @Test fun aujourdhuiNonCocheNEstPasManque() {
        val b = bilan(Parcours(debut, jours(3)), Variante.UN_AN, debut.plusDays(3))
        assertEquals(0, b.joursManques)
        assertEquals(3, b.joursEcoules)
        assertEquals(362, b.joursRestants)
    }

    @Test fun finDuParcours() {
        val p = Parcours(debut, jours(365))
        assertTrue(bilan(p, Variante.UN_AN, dernierJour(debut, Variante.UN_AN)).termine)
        val apres = bilan(p.copy(jours = jours(364)), Variante.UN_AN, LocalDate.of(2028, 5, 1))
        assertTrue(apres.termine)
        assertEquals(1, apres.joursManques)
        assertEquals(0, apres.joursRestants)
        assertFalse(bilan(Parcours(debut, jours(364)), Variante.UN_AN, dernierJour(debut, Variante.UN_AN)).termine)
    }

    @Test fun joursCochables() {
        val p = Parcours(debut)
        assertFalse(peutCocher(p, Variante.UN_AN, debut.minusDays(1), debut))
        assertTrue(peutCocher(p, Variante.UN_AN, debut, debut))
        assertFalse(peutCocher(p, Variante.UN_AN, debut.plusDays(1), debut))
        assertFalse(peutCocher(p, Variante.UN_AN, debut.plusYears(1), debut.plusYears(2)))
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
        d.modifier { it.copy(rappel = 480, voix = Voix.PIERRE, feminin = false) }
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
            assertEquals(15, an.count { !it.commune })
            assertEquals(8, douze.count { !it.commune })
            assertFalse((an + douze).any { e -> e.paragraphes.any { '{' in it || '|' in it } })
            for (v in Voix.entries) for (e in an + douze)
                c.assets.openFd(fichierAudio(v, e.cle, feminin)).use { assertTrue(it.length > 5000) }
        }
    }
}
