# Word Piiix

Duel de mots croisés en images, en français, au tour par tour contre une IA.

- Chacun a 5 lettres et 20 secondes par tour, à poser n'importe où dans la grille
- 1 point par lettre juste, 1 point perdu par lettre mal placée, 1 point par lettre d'un mot terminé, 5 points de plus pour 5 lettres justes
- 320 niveaux en 16 chapitres, IA de plus en plus forte (au moins 2 ou 3 lettres par tour), boss tous les 10 niveaux
- Mots du quotidien, puis mots rares à partir du niveau 15
- Hors ligne, sans publicité ni permission ; Android 9 ou plus récent

## Compiler

Ouvrir le dossier dans Android Studio, ou avec un JDK 11 :

    ./gradlew assembleDebug

L'APK est créé dans `app/build/outputs/apk/debug/`.

## Modifier les niveaux

Un mot par ligne (`image MOT`, sans accents) dans `tools/words.txt` (courants) ou `tools/words_rares.txt` (rares), puis :

    python tools/generate_levels.py
    python tools/check_levels.py

Les règles sont dans `Match.java`, sans dépendance Android. `tools/SimulateMatches.java` joue 50 duels par niveau pour les vérifier :

    javac -encoding UTF-8 -d build/sim app/src/main/java/com/boooing/wordpiiix/Match.java tools/SimulateMatches.java
    java -cp build/sim com.boooing.wordpiiix.SimulateMatches app/src/main/assets/levels.json
