# Word Piiix

Jeu Android de mots croisés en images, en français : chaque mot a une image pour indice.

- 320 niveaux en 16 chapitres, avec un boss tous les 10 niveaux
- 880 mots différents, du quotidien aux mots rares (à partir du niveau 15)
- Aides payées en pièces (lettre, mot, tri), étoiles, cadeau quotidien
- Hors ligne, sans publicité ni permission ; Android 9 ou plus récent

## Compiler

Ouvrir le dossier dans Android Studio, ou avec un JDK 11 :

    ./gradlew assembleDebug

L'APK est créé dans `app/build/outputs/apk/debug/`.

## Modifier les niveaux

Un mot par ligne (`image MOT`, sans accents) dans `tools/words.txt` (courants) ou `tools/words_rares.txt` (rares), puis :

    python tools/generate_levels.py
    python tools/check_levels.py
