# Rapport de modifications

## Application Android « Prix AR », étape 2 : analyse des images par Claude

### Résumé
- Nouveau module Kotlin pur `android/core` (sans dépendance Android), qui dépend du SDK Java officiel d'Anthropic (`com.anthropic:anthropic-java` 3.16.0).
- `ClaudePriceAnalyzer` envoie une image JPEG à l'API Claude et reçoit une réponse JSON au format imposé (sortie structurée) : nom de l'objet, fourchette de prix neuf en France en euros, rectangle en pixels.
  - Modèle par défaut `claude-opus-5-5`, effort `low` pour limiter la latence ; `claude-haiku-5-5` proposé comme option rapide et économique.
  - Repli serveur activé sur Opus (`fallbacks: "default"`) : si Claude refuse une image, l'API relance la requête sur un autre modèle.
  - Les erreurs du SDK sont traduites en `AnalysisException` avec une catégorie (clé refusée, quota, réseau, refus, autre).
- `DemoPriceAnalyzer` renvoie de faux objets sans réseau ni clé, pour tester l'application gratuitement.
- `ImageSizing` calcule la taille à laquelle Claude traite une image, pour envoyer des images que l'API ne redimensionne pas : les coordonnées renvoyées correspondent alors exactement à l'image envoyée.
- `PriceResponse.toDetectedObjects` nettoie la réponse : rectangles ramenés dans l'image, prix négatifs ou inversés corrigés, entrées vides écartées.
- 11 tests unitaires (taille d'image, format des prix, nettoyage, désérialisation JSON, construction de la requête).

### Objectif
Isoler la reconnaissance des objets et l'estimation des prix dans un module testable sans téléphone, indépendant de l'interface.

### Pourquoi une clé API et pas l'abonnement Claude
Un abonnement Claude (Pro, Max) ne donne pas accès à l'API pour une application tierce. L'application utilise donc une clé API, facturée à l'usage. Le mode démo permet de tout tester sans clé.

---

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
