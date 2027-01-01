package fr.oraisons.brigitte

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

const val CANAL_RAPPEL = "rappel"
const val ID_RAPPEL = 1
const val ACTION_RAPPEL = "fr.oraisons.brigitte.RAPPEL"
/** Notification balayée : Android 14 et plus le permet même si elle est permanente. */
const val ACTION_BALAYEE = "fr.oraisons.brigitte.BALAYEE"

fun texteRappel(b: Bilan) = "Plus que ${pluriel(b.joursRestants, "jour")} avant la fin."

object Rappel {
    fun prochain(minutes: Int, maintenant: LocalDateTime): LocalDateTime {
        val jour = maintenant.toLocalDate().atTime(minutes / 60, minutes % 60)
        return if (jour > maintenant) jour else jour.plusDays(1)
    }

    fun programmer(c: Context, minutes: Int?) {
        val alarmes = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 0, Intent(c, RappelReceiver::class.java).setAction(ACTION_RAPPEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (minutes == null) { alarmes.cancel(pi); return }
        val quand = prochain(minutes, LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, pi)
    }

    /** Jour dont le rappel a sonné et n'est pas encore réglé. */
    private fun memoire(c: Context) = c.getSharedPreferences("rappel", Context.MODE_PRIVATE)

    fun sonner(c: Context, etat: Etat, jour: LocalDate) {
        memoire(c).edit().putLong("jour", jour.toEpochDay()).apply()
        actualiser(c, etat, jour, silencieux = false)
    }

    /**
     * Met la notification en accord avec le calendrier. Une fois sonné, le rappel reste affiché
     * jusqu'à ce que son jour soit coché, ou un jour suivant (la prière a repris).
     */
    fun actualiser(c: Context, etat: Etat, aujourdhui: LocalDate = LocalDate.now(), silencieux: Boolean = true) {
        val notifications = c.getSystemService(NotificationManager::class.java)
        val sonne = memoire(c).getLong("jour", -1).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay) ?: return
        val v = etat.variante ?: return
        val p = etat.parcours.getValue(v)
        val bilan = bilan(p, v, aujourdhui)
        if (etat.rappel == null || bilan.termine || p.jours.any { it >= sonne && it <= aujourdhui }) {
            notifications.cancel(ID_RAPPEL)
            // Un jour décoché par erreur puis recoché ne doit pas perdre son rappel : il est oublié le lendemain seulement.
            if (sonne < aujourdhui || etat.rappel == null) memoire(c).edit().remove("jour").apply()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val ouvrir = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val balayee = PendingIntent.getBroadcast(
            c, 2, Intent(c, RappelReceiver::class.java).setAction(ACTION_BALAYEE), PendingIntent.FLAG_IMMUTABLE,
        )
        notifications.notify(
            ID_RAPPEL,
            NotificationCompat.Builder(c, CANAL_RAPPEL)
                .setSmallIcon(R.drawable.ic_croix)
                .setContentTitle("Oraisons de sainte Brigitte")
                .setContentText(texteRappel(bilan))
                .setContentIntent(ouvrir).setDeleteIntent(balayee)
                .setOngoing(true).setAutoCancel(false).setSilent(silencieux)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).build(),
        )
    }

    fun creerCanal(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CANAL_RAPPEL, "Rappel de la prière", NotificationManager.IMPORTANCE_DEFAULT),
    )
}

class RappelReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val etat = (c.applicationContext as App).depot.etat
        if (intent.action != ACTION_BALAYEE) Rappel.programmer(c, etat.rappel)
        val maintenant = LocalDateTime.now()
        val jour = maintenant.toLocalDate()
        // Téléphone rallumé après l'heure du rappel : il n'a pas pu sonner, on le fait maintenant.
        val rate = intent.action == Intent.ACTION_BOOT_COMPLETED && etat.rappel != null &&
            maintenant >= jour.atStartOfDay().plusMinutes(etat.rappel.toLong())
        if (etat.rappel != null && (intent.action == ACTION_RAPPEL || rate)) Rappel.sonner(c, etat, jour)
        else Rappel.actualiser(c, etat, jour)
    }
}
