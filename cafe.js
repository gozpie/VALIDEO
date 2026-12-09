/* Cafés du matin — étape 2 : données stockées en base via cafe_api.php. */
(() => {
  'use strict';

  const API = 'cafe_api.php';
  const FREQ_DAYS = { weekly: 7, biweekly: 14 };
  const FREQ_LABEL = {
    none: 'Une seule fois', weekly: 'Chaque semaine',
    biweekly: 'Toutes les 2 semaines', monthly: 'Chaque mois'
  };
  const COLORS = ['#2bb58f', '#ff9f43', '#5b8def', '#e86aa6', '#8e6bde', '#26a7c9'];

  const $ = (s) => document.querySelector(s);
  const dlg = $('#dlg'), form = $('#form');
  let series = [];
  let filter = 'upcoming';
  let editingId = null;

  /* ---------- Données ---------- */
  async function api(payload) {
    const res = await fetch(API, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...payload, token: window.VALIDEO_TOKEN })
    });
    const json = await res.json().catch(() => ({}));
    if (!json.success) throw new Error(json.error || 'erreur');
    return json;
  }

  async function refresh() {
    try {
      const res = await fetch(API);
      const json = await res.json();
      series = json.series || [];
    } catch {
      toast('Impossible de charger les cafés');
    }
    render();
  }

  /* ---------- Dates ---------- */
  const pad = (n) => String(n).padStart(2, '0');
  const iso = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  const parse = (s, t) => new Date(`${s}T${t || '00:00'}:00`);

  function occurrences(s) {
    const total = s.freq === 'none' ? 1 : s.count;
    const out = [];
    const base = parse(s.start);
    for (let i = 0; i < total; i++) {
      const d = new Date(base);
      if (s.freq === 'monthly') d.setMonth(base.getMonth() + i);
      else d.setDate(base.getDate() + i * (FREQ_DAYS[s.freq] || 0));
      const date = iso(d);
      out.push({
        seriesId: s.id, index: i, date, when: parse(date, s.time),
        guest: s.slots[date] ?? s.guests[i] ?? '',
        invite: s.invites?.[date] || { token: null, status: 'pending' }
      });
    }
    return out;
  }

  const fmt = (d, o) => d.toLocaleDateString('fr-FR', o);
  const weekStart = (d) => {
    const x = new Date(d); x.setHours(0, 0, 0, 0);
    x.setDate(x.getDate() - ((x.getDay() + 6) % 7));
    return x;
  };

  /* ---------- Rendu ---------- */
  const esc = (s) => String(s).replace(/[&<>"']/g, (c) =>
    ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  function colorFor(name) {
    let h = 0; for (const c of name) h = (h * 31 + c.charCodeAt(0)) >>> 0;
    return COLORS[h % COLORS.length];
  }

  function allOccurrences() {
    return series.flatMap((s) => occurrences(s).map((o) => ({ ...o, s })));
  }

  function renderStats(all) {
    const now = new Date();
    const upcoming = all.filter((o) => o.when >= now);
    const toInvite = upcoming.filter((o) => !o.guest.trim()).length;
    const guests = new Set(all.map((o) => o.guest.trim()).filter(Boolean)).size;
    const next = upcoming.sort((a, b) => a.when - b.when)[0];
    $('#stats').innerHTML = `
      <div class="stat"><b>${upcoming.length}</b><span>cafés à venir</span></div>
      <div class="stat"><b>${guests}</b><span>graphistes invité·es</span></div>
      <div class="stat"><b>${toInvite}</b><span>invitations à envoyer</span></div>
      <div class="stat"><b>${next ? fmt(next.when, { day: 'numeric', month: 'short' }) : '—'}</b><span>prochain café</span></div>`;
  }

  function statusBadge(o) {
    if (o.invite.status === 'confirmed') return '<span class="badge badge--ok">✅ Confirmé</span>';
    if (o.invite.status === 'declined') return '<span class="badge badge--ko">❌ Décliné</span>';
    if (o.invite.token && o.guest.trim()) return '<span class="badge badge--wait">⏳ En attente</span>';
    return '';
  }

  function renderAgenda(all) {
    const now = new Date();
    const list = all
      .filter((o) => filter === 'upcoming' ? o.when >= now : o.when < now)
      .sort((a, b) => filter === 'upcoming' ? a.when - b.when : b.when - a.when);
    const nextKey = filter === 'upcoming' && list[0] ? list[0].seriesId + list[0].date : '';

    if (!list.length) {
      $('#agenda').innerHTML = `<div class="empty">${filter === 'upcoming'
        ? '☕ Aucun café programmé.<br/>Crée ta première série pour démarrer !'
        : 'Aucun café passé pour le moment.'}</div>`;
      return;
    }

    let html = '', lastWeek = '';
    for (const o of list) {
      const ws = weekStart(o.when).getTime();
      if (ws !== lastWeek) {
        lastWeek = ws;
        html += `<div class="week">Semaine du ${fmt(new Date(ws), { day: 'numeric', month: 'long' })}</div>`;
      }
      const g = o.guest.trim();
      const isNext = o.seriesId + o.date === nextKey;
      html += `
      <article class="cafe ${isNext ? 'is-next' : ''} ${o.when < now ? 'is-done' : ''}">
        <div class="date"><small>${fmt(o.when, { month: 'short' })}</small><b>${o.when.getDate()}</b><small>${fmt(o.when, { weekday: 'short' })}</small></div>
        <div>
          <div class="cafe__top">
            <span class="cafe__title">${esc(o.s.title)}</span>
            <span class="cafe__time">${o.s.time} · ${o.s.duration} min</span>
            ${isNext ? '<span class="badge">Prochain</span>' : ''}
            ${statusBadge(o)}
          </div>
          <div class="guest">
            <span class="avatar ${g ? '' : 'avatar--empty'}" ${g ? `style="background:${colorFor(g)}"` : ''}>${g ? esc(g[0].toUpperCase()) : '?'}</span>
            <input type="text" value="${esc(g)}" placeholder="Qui inviter ?" aria-label="Graphiste invité·e"
                   data-slot="${o.seriesId}|${o.date}" />
          </div>
          <div class="cafe__actions">
            <button class="btn btn--sm" data-act="link" data-slot="${o.seriesId}|${o.date}" type="button">🔗 Lien d'invitation</button>
            <button class="btn btn--sm" data-act="copy" data-slot="${o.seriesId}|${o.date}" type="button">📋 Copier l'invitation</button>
            <button class="btn btn--sm" data-act="ics" data-slot="${o.seriesId}|${o.date}" type="button">📅 Agenda (.ics)</button>
            ${o.s.link ? `<a class="btn btn--sm" href="${esc(o.s.link)}" target="_blank" rel="noopener">🎥 Rejoindre</a>` : ''}
          </div>
        </div>
      </article>`;
    }
    $('#agenda').innerHTML = html;
  }

  function renderSeries() {
    const now = new Date();
    $('#seriesList').innerHTML = series.length ? series.map((s) => {
      const occ = occurrences(s);
      const done = occ.filter((o) => o.when < now).length;
      return `
      <div class="serie">
        <b>${esc(s.title)}</b>
        <small>${FREQ_LABEL[s.freq]} · ${s.time}</small>
        <div class="bar"><i style="width:${Math.round(done / occ.length * 100)}%"></i></div>
        <small>${done}/${occ.length} cafés passés</small>
        <div class="serie__actions" style="margin-top:8px">
          <button class="btn btn--sm" data-edit="${s.id}" type="button">Modifier</button>
          <button class="btn btn--sm" data-del="${s.id}" type="button">Supprimer</button>
        </div>
      </div>`;
    }).join('') : '<div class="empty">Aucune série pour l\'instant.</div>';
  }

  function render() {
    const all = allOccurrences();
    renderStats(all.slice());
    renderAgenda(all);
    renderSeries();
  }

  /* ---------- Actions ---------- */
  function findOcc(slot) {
    const [sid, date] = slot.split('|');
    const s = series.find((x) => x.id === sid);
    return s && { s, o: occurrences(s).find((x) => x.date === date) };
  }

  const inviteUrl = (token) => new URL(`cafe_invite.php?t=${token}`, location.href).href;

  // Crée le lien public du café s'il n'existe pas encore
  async function ensureToken(hit) {
    if (hit.o.invite.token) return;
    const { token } = await api({ action: 'invite_link', id: +hit.s.id, date: hit.o.date });
    hit.o.invite = { ...hit.o.invite, token };
  }

  function inviteText({ s, o }) {
    const day = fmt(o.when, { weekday: 'long', day: 'numeric', month: 'long' });
    const hello = o.guest.trim() ? `Salut ${o.guest.trim()} !` : 'Salut !';
    return [
      hello,
      s.note || 'Un café en visio pour papoter projets, inspirations et actus ?',
      '',
      `☕ ${s.title}`,
      `📅 ${day} à ${s.time} (${s.duration} min)`,
      s.link ? `🎥 ${s.link}` : '',
      o.invite.token ? `✋ Pour confirmer ta présence : ${inviteUrl(o.invite.token)}` : '',
      '',
      'À très vite !'
    ].filter((l, i, a) => l !== '' || a[i - 1] !== '').join('\n');
  }

  function icsFor({ s, o }) {
    const stamp = (d) => `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}T${pad(d.getHours())}${pad(d.getMinutes())}00`;
    const end = new Date(o.when.getTime() + s.duration * 60000);
    const esc2 = (t) => t.replace(/[\\;,]/g, '\\$&').replace(/\n/g, '\\n');
    return ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//VALIDEO//Cafe//FR', 'BEGIN:VEVENT',
      `UID:${s.id}-${o.date}@valideo`, `DTSTAMP:${stamp(new Date())}`,
      `DTSTART:${stamp(o.when)}`, `DTEND:${stamp(end)}`,
      `SUMMARY:${esc2(`${s.title}${o.guest ? ' – ' + o.guest : ''}`)}`,
      `DESCRIPTION:${esc2(inviteText({ s, o }))}`, s.link ? `URL:${s.link}` : '',
      'END:VEVENT', 'END:VCALENDAR'].filter(Boolean).join('\r\n');
  }

  function toast(msg) {
    const t = $('#toast'); t.textContent = msg; t.classList.add('is-on');
    clearTimeout(toast.t); toast.t = setTimeout(() => t.classList.remove('is-on'), 2200);
  }

  $('#agenda').addEventListener('click', async (e) => {
    const b = e.target.closest('[data-act]'); if (!b) return;
    const hit = findOcc(b.dataset.slot); if (!hit) return;
    if (b.dataset.act === 'copy' || b.dataset.act === 'link') {
      try {
        await ensureToken(hit);
        const text = b.dataset.act === 'link' ? inviteUrl(hit.o.invite.token) : inviteText(hit);
        await navigator.clipboard.writeText(text);
        toast(b.dataset.act === 'link' ? 'Lien copié ✔' : 'Invitation copiée ✔');
        refresh();
      } catch { toast('Copie impossible'); }
    } else {
      const url = URL.createObjectURL(new Blob([icsFor(hit)], { type: 'text/calendar' }));
      const a = Object.assign(document.createElement('a'), { href: url, download: `cafe-${hit.o.date}.ics` });
      a.click(); URL.revokeObjectURL(url);
    }
  });

  // Édition du nom d'invité·e : enregistré au "change" (évite de perdre le focus à chaque frappe)
  $('#agenda').addEventListener('change', async (e) => {
    const inp = e.target.closest('input[data-slot]'); if (!inp) return;
    const [sid, date] = inp.dataset.slot.split('|');
    try {
      await api({ action: 'set_guest', id: +sid, date, guest: inp.value.trim() });
      await refresh();
    } catch { toast('Enregistrement impossible'); }
  });

  document.querySelectorAll('.seg__btn').forEach((b) => b.addEventListener('click', () => {
    filter = b.dataset.filter;
    document.querySelectorAll('.seg__btn').forEach((x) => x.classList.toggle('is-on', x === b));
    render();
  }));

  $('#seriesList').addEventListener('click', async (e) => {
    const ed = e.target.closest('[data-edit]'), del = e.target.closest('[data-del]');
    if (ed) openForm(ed.dataset.edit);
    if (del && confirm('Supprimer cette série et tous ses cafés ?')) {
      try {
        await api({ action: 'delete', id: +del.dataset.del });
        await refresh(); toast('Série supprimée');
      } catch { toast('Suppression impossible'); }
    }
  });

  /* ---------- Formulaire ---------- */
  function syncCountField() {
    $('#countField').hidden = form.freq.value === 'none';
  }
  form.freq.addEventListener('change', syncCountField);

  function openForm(id) {
    editingId = id || null;
    const s = series.find((x) => x.id === id);
    $('#dlgTitle').textContent = s ? 'Modifier la série' : 'Nouvelle série de cafés';
    form.reset();
    if (s) {
      for (const k of ['title', 'start', 'time', 'duration', 'freq', 'count', 'link', 'note']) form[k].value = s[k] ?? '';
      form.guests.value = s.guests.join('\n');
    } else {
      // Par défaut : prochain jour ouvré
      const d = new Date(); d.setDate(d.getDate() + 1);
      while ([0, 6].includes(d.getDay())) d.setDate(d.getDate() + 1);
      form.start.value = iso(d);
    }
    syncCountField();
    dlg.showModal();
  }

  form.addEventListener('submit', (e) => {
    e.preventDefault();
    if (!form.title.value.trim() || !form.start.value || !form.time.value) { toast('Complète les champs obligatoires'); return; }
    const data = {
      title: form.title.value.trim(),
      start: form.start.value,
      time: form.time.value,
      duration: +form.duration.value,
      freq: form.freq.value,
      count: Math.min(52, Math.max(2, +form.count.value || 2)),
      link: form.link.value.trim(),
      note: form.note.value.trim(),
      guests: form.guests.value.split('\n').map((x) => x.trim()).filter(Boolean)
    };
    api({ action: 'save', id: editingId ? +editingId : 0, ...data })
      .then(() => { dlg.close(); toast('Café programmé ☕'); return refresh(); })
      .catch(() => toast('Enregistrement impossible'));
  });

  $('#btnNew').addEventListener('click', () => openForm());
  $('#btnClose').addEventListener('click', () => dlg.close());
  $('#btnCancel').addEventListener('click', () => dlg.close());

  refresh();
})();
