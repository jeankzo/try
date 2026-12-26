# Oraisons de sainte Brigitte

Application Android en français pour accompagner la prière quotidienne :

- **Les 15 oraisons**, chaque jour pendant 1 an ;
- **Les 7 prières du Précieux Sang**, chaque jour pendant 12 ans.

Trois onglets : le texte (à lire ou à écouter), le calendrier à cocher et l'avancée.
Un jour non coché est compté comme manquant ; il ne repousse pas la fin et ne remet rien à zéro.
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
- Voix : [Piper](https://huggingface.co/rhasspy/piper-voices). Claire : corpus SIWIS (CC BY 4.0).
  Anne et Jean : corpus UPMC (CC BY-SA 4.0). Paul : corpus CSS10 (CC0).
