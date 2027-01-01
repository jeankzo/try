# Oraisons de sainte Brigitte

Application Android en français pour accompagner la prière quotidienne :

- **Les 15 oraisons**, chaque jour pendant 1 an ;
- **Les 7 prières du Précieux Sang**, chaque jour pendant 12 ans.

Trois onglets : le texte (à lire ou à écouter), le calendrier à cocher et l'avancée.
Un jour passé non coché apparaît en rouge et repousse la fin d'un jour ; on peut le cocher après coup.
Le rappel quotidien reste affiché jusqu'à ce que le jour soit coché.
Tout reste sur le téléphone : ni compte, ni Internet, ni publicité.

## Construire

JDK 17 ou plus, SDK Android 35, Gradle 8.14 :

    gradle :app:testDebugUnitTest     # tests ; captures d'écran dans app/build/captures
    gradle :app:assembleRelease       # APK dans app/build/outputs/apk/release

La clé de signature est attendue dans `signature/` (`oraisons.jks` et `signature.properties`,
avec une ligne `motDePasse=...`). Ce dossier n'est pas publié. Sans lui, l'APK est signé avec
une clé de développement et ne peut pas mettre à jour une version déjà installée.

## Modifier les prières ou les voix

Les textes sont dans `app/src/main/assets/prieres.json` ; `{masculin|féminin}` marque un accord.
Après une modification, régénérer l'audio avec `outils/generer_audio.py` (mode d'emploi dans le fichier).

## Sources

- Textes : version française courante de ces prières traditionnelles, relevée sur
  [etoilenotredame.org](https://www.etoilenotredame.org/pdf/revelations-de-sainte-brigitte),
  avec corrections de coquilles, de ponctuation et de majuscules. Date d'édition non indiquée par la source.
- Voix de synthèse : [Kyutai TTS 1.6B](https://huggingface.co/kyutai/tts-1.6b-en_fr) (CC BY 4.0), d'après des lecteurs
  français du corpus [CML-TTS](https://openslr.org/146/), issu de LibriVox (CC BY 4.0). Les prénoms sont fictifs.
