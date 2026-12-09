<?php
// Page publique d'invitation : le graphiste confirme ou décline via un lien à jeton secret.
require_once __DIR__ . '/db_connect.php';

function h($s){ return htmlspecialchars((string)$s, ENT_QUOTES, 'UTF-8'); }

$token = (string)($_GET['t'] ?? '');
$row = null;
if (preg_match('/^[a-f0-9]{32}$/', $token)) {
  $stmt = $conn->prepare("
    SELECT sl.series_id, sl.slot_date, sl.guest, sl.status,
           s.title, s.start_date, s.start_time, s.duration, s.freq, s.occurrences, s.link, s.note, s.guests
    FROM VALIDEO_cafe_slots sl
    JOIN VALIDEO_cafe_series s ON s.id = sl.series_id
    WHERE sl.token = ? LIMIT 1");
  $stmt->bind_param('s', $token);
  $stmt->execute();
  $row = $stmt->get_result()->fetch_assoc();
  $stmt->close();
}
if (!$row) http_response_code(404);

if ($row && $_SERVER['REQUEST_METHOD'] === 'POST') {
  $answer = $_POST['answer'] ?? '';
  if (in_array($answer, ['confirmed', 'declined'], true)) {
    $stmt = $conn->prepare("UPDATE VALIDEO_cafe_slots SET status = ? WHERE token = ?");
    $stmt->bind_param('ss', $answer, $token);
    $stmt->execute();
    $stmt->close();
  }
  header('Location: cafe_invite.php?t=' . $token); // évite le renvoi du formulaire au rechargement
  exit;
}

if ($row) {
  // Nom affiché : choix manuel, sinon l'invité·e de la liste à la position de ce café
  $guest = $row['guest'];
  if ($guest === null) {
    $list = json_decode((string)$row['guests'], true) ?: [];
    $total = $row['freq'] === 'none' ? 1 : (int)$row['occurrences'];
    $base = new DateTime($row['start_date']);
    for ($i = 0; $i < $total; $i++) {
      $d = clone $base;
      if ($row['freq'] === 'monthly') $d->modify("+$i month");
      elseif ($row['freq'] === 'weekly') $d->modify('+' . (7 * $i) . ' day');
      elseif ($row['freq'] === 'biweekly') $d->modify('+' . (14 * $i) . ' day');
      if ($d->format('Y-m-d') === $row['slot_date']) { $guest = $list[$i] ?? ''; break; }
    }
  }
  $when = new DateTime($row['slot_date'] . ' ' . $row['start_time']);
  $days = ['dimanche','lundi','mardi','mercredi','jeudi','vendredi','samedi'];
  $months = ['janvier','février','mars','avril','mai','juin','juillet','août','septembre','octobre','novembre','décembre'];
  $dateTxt = $days[(int)$when->format('w')] . ' ' . $when->format('j') . ' ' . $months[(int)$when->format('n') - 1];
  $past = $when < new DateTime();
}
?>
<!DOCTYPE html>
<html lang="fr">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <meta name="robots" content="noindex" />
  <title>VALIDEO – Invitation café</title>
  <link rel="stylesheet" href="cafe.css?v=2" />
</head>
<body>
<header class="hero"><div class="hero__inner">
  <a class="brand" href="#">VALIDEO</a>
  <p class="hero__kicker">☕ Invitation</p>
  <h1><?= $row ? 'Un café en visio ?' : 'Lien introuvable' ?></h1>
</div></header>

<main class="wrap">
<?php if (!$row): ?>
  <div class="empty">Cette invitation n'existe plus ou le lien est incorrect.</div>
<?php else: ?>
  <article class="cafe invite">
    <div class="date"><small><?= h($months[(int)$when->format('n') - 1]) ?></small><b><?= h($when->format('j')) ?></b><small><?= h(substr($days[(int)$when->format('w')], 0, 3)) ?>.</small></div>
    <div>
      <p class="cafe__title"><?= $guest !== '' ? 'Salut ' . h($guest) . ' !' : 'Salut !' ?></p>
      <p><?= h($row['note'] ?: 'Un café en visio pour papoter projets, inspirations et actus ?') ?></p>
      <p><strong><?= h($row['title']) ?></strong><br/>
         📅 <?= h($dateTxt) ?> à <?= h($when->format('H:i')) ?> (<?= (int)$row['duration'] ?> min)</p>
      <?php if ($row['link']): ?>
        <p><a class="btn btn--sm" href="<?= h($row['link']) ?>" target="_blank" rel="noopener">🎥 Lien de la visio</a></p>
      <?php endif; ?>

      <?php if ($row['status'] !== 'pending'): ?>
        <p class="badge"><?= $row['status'] === 'confirmed' ? '✅ Tu as confirmé ta présence' : '❌ Tu as décliné l\'invitation' ?></p>
      <?php endif; ?>

      <?php if (!$past): ?>
        <form method="post" class="cafe__actions">
          <button class="btn btn--primary" name="answer" value="confirmed" type="submit">✅ Je viens</button>
          <button class="btn btn--sm" name="answer" value="declined" type="submit">Je ne peux pas</button>
        </form>
        <?php if ($row['status'] !== 'pending'): ?><p class="cafe__time">Tu peux changer d'avis à tout moment.</p><?php endif; ?>
      <?php else: ?>
        <p class="cafe__time">Ce café a déjà eu lieu.</p>
      <?php endif; ?>
    </div>
  </article>
<?php endif; ?>
</main>
</body>
</html>
<?php $conn->close(); ?>
