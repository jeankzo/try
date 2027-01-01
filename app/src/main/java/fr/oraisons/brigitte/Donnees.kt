package fr.oraisons.brigitte

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

enum class Voix(val id: String, val nom: String, val description: String) {
    CECILE("cecile", "Cécile", "Voix féminine claire"),
    HELENE("helene", "Hélène", "Voix féminine plus grave"),
    ETIENNE("etienne", "Étienne", "Voix masculine"),
    BENOIT("benoit", "Benoît", "Voix masculine grave et lente"),
}

enum class Apparence(val nom: String) { SYSTEME("Comme le téléphone"), CLAIR("Clair"), SOMBRE("Sombre") }

data class Etat(
    val variante: Variante? = null,
    val parcours: Map<Variante, Parcours> = emptyMap(),
    val voix: Voix = Voix.CECILE,
    val vitesse: Float = 1f,
    val tailleTexte: Int = 20,
    val feminin: Boolean = true,
    val apparence: Apparence = Apparence.SYSTEME,
    /** Minutes depuis minuit, ou null si aucun rappel. */
    val rappel: Int? = null,
    /** Marque-page : numéro de l'étape où la personne s'est arrêtée, pour chaque variante. */
    val marquePages: Map<Variante, Int> = emptyMap(),
) {
    fun versJson(): String = JSONObject().apply {
        put("format", 1)
        put("variante", variante?.name)
        put("parcours", JSONObject().apply {
            parcours.forEach { (v, p) ->
                put(v.name, JSONObject().put("debut", p.debut.toString())
                    .put("jours", JSONArray(p.jours.sorted().map { it.toString() })))
            }
        })
        put("voix", voix.name); put("vitesse", vitesse.toDouble()); put("tailleTexte", tailleTexte)
        put("feminin", feminin); put("apparence", apparence.name); put("rappel", rappel)
        put("marquePages", JSONObject().apply { marquePages.forEach { (v, i) -> put(v.name, i) } })
    }.toString(1)

    companion object {
        /** Lève une exception si le texte n'est pas une sauvegarde valide. */
        fun depuisJson(texte: String): Etat {
            val o = JSONObject(texte)
            require(o.getInt("format") == 1)
            val ps = o.getJSONObject("parcours")
            val parcours = ps.keys().asSequence().associate { k ->
                val p = ps.getJSONObject(k)
                val j = p.getJSONArray("jours")
                Variante.valueOf(k) to Parcours(
                    LocalDate.parse(p.getString("debut")),
                    (0 until j.length()).map { LocalDate.parse(j.getString(it)) }.toSet(),
                )
            }
            val variante = o.optString("variante").takeIf { it.isNotEmpty() }?.let(Variante::valueOf)
            require(variante == null || variante in parcours)
            return Etat(
                variante, parcours,
                Voix.entries.find { it.name == o.optString("voix") } ?: Voix.CECILE,
                o.optDouble("vitesse", 1.0).toFloat().coerceIn(VITESSE_MIN, VITESSE_MAX),
                o.optInt("tailleTexte", 20).coerceIn(16, 34),
                o.optBoolean("feminin", true),
                Apparence.entries.find { it.name == o.optString("apparence") } ?: Apparence.SYSTEME,
                if (o.has("rappel")) o.getInt("rappel").coerceIn(0, 1439) else null,
                // Absent des sauvegardes de la version 1.0.
                o.optJSONObject("marquePages")?.let { m ->
                    m.keys().asSequence().associate { Variante.valueOf(it) to m.getInt(it) }
                } ?: emptyMap(),
            )
        }
    }
}

/** État de l'application, enregistré dans un fichier privé à chaque changement. */
class Depot(contexte: Context) {
    private val base = File(contexte.filesDir, "suivi.json")
    private val fichier = AtomicFile(base)

    var etat by mutableStateOf(charger())
        private set

    private fun charger(): Etat {
        val texte = try { fichier.readFully().decodeToString() } catch (_: java.io.FileNotFoundException) { return Etat() }
        return try { Etat.depuisJson(texte) } catch (_: Exception) {
            // Ne jamais écraser un suivi illisible : on en garde une copie.
            base.copyTo(File(base.parentFile, "suivi-illisible-${System.currentTimeMillis()}.json"))
            Etat()
        }
    }

    fun modifier(f: (Etat) -> Etat) {
        val nouveau = f(etat)
        if (nouveau == etat) return
        val flux = fichier.startWrite()
        try {
            flux.write(nouveau.versJson().toByteArray())
            fichier.finishWrite(flux)
        } catch (e: java.io.IOException) {
            fichier.failWrite(flux)
            throw e
        }
        etat = nouveau
    }

    fun commencer(v: Variante, debut: LocalDate, dejaPries: Boolean, aujourdhui: LocalDate) = modifier { e ->
        val fin = minOf(aujourdhui, debut.plusDays(totalJours(debut, v).toLong()))
        val jours = if (dejaPries) generateSequence(debut) { it.plusDays(1) }.takeWhile { it < fin }.toSet() else emptySet()
        e.copy(variante = v, parcours = e.parcours + (v to Parcours(debut, jours)), marquePages = e.marquePages - v)
    }

    /** Coche ou décoche un jour. Sans effet hors du parcours ou dans le futur. */
    fun basculer(jour: LocalDate, aujourdhui: LocalDate) = modifier { e ->
        val v = e.variante ?: return@modifier e
        val p = e.parcours.getValue(v)
        if (!peutCocher(p, v, jour, aujourdhui)) return@modifier e
        e.copy(parcours = e.parcours + (v to p.copy(jours = if (jour in p.jours) p.jours - jour else p.jours + jour)))
    }
}

/** Pose le marque-page sur cette étape, ou l'efface (`null`). */
fun Etat.marquer(etape: Int?): Etat {
    val v = variante ?: return this
    return copy(marquePages = if (etape == null) marquePages - v else marquePages + (v to etape))
}

const val VITESSE_MIN = .7f
const val VITESSE_MAX = 1.5f

data class Etape(val cle: String, val titre: String, val paragraphes: List<String>) {
    /** Le Notre Père et le Je vous salue Marie, répétés, sont affichés plus discrètement. */
    val commune get() = cle == "pater" || cle == "ave"
}

/** Nom sans ambiguïté : le Notre Père et le Je vous salue Marie reviennent plusieurs fois. */
fun nomPrecis(etapes: List<Etape>, i: Int): String {
    val e = etapes[i]
    if (!e.commune) return e.titre
    // Avant chaque oraison (1 an), ou après chaque offrande (12 ans).
    val apres = !etapes[0].commune
    val voisine = if (apres) etapes.subList(0, i).last { !it.commune } else etapes.subList(i, etapes.size).first { !it.commune }
    return "${e.titre} (${if (apres) "après" else "avant"} « ${voisine.titre} »)"
}

class Prieres(private val contexte: Context) {
    private val json by lazy {
        JSONObject(contexte.assets.open("prieres.json").bufferedReader().use { it.readText() })
    }

    fun etapes(v: Variante, feminin: Boolean): List<Etape> {
        val suite = json.getJSONObject("parcours").getJSONArray(v.name)
        return (0 until suite.length()).map { i ->
            val cle = suite.getString(i)
            val p = json.getJSONObject("prieres").getJSONObject(cle)
            val t = p.getJSONArray("paragraphes")
            Etape(cle, p.getString("titre"), (0 until t.length()).map { accorder(t.getString(it), feminin) })
        }
    }
}

private val accord = Regex("""\{([^|}]*)\|([^}]*)\}""")
fun accorder(texte: String, feminin: Boolean) = accord.replace(texte) { it.groupValues[if (feminin) 2 else 1] }

/** La 14e oraison est la seule où l'accord s'entend (« mort » / « morte »). */
fun fichierAudio(voix: Voix, cle: String, feminin: Boolean) =
    "audio/${voix.id}/" + (if (cle == "o14") (if (feminin) "o14_f" else "o14_m") else cle) + ".ogg"
