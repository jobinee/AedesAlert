// Pop-up alerts. Polls the server every 15 seconds and shows new advisories (and, for health workers, system alerts).
import { api, state } from './api.js';
import { html, show, $, LEVEL, levelBadge, when, session } from './util.js';

// ---------------------------------------------------------------- pop-up

const queue = [];
const seen = new Set();   // "type:id" of everything already queued, so an item never pops up twice
let shown = null;

function showNext() {
  const box = $('#popup');
  shown = queue.shift() || null;
  if (!shown) { if (box.open) box.close(); return; }
  const l = LEVEL[shown.level] || LEVEL.INFO;
  const area = state.localities.find((x) => x.id === shown.locality)?.name || 'All areas';
  show(box, html`
    <div class="popup-band s-${l.css}">${levelBadge(shown.level)}<span class="popup-count">${queue.length ? `${queue.length} more waiting` : ''}</span></div>
    <div class="popup-body">
      <h2 id="popup-title">${shown.title}</h2>
      <p>${shown.message}</p>
      <p class="muted small">${area}. ${when(shown.time)}${shown.type === 'alert' ? '. System alert for health workers' : '. Advisory from your health office'}</p>
    </div>
    <div class="popup-actions">
      ${queue.length ? html`<button class="btn quiet" data-act="all">Dismiss all</button>` : ''}
      <button class="btn primary" data-act="next" autofocus>${queue.length ? 'Next' : 'Dismiss'}</button>
    </div>`);
  if (!box.open) box.showModal();
}

function wirePopup() {
  const box = $('#popup');
  box.addEventListener('click', (e) => {
    const act = e.target.closest('[data-act]')?.dataset.act;
    if (act === 'next') showNext();
    if (act === 'all') { queue.length = 0; showNext(); }
  });
  box.addEventListener('cancel', (e) => { e.preventDefault(); showNext(); }); // Esc dismisses the current alert
}

/** Shows an item right away (used by "Send test alert"). */
export function pushNow(item) { seen.add(item.type + ':' + item.id); queue.push(item); if (!shown) showNext(); }

// ---------------------------------------------------------------- polling

async function poll() {
  try {
    const since = session.get('since', '');
    const data = await api(`/api/notifications?locality=${encodeURIComponent(state.locality)}${since ? `&since=${since}` : ''}`);
    session.set('since', data.since);
    const fresh = data.items.filter((i) => !seen.has(i.type + ':' + i.id));
    fresh.forEach((i) => { seen.add(i.type + ':' + i.id); queue.push(i); });
    if (fresh.length && !shown) showNext();
  } catch { /* try again at the next poll */ }
}

export function startAlerts() {
  wirePopup();
  poll();
  setInterval(poll, 15000);
}

/** After sign-in or sign-out, look back 24 hours again so the new role sees what it missed. */
export function resetAlerts() { session.set('since', ''); poll(); }