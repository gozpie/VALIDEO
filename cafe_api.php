<?php
// API des cafés du matin. Lecture : GET ?action=list. Écritures : POST JSON + token de session.
require_once __DIR__ . '/db_connect.php';
session_start();
header('Content-Type: application/json; charset=utf-8');

function out(array $arr, int $code = 200): void {
  http_response_code($code);
  echo json_encode($arr);
  exit;
}

/* ---- Liste ---- */
if ($_SERVER['REQUEST_METHOD'] === 'GET') {
  $series = [];
  $res = $conn->query("SELECT * FROM VALIDEO_cafe_series ORDER BY start_date, id");
  while ($r = $res->fetch_assoc()) {
    $series[(int)$r['id']] = [
      'id' => (string)$r['id'],
      'title' => $r['title'],
      'start' => $r['start_date'],
      'time' => substr($r['start_time'], 0, 5),
      'duration' => (int)$r['duration'],
      'freq' => $r['freq'],
      'count' => (int)$r['occurrences'],
      'link' => $r['link'],
      'note' => (string)$r['note'],
      'guests' => json_decode((string)$r['guests'], true) ?: [],
      'slots' => (object)[],
      'invites' => (object)[],
    ];
  }
  $slots = []; $invites = [];
  $res = $conn->query("SELECT series_id, slot_date, guest, token, status FROM VALIDEO_cafe_slots");
  while ($r = $res->fetch_assoc()) {
    $id = (int)$r['series_id'];
    if ($r['guest'] !== null) $slots[$id][$r['slot_date']] = $r['guest'];
    if ($r['token'] !== null || $r['status'] !== 'pending') {
      $invites[$id][$r['slot_date']] = ['token' => $r['token'], 'status' => $r['status']];
    }
  }
  foreach ($series as $id => &$ser) {
    if (isset($slots[$id])) $ser['slots'] = $slots[$id];
    if (isset($invites[$id])) $ser['invites'] = $invites[$id];
  }
  unset($ser);
  out(['success' => true, 'series' => array_values($series)]);
}

if ($_SERVER['REQUEST_METHOD'] !== 'POST') out(['success' => false, 'error' => 'bad_method'], 405);

/* ---- Écritures : token + JSON ---- */
$in = json_decode(file_get_contents('php://input'), true);
if (!is_array($in)) out(['success' => false, 'error' => 'bad_json'], 400);

$token = (string)($in['token'] ?? '');
$sessionToken = (string)($_SESSION['valideo_token'] ?? '');
if ($token === '' || $sessionToken === '' || !hash_equals($sessionToken, $token)) {
  out(['success' => false, 'error' => 'invalid_token'], 403);
}

function validDate(string $d): bool {
  $x = DateTime::createFromFormat('Y-m-d', $d);
  return $x && $x->format('Y-m-d') === $d;
}

$action = (string)($in['action'] ?? '');

if ($action === 'save') {
  $id = (int)($in['id'] ?? 0);
  $title = mb_substr(trim((string)($in['title'] ?? '')), 0, 60);
  $start = (string)($in['start'] ?? '');
  $time = (string)($in['time'] ?? '');
  $duration = max(5, min(240, (int)($in['duration'] ?? 30)));
  $freq = (string)($in['freq'] ?? 'weekly');
  $count = max(1, min(52, (int)($in['count'] ?? 1)));
  $link = mb_substr(trim((string)($in['link'] ?? '')), 0, 500);
  $note = mb_substr(trim((string)($in['note'] ?? '')), 0, 1000);
  $guests = array_values(array_filter(array_map(
    fn($g) => mb_substr(trim((string)$g), 0, 80), (array)($in['guests'] ?? [])
  ), fn($g) => $g !== ''));

  if ($title === '' || !validDate($start) || !preg_match('/^\d{2}:\d{2}$/', $time)
      || !in_array($freq, ['none', 'weekly', 'biweekly', 'monthly'], true)) {
    out(['success' => false, 'error' => 'bad_input'], 400);
  }
  // Un lien de visio doit être en http(s) (évite les liens javascript:)
  if ($link !== '' && !preg_match('#^https?://#i', $link)) out(['success' => false, 'error' => 'bad_link'], 400);
  if ($freq === 'none') $count = 1;
  $guestsJson = json_encode($guests, JSON_UNESCAPED_UNICODE);

  if ($id > 0) {
    // Si le calendrier change, les choix manuels par date n'ont plus de sens
    $stmt = $conn->prepare("SELECT start_date, freq FROM VALIDEO_cafe_series WHERE id = ?");
    $stmt->bind_param('i', $id);
    $stmt->execute();
    $old = $stmt->get_result()->fetch_assoc();
    $stmt->close();
    if (!$old) out(['success' => false, 'error' => 'not_found'], 404);

    $stmt = $conn->prepare("UPDATE VALIDEO_cafe_series SET title=?, start_date=?, start_time=?, duration=?, freq=?, occurrences=?, link=?, note=?, guests=? WHERE id=?");
    $stmt->bind_param('sssisisssi', $title, $start, $time, $duration, $freq, $count, $link, $note, $guestsJson, $id);
    $stmt->execute();
    $stmt->close();
    if ($old['start_date'] !== $start || $old['freq'] !== $freq) {
      $stmt = $conn->prepare("DELETE FROM VALIDEO_cafe_slots WHERE series_id = ?");
      $stmt->bind_param('i', $id);
      $stmt->execute();
      $stmt->close();
    }
  } else {
    $stmt = $conn->prepare("INSERT INTO VALIDEO_cafe_series (title, start_date, start_time, duration, freq, occurrences, link, note, guests) VALUES (?,?,?,?,?,?,?,?,?)");
    $stmt->bind_param('sssisisss', $title, $start, $time, $duration, $freq, $count, $link, $note, $guestsJson);
    $stmt->execute();
    $stmt->close();
  }
  out(['success' => true]);
}

if ($action === 'delete') {
  $id = (int)($in['id'] ?? 0);
  $stmt = $conn->prepare("DELETE FROM VALIDEO_cafe_series WHERE id = ?");
  $stmt->bind_param('i', $id);
  $stmt->execute();
  $stmt->close();
  out(['success' => true]);
}

if ($action === 'set_guest') {
  $id = (int)($in['id'] ?? 0);
  $date = (string)($in['date'] ?? '');
  $guest = mb_substr(trim((string)($in['guest'] ?? '')), 0, 80);
  if ($id <= 0 || !validDate($date)) out(['success' => false, 'error' => 'bad_input'], 400);
  // Un nom vide est conservé : il signifie « pas d'invité·e » et prime sur la liste de la série.
  // Changer d'invité·e invalide l'ancien lien et remet le statut en attente.
  $stmt = $conn->prepare("INSERT INTO VALIDEO_cafe_slots (series_id, slot_date, guest) VALUES (?,?,?)
    ON DUPLICATE KEY UPDATE token = IF(guest <=> VALUES(guest), token, NULL),
                            status = IF(guest <=> VALUES(guest), status, 'pending'),
                            guest = VALUES(guest)");
  $stmt->bind_param('iss', $id, $date, $guest);
  $ok = $stmt->execute();
  $stmt->close();
  out(['success' => $ok]);
}

if ($action === 'invite_link') {
  $id = (int)($in['id'] ?? 0);
  $date = (string)($in['date'] ?? '');
  if ($id <= 0 || !validDate($date)) out(['success' => false, 'error' => 'bad_input'], 400);
  $stmt = $conn->prepare("SELECT 1 FROM VALIDEO_cafe_series WHERE id = ?");
  $stmt->bind_param('i', $id);
  $stmt->execute();
  $exists = (bool)$stmt->get_result()->fetch_row();
  $stmt->close();
  if (!$exists) out(['success' => false, 'error' => 'not_found'], 404);

  // Crée la ligne si besoin (guest NULL = on garde l'invité·e de la liste), puis garantit un jeton
  $stmt = $conn->prepare("INSERT IGNORE INTO VALIDEO_cafe_slots (series_id, slot_date) VALUES (?,?)");
  $stmt->bind_param('is', $id, $date);
  $stmt->execute();
  $stmt->close();
  $token = bin2hex(random_bytes(16));
  $stmt = $conn->prepare("UPDATE VALIDEO_cafe_slots SET token = ? WHERE series_id = ? AND slot_date = ? AND token IS NULL");
  $stmt->bind_param('sis', $token, $id, $date);
  $stmt->execute();
  $stmt->close();
  $stmt = $conn->prepare("SELECT token FROM VALIDEO_cafe_slots WHERE series_id = ? AND slot_date = ?");
  $stmt->bind_param('is', $id, $date);
  $stmt->execute();
  $row = $stmt->get_result()->fetch_assoc();
  $stmt->close();
  out(['success' => true, 'token' => $row['token']]);
}

out(['success' => false, 'error' => 'unknown_action'], 400);
