# Rapport de modifications

## Ajout de la page « Cafés du matin » (étape 1/3)

### Modifications
- `cafe.html` : nouvelle page autonome (bandeau d'accueil, statistiques, agenda des prochains cafés, liste des séries, formulaire de création/modification).
- `cafe.css` : style frais (menthe / crème / touche de caramel), responsive, animations désactivées si `prefers-reduced-motion`.
- `cafe.js` : logique de la page :
  - séries de cafés récurrentes (une fois, chaque semaine, toutes les 2 semaines, chaque mois) ;
  - un·e graphiste invité·e **différent·e à chaque café** : liste d'invités répartie dans l'ordre, modifiable café par café ;
  - copie d'un message d'invitation prêt à envoyer, export `.ics` pour l'agenda, lien de visio ;
  - persistance dans le `localStorage` du navigateur (aucune base de données à cette étape).

### Objectif
Permettre d'organiser des rencontres café du matin en visioconférence avec les graphistes, de façon récurrente et ergonomique.

### Étapes suivantes proposées
2. Persistance en base MySQL (tables séries / cafés, endpoints PHP avec token de session, comme le reste de VALIDEO) pour partager les données entre appareils.
3. Lien d'invitation public par café pour que le graphiste confirme sa présence (et envoi d'e-mail éventuel).
