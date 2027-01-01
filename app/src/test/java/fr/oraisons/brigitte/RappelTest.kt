package fr.oraisons.brigitte

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RappelTest {
    private val c get() = RuntimeEnvironment.getApplication() as App
    private val depot get() = c.depot
    private val jour = LocalDate.now()
    private fun affichee(): Notification? =
        shadowOf(c.getSystemService(NotificationManager::class.java)).getNotification(ID_RAPPEL)
    private fun recevoir(action: String) = RappelReceiver().onReceive(c, Intent(action))
    private fun texte() = affichee()!!.extras.getString(Notification.EXTRA_TEXT)

    @Before fun preparer() {
        shadowOf(c).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // Commencé il y a 10 jours, le 4e jour manque.
        depot.commencer(Variante.UN_AN, jour.minusDays(10), true, jour)
        depot.basculer(jour.minusDays(7), jour)
        depot.modifier { it.copy(rappel = 0) }
    }

    @Test fun texteEtPersistance() {
        recevoir(ACTION_RAPPEL)
        val n = affichee()!!
        assertEquals("Oraisons de sainte Brigitte", n.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Plus que 356 jours avant la fin.", texte())
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(n.flags and Notification.FLAG_AUTO_CANCEL == 0)
        // Balayée : elle revient.
        c.getSystemService(NotificationManager::class.java).cancel(ID_RAPPEL)
        recevoir(ACTION_BALAYEE)
        assertNotNull(affichee())
    }

    @Test fun compteSuitLeCalendrierEtDisparaitUneFoisCoche() {
        recevoir(ACTION_RAPPEL)
        depot.basculer(jour.minusDays(7), jour) // oubli corrigé
        Rappel.actualiser(c, depot.etat, jour)
        assertEquals("Plus que 355 jours avant la fin.", texte())
        depot.basculer(jour, jour)
        Rappel.actualiser(c, depot.etat, jour)
        assertNull(affichee())
        recevoir(ACTION_BALAYEE)
        assertNull(affichee())
        // Décoché : le rappel du jour revient.
        depot.basculer(jour, jour)
        Rappel.actualiser(c, depot.etat, jour)
        assertNotNull(affichee())
    }

    @Test fun resteLeLendemainTantQueRienNEstCoche() {
        Rappel.sonner(c, depot.etat, jour.minusDays(1).also { depot.basculer(it, jour) })
        Rappel.actualiser(c, depot.etat, jour)
        assertEquals("Plus que 357 jours avant la fin.", texte())
        depot.basculer(jour.minusDays(1), jour)
        Rappel.actualiser(c, depot.etat, jour)
        assertNull(affichee())
    }

    @Test fun rienAvantLHeureNiSansRappel() {
        Rappel.actualiser(c, depot.etat, jour)
        assertNull(affichee())
        recevoir(Intent.ACTION_BOOT_COMPLETED) // rallumé après l'heure
        assertNotNull(affichee())
        depot.modifier { it.copy(rappel = null) }
        Rappel.actualiser(c, depot.etat, jour)
        assertNull(affichee())
    }

    @Test fun singulier() {
        depot.commencer(Variante.UN_AN, jour.minusDays(364), true, jour)
        assertEquals("Plus que 1 jour avant la fin.", texteRappel(bilan(depot.etat.parcours.getValue(Variante.UN_AN), Variante.UN_AN, jour)))
    }
}
