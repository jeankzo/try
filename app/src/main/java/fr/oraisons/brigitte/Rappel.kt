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
private const val ACTION = "fr.oraisons.brigitte.RAPPEL"

object Rappel {
    fun prochain(minutes: Int, maintenant: LocalDateTime): LocalDateTime {
        val jour = maintenant.toLocalDate().atTime(minutes / 60, minutes % 60)
        return if (jour > maintenant) jour else jour.plusDays(1)
    }

    fun programmer(c: Context, minutes: Int?) {
        val alarmes = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 0, Intent(c, RappelReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (minutes == null) { alarmes.cancel(pi); return }
        val quand = prochain(minutes, LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, pi)
    }

    fun creerCanal(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CANAL_RAPPEL, "Rappel de la prière", NotificationManager.IMPORTANCE_DEFAULT),
    )
}

class RappelReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val etat = (c.applicationContext as App).depot.etat
        Rappel.programmer(c, etat.rappel)
        if (intent.action != ACTION || etat.rappel == null) return

        val v = etat.variante ?: return
        val p = etat.parcours.getValue(v)
        val jour = LocalDate.now()
        if (jour in p.jours || !peutCocher(p, v, jour, jour)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return

        val ouvrir = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(NotificationManager::class.java).notify(
            1,
            NotificationCompat.Builder(c, CANAL_RAPPEL)
                .setSmallIcon(R.drawable.ic_croix)
                .setContentTitle("Le temps de la prière")
                .setContentText("Vos oraisons du jour vous attendent.")
                .setContentIntent(ouvrir).setAutoCancel(true).build(),
        )
    }
}
