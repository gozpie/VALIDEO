<?php
session_start();
if (empty($_SESSION['valideo_token'])) {
  $_SESSION['valideo_token'] = bin2hex(random_bytes(16));
}
?>
<!DOCTYPE html>
<html lang="fr">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>VALIDEO – Cafés du matin</title>
  <link rel="stylesheet" href="cafe.css?v=2" />
</head>
<body>

<header class="hero">
  <div class="hero__inner">
    <a class="brand" href="index.php">VALIDEO</a>
    <p class="hero__kicker">☕ Rencontres café en visio</p>
    <h1>Le café du matin,<br/>un·e graphiste à la fois.</h1>
    <p class="hero__sub">Planifie tes rendez-vous récurrents, invite un·e graphiste différent·e à chaque fois et partage l'invitation en un clic.</p>
    <button class="btn btn--primary" id="btnNew" type="button">＋ Nouvelle série de cafés</button>
  </div>
  <div class="hero__steam" aria-hidden="true"><span></span><span></span><span></span></div>
</header>

<main class="wrap">

  <section class="stats" id="stats" aria-live="polite"></section>

  <div class="layout">
    <section class="agenda">
      <div class="agenda__head">
        <h2>Prochains cafés</h2>
        <div class="seg" role="tablist" aria-label="Filtre">
          <button class="seg__btn is-on" data-filter="upcoming" type="button">À venir</button>
          <button class="seg__btn" data-filter="past" type="button">Passés</button>
        </div>
      </div>
      <div id="agenda"></div>
    </section>

    <aside class="series">
      <h2>Mes séries</h2>
      <div id="seriesList"></div>
    </aside>
  </div>
</main>

<!-- Formulaire série -->
<dialog id="dlg" class="dlg">
  <form method="dialog" id="form" class="form" novalidate>
    <div class="dlg__head">
      <h3 id="dlgTitle">Nouvelle série de cafés</h3>
      <button type="button" class="icon" id="btnClose" aria-label="Fermer">✕</button>
    </div>

    <label class="field">
      <span>Nom du rendez-vous</span>
      <input name="title" required maxlength="60" value="Café du matin" />
    </label>

    <div class="row">
      <label class="field">
        <span>Premier café</span>
        <input type="date" name="start" required />
      </label>
      <label class="field">
        <span>Heure</span>
        <input type="time" name="time" required value="09:00" />
      </label>
      <label class="field">
        <span>Durée</span>
        <select name="duration">
          <option value="15">15 min</option>
          <option value="30" selected>30 min</option>
          <option value="45">45 min</option>
          <option value="60">1 h</option>
        </select>
      </label>
    </div>

    <div class="row">
      <label class="field">
        <span>Récurrence</span>
        <select name="freq">
          <option value="none">Une seule fois</option>
          <option value="weekly" selected>Chaque semaine</option>
          <option value="biweekly">Toutes les 2 semaines</option>
          <option value="monthly">Chaque mois</option>
        </select>
      </label>
      <label class="field" id="countField">
        <span>Nombre de cafés</span>
        <input type="number" name="count" min="2" max="52" value="8" />
      </label>
    </div>

    <label class="field">
      <span>Lien de la visio</span>
      <input type="url" name="link" placeholder="https://meet.google.com/… ou Zoom, Teams…" />
    </label>

    <label class="field">
      <span>Graphistes à inviter <em>(un par ligne, dans l'ordre des cafés)</em></span>
      <textarea name="guests" rows="4" placeholder="Camille&#10;Yanis&#10;Inès"></textarea>
    </label>

    <label class="field">
      <span>Message d'invitation <em>(facultatif)</em></span>
      <textarea name="note" rows="2" placeholder="Un café pour papoter projets, inspirations et actus…"></textarea>
    </label>

    <div class="dlg__foot">
      <button type="button" class="btn btn--ghost" id="btnCancel">Annuler</button>
      <button type="submit" class="btn btn--primary">Enregistrer</button>
    </div>
  </form>
</dialog>

<div class="toast" id="toast" role="status"></div>

<script>window.VALIDEO_TOKEN = <?= json_encode($_SESSION['valideo_token']) ?>;</script>
<script src="cafe.js?v=2" defer></script>
</body>
</html>
