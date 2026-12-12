# Prix AR (Android)

Application Android qui filme l'environnement en temps réel et affiche, en
réalité augmentée, une estimation du prix des objets visibles.

Développement par étapes :

1. **Squelette** : permission caméra et aperçu caméra plein écran (fait).
2. **Analyse par Claude** : capture régulière d'images, envoi à l'API Claude,
   réponse JSON (objet, prix estimé, position).
3. **Surcouche AR** : étiquettes de prix placées sur les objets.
4. **Finitions** : réglage de la clé API, gestion des erreurs, limitation des coûts.

## Stack

Kotlin, Jetpack Compose (Material 3), CameraX. `minSdk` 26, `targetSdk` 35.

## Compiler et lancer

Ouvrir le dossier `android/` dans Android Studio, puis lancer la configuration
`app` sur un téléphone réel (l'émulateur n'a pas de vraie caméra).

En ligne de commande, avec le SDK Android installé :

```bash
cd android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```
