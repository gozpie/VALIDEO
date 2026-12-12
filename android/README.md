# Prix AR (Android)

Application Android qui filme l'environnement en temps réel et affiche, en
réalité augmentée, une estimation du prix des objets visibles.

## Fonctionnement

1. La caméra arrière s'affiche en plein écran.
2. Toutes les quelques secondes (2 à 10 s, réglable), l'image la plus récente est
   redressée, réduite (1024 px de grand côté) et compressée en JPEG.
3. L'image est envoyée à l'API Claude, qui renvoie au format JSON imposé la liste
   des objets visibles : nom, fourchette de prix neuf en France, rectangle en pixels.
4. Un cadre et une étiquette (prix et nom) sont dessinés sur chaque objet.

Une seule analyse est en cours à la fois. Les étiquettes restent affichées jusqu'au
résultat suivant : si vous bougez vite, elles suivent avec un temps de retard.

## Modes

- **Mode démo** (activé par défaut) : faux objets et faux prix, sans réseau ni clé.
  Pour tester gratuitement la caméra et l'affichage.
- **Mode réel** : nécessite une **clé API Claude**, créée sur console.anthropic.com.
  L'API est facturée à l'usage, **séparément de l'abonnement Claude** (Pro, Max), qui
  ne peut pas être utilisé par une application tierce. Pensez à fixer un plafond de
  dépenses dans la console. Le bouton Pause et un intervalle plus long limitent le coût.

Deux modèles au choix dans les réglages :
- Claude Opus 5.5 (par défaut) : le plus précis, plus lent ;
- Claude Haiku 5.5 : beaucoup plus rapide et moins cher, un peu moins précis.

## Sécurité de la clé

La clé est saisie dans l'application et stockée dans ses préférences privées, sur le
téléphone uniquement (sauvegarde Android désactivée). Elle n'est envoyée qu'à l'API
Claude. Ce fonctionnement convient pour un usage personnel ou des tests : pour
distribuer l'application à d'autres personnes, il faudra un petit serveur
intermédiaire qui garde la clé, plutôt que de la confier à chaque téléphone.

## Structure

```
android/
├── core/   Module Kotlin pur, testable sans téléphone
│   ├── ClaudePriceAnalyzer   appel à l'API Claude (SDK Java officiel d'Anthropic)
│   ├── DemoPriceAnalyzer     faux résultats du mode démo
│   ├── PriceResponse         format JSON de la réponse et nettoyage
│   ├── ImageSizing           taille d'image acceptée sans redimensionnement par Claude
│   └── DetectedObject        objet reconnu, rectangle et texte du prix
└── app/    Application Android (Kotlin, Jetpack Compose, CameraX)
    ├── camera/FrameConverter     image caméra -> JPEG redressé et réduit
    ├── analysis/PriceViewModel   cadence des analyses, erreurs, pause
    ├── settings/                 réglages (clé, modèle, mode démo, intervalle)
    └── ui/                       écran caméra, surcouche AR, réglages
```

## Compiler et lancer

Ouvrir le dossier `android/` dans Android Studio, puis lancer la configuration
`app` sur un téléphone réel (l'émulateur n'a pas de vraie caméra).
Android 8.0 (API 26) minimum.

En ligne de commande, avec le SDK Android installé :

```bash
cd android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Tests du module `core` (sans téléphone) :

```bash
cd android
./gradlew :core:test
```
