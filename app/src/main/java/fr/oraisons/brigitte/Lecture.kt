package fr.oraisons.brigitte

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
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

/** Garde la lecture active écran éteint, avec les commandes dans la notification. */
class LectureService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val lecteur = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        session = MediaSession.Builder(this, lecteur)
            .setSessionActivity(PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
    }

    override fun onGetSession(info: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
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

    fun lireDepuis(indice: Int, etapes: List<Etape>, e: Etat) {
        val c = controle ?: return
        if (liste == nomListe(e) && c.mediaItemCount == etapes.size) {
            c.seekToDefaultPosition(indice)
        } else {
            c.setMediaItems(etapes.mapIndexed { i, x -> item("${nomListe(e)}#$i", x.titre, fichierAudio(e.voix, x.cle, e.feminin)) }, indice, C.TIME_UNSET)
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
            else -> lireDepuis(etape.coerceAtLeast(0), etapes, e)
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
