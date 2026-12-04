# Music MP3

Application Android Kotlin pour télécharger un fichier audio depuis un **lien direct** (ou un partage), l’ajouter automatiquement à la playlist avec titre, artiste et pochette, puis le lire hors ligne.

## Fonctionnalités

- Coller un lien audio (`.mp3`, `.m4a`, `.ogg`, `.flac`, `.wav`…)
- Recevoir un partage depuis WhatsApp, Chrome, Fichiers, etc.
- Extraction des métadonnées (titre, artiste, pochette ID3)
- Playlist locale (Room)
- Lecteur avec notification Media3 / ExoPlayer

## Limites importantes

Les plateformes de streaming **protégées** (YouTube, Spotify, Deezer, Apple Music, SoundCloud…) ne sont **pas** supportées : l’app télécharge uniquement des **fichiers audio directs** que vous avez le droit d’utiliser.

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
