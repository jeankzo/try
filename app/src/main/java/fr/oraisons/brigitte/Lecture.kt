package fr.oraisons.brigitte

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

/** Endroit exact où l'audio s'est arrêté. */
data class Position(val etape: Int, val ms: Long, val voix: String)

/** Conserve cet endroit même si l'application est fermée ou le téléphone redémarré. */
class Reprises(contexte: Context) {
    private val prefs = contexte.getSharedPreferences("reprises", Context.MODE_PRIVATE)

    fun lire(v: Variante): Position? = prefs.getString(v.name, null)?.split(';')?.let {
        Position(it[0].toInt(), it[1].toLong(), it[2])
    }

    fun noter(v: Variante, p: Position) = prefs.edit().putString(v.name, "${p.etape};${p.ms};${p.voix}").apply()
    fun oublier(v: Variante) = prefs.edit().remove(v.name).apply()
}

/** Identifiant d'un morceau : VARIANTE/VOIX/accord#étape. */
private fun lireId(id: String?): Triple<Variante, String, Int>? {
    if (id == null || id.startsWith(EXTRAIT)) return null
    val (variante, voix) = id.split('/')
    return Triple(Variante.valueOf(variante), voix, id.substringAfterLast('#').toInt())
}

/** Garde la lecture active écran éteint, avec les commandes dans la notification. */
class LectureService : MediaSessionService() {
    private var session: MediaSession? = null
    private val horloge = Handler(Looper.getMainLooper())
    private lateinit var reprises: Reprises

    private fun noter(item: MediaItem?, ms: Long) {
        val (v, voix, etape) = lireId(item?.mediaId) ?: return
        reprises.noter(v, Position(etape, ms, voix))
    }

    private val suiviPosition = object : Player.Listener {
        private val chaque5s = object : Runnable {
            override fun run() {
                session?.player?.let { noter(it.currentMediaItem, it.currentPosition) }
                horloge.postDelayed(this, 5000)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            horloge.removeCallbacks(chaque5s)
            val p = session?.player ?: return
            if (isPlaying) horloge.post(chaque5s)
            else if (p.playbackState == Player.STATE_READY) noter(p.currentMediaItem, p.currentPosition)
        }

        override fun onPositionDiscontinuity(ancienne: Player.PositionInfo, nouvelle: Player.PositionInfo, raison: Int) {
            if (raison == Player.DISCONTINUITY_REASON_SEEK || raison == Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
                noter(nouvelle.mediaItem, nouvelle.positionMs)
        }

        override fun onPlaybackStateChanged(etat: Int) {
            // Prière écoutée jusqu'au bout : la prochaine écoute repart du début.
            if (etat == Player.STATE_ENDED) lireId(session?.player?.currentMediaItem?.mediaId)?.let { reprises.oublier(it.first) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val lecteur = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        reprises = Reprises(this)
        lecteur.addListener(suiviPosition)
        session = MediaSession.Builder(this, lecteur)
            .setSessionActivity(PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
    }

    override fun onGetSession(info: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        horloge.removeCallbacksAndMessages(null)
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}

private const val EXTRAIT = "extrait"

/** Pilote la lecture depuis l'écran. */
class Lecteur(private val contexte: Context) {
    private var futur: ListenableFuture<MediaController>? = null
    private var controle: MediaController? = null

    var enLecture by mutableStateOf(false); private set
    /** Indice de l'étape en cours, ou -1. */
    var etape by mutableIntStateOf(-1); private set
    private var liste: String? = null
    private val reprises = Reprises(contexte)

    private val ecouteur = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = actualiser(player)
    }

    private fun actualiser(p: Player) {
        val id = p.currentMediaItem?.mediaId
        liste = id?.substringBeforeLast('#')
        enLecture = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE
        etape = if (id == null || liste == EXTRAIT || p.playbackState == Player.STATE_ENDED) -1 else p.currentMediaItemIndex
    }

    fun connecter() {
        if (futur != null) return
        val f = MediaController.Builder(contexte, SessionToken(contexte, ComponentName(contexte, LectureService::class.java))).buildAsync()
        futur = f
        f.addListener({
            if (futur === f && !f.isCancelled) runCatching { f.get() }.onSuccess {
                controle = it; it.addListener(ecouteur); actualiser(it)
            }
        }, MoreExecutors.directExecutor())
    }

    fun deconnecter() {
        controle?.removeListener(ecouteur)
        controle = null
        futur?.let(MediaController::releaseFuture)
        futur = null
    }

    private fun item(id: String, titre: String, fichier: String) = MediaItem.Builder()
        .setMediaId(id).setUri(Uri.parse("asset:///$fichier"))
        .setMediaMetadata(MediaMetadata.Builder().setTitle(titre).setArtist("Oraisons de sainte Brigitte").build())
        .build()

    private fun nomListe(e: Etat) = "${e.variante}/${e.voix}/${e.feminin}"

    /** Étape où reprendre quand rien n'est chargé, ou null s'il faut partir du début. */
    fun aReprendre(v: Variante): Int? = reprises.lire(v)?.takeIf { it.etape > 0 || it.ms > 0 }?.etape

    fun oublier(v: Variante) = reprises.oublier(v)

    fun lireDepuis(indice: Int, etapes: List<Etape>, e: Etat, ms: Long = 0) {
        val c = controle ?: return
        if (liste == nomListe(e) && c.mediaItemCount == etapes.size) {
            c.seekTo(indice, ms)
        } else {
            c.setMediaItems(etapes.mapIndexed { i, x -> item("${nomListe(e)}#$i", x.titre, fichierAudio(e.voix, x.cle, e.feminin)) }, indice, ms)
        }
        c.setPlaybackSpeed(e.vitesse)
        c.prepare()
        c.play()
    }

    fun lireOuPause(etapes: List<Etape>, e: Etat) {
        val c = controle ?: return
        when {
            enLecture -> c.pause()
            etape >= 0 && liste == nomListe(e) -> { c.setPlaybackSpeed(e.vitesse); c.prepare(); c.play() }
            else -> {
                val p = reprises.lire(e.variante!!)?.takeIf { it.etape in etapes.indices }
                // Une autre voix n'a pas le même rythme : on reprend au début de la même prière.
                lireDepuis(p?.etape ?: 0, etapes, e, if (p?.voix == e.voix.name) p.ms else 0)
            }
        }
    }

    fun extrait(voix: Voix, vitesse: Float) {
        val c = controle ?: return
        c.setMediaItem(item("$EXTRAIT#0", "Extrait de voix", "audio/${voix.id}/ave.ogg"))
        c.setPlaybackSpeed(vitesse)
        c.prepare()
        c.play()
    }

    fun arreter() { controle?.run { stop(); clearMediaItems() } }
    fun vitesse(v: Float) { controle?.setPlaybackSpeed(v) }
}
