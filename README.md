# Music MP3

Application Android Kotlin pour télécharger un fichier audio depuis un **lien YouTube** ou un **lien direct**, l’ajouter automatiquement à la playlist avec titre, artiste et pochette, puis le lire hors ligne.

## Fonctionnalités

- Coller un lien **YouTube** (`youtube.com`, `youtu.be`, `music.youtube.com`)
- Coller un lien audio direct (`.mp3`, `.m4a`, `.ogg`, `.flac`, `.wav`…)
- Recevoir un partage depuis WhatsApp, Chrome, YouTube, Fichiers, etc.
- Extraction des métadonnées (titre, artiste, pochette / miniature)
- Playlist locale (Room)
- Lecteur avec notification Media3 / ExoPlayer

## Limites

Spotify, Deezer, Apple Music, SoundCloud, etc. ne sont **pas** supportés. YouTube est géré via [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (flux audio uniquement).

## Ouvrir le projet

1. Ouvrir le dossier dans **Android Studio**
2. Laisser Gradle synchroniser
3. Lancer sur un émulateur ou un téléphone (`Run`)

## Build en ligne de commande

Le projet attend un **JDK 17** (voir `org.gradle.java.home` dans `gradle.properties`).

```bash
./gradlew :app:assembleDebug
```

L’APK sera dans `app/build/outputs/apk/debug/`.
