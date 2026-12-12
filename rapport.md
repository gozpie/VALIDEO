# Rapport de modifications

## Application Android « Prix AR », étape 1 : squelette

### Résumé
- Création d'un projet Android dans le dossier `android/` (Kotlin, Jetpack Compose, CameraX).
- Wrapper Gradle 8.11.1, catalogue de versions `gradle/libs.versions.toml` (AGP 8.7.3, Kotlin 2.0.21).
- `MainActivity` affiche l'écran `CameraScreen`.
- `CameraScreen` demande la permission caméra au lancement et propose un bouton si elle est refusée.
- `CameraPreview` affiche l'aperçu de la caméra arrière en plein écran, lié au cycle de vie de l'écran.
- `android/README.md` décrit le projet, les étapes prévues et la façon de compiler.

### Objectif
Poser une base saine et minimale de l'application qui filmera l'environnement et affichera
en réalité augmentée le prix estimé des objets. Les étapes suivantes ajouteront l'analyse
des images par Claude, puis la surcouche AR.

### Limites
Le projet n'a pas pu être compilé dans l'environnement de développement (le SDK Android
n'y est pas téléchargeable). Il doit être testé dans Android Studio ou sur une machine
disposant du SDK.

---

## Historique précédent
- Mise à jour du `README.md` avec une description détaillée du projet, des fonctionnalités principales, des endpoints et du flux d’utilisation.
- Objectif : clarifier le périmètre fonctionnel de VALIDEO et faciliter la prise en main.
