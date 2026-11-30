// Pop-up alerts with sound. Polls the server every 15 seconds and shows new advisories (and, for health workers, system alerts).
import { api, state } from './api.js';
import { html, show, $, LEVEL, levelBadge, when, prefs, session, toast } from './util.js';

// ---------------------------------------------------------------- sound (Web Audio, no audio files needed)

let audio = null;
let soundOn = prefs.get('sound', 'on') === 'on';

function unlock() {
  try {
    audio ||= new (window.AudioContext || window.webkitAudioContext)();
    if (audio.state === 'suspended') audio.resume();
  } catch { /* sound is optional */ }
}
// Browsers only allow sound after the person has touched the page once.
['pointerdown', 'keydown'].forEach((e) => document.addEventListener(e, unlock, { once: true, capture: true }));

function tone(frequency, start, length, wave, volume) {
  const osc = audio.createOscillator(), gain = audio.createGain(), t = audio.currentTime + start;
  osc.type = wave;
  osc.frequency.value = frequency;
  gain.gain.setValueAtTime(0.0001, t);
  gain.gain.exponentialRampToValueAtTime(volume, t + 0.02);
  gain.gain.exponentialRampToValueAtTime(0.0001, t + length);
  osc.connect(gain).connect(audio.destination);
  osc.start(t);
  osc.stop(t + length + 0.05);
}

// [frequency, start, length] per level: critical is a rising-falling siren, warning two beeps, notice a soft chime.
const SOUNDS = {
  CRITICAL: { wave: 'square', volume: 0.12, notes: [[880, 0, 0.18], [660, 0.22, 0.18], [880, 0.44, 0.18], [660, 0.66, 0.18], [880, 0.88, 0.18], [660, 1.1, 0.3]] },
  WARNING: { wave: 'triangle', volume: 0.25, notes: [[740, 0, 0.2], [740, 0.3, 0.3]] },
  INFO: { wave: 'sine', volume: 0.2, notes: [[523, 0, 0.25], [659, 0.2, 0.4]] },
};

/** Plays the sound for a level. Returns false when sound is off or the browser is still blocking it. */
export function play(level) {
  if (!soundOn) return false;
  unlock();
  if (!audio || audio.state !== 'running') return false;
  const s = SOUNDS[level] || SOUNDS.INFO;
  s.notes.forEach(([f, start, len]) => tone(f, start, len, s.wave, s.volume));
  return true;
}

export const isSoundOn = () => soundOn;
export function setSound(on) {
  soundOn = on;
  prefs.set('sound', on ? 'on' : 'off');
  if (on) { unlock(); setTimeout(() => play('INFO'), 80); }
}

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
  const heard = play(shown.level);
  show(box, html`
    <div class="popup-band s-${l.css}">${levelBadge(shown.level)}<span class="popup-count">${queue.length ? `${queue.length} more waiting` : ''}</span></div>
    <div class="popup-body">
      <h2 id="popup-title">${shown.title}</h2>
      <p>${shown.message}</p>
      <p class="muted small">${area}. ${when(shown.time)}${shown.type === 'alert' ? '. System alert for health workers' : '. Advisory from your health office'}</p>
      ${!heard && soundOn ? html`<p class="small hint">Sound is waiting for you to click or tap the page once.</p>` : ''}
    </div>
    <div class="popup-actions">
      <button class="btn quiet" data-act="replay">Play sound again</button>
      ${queue.length ? html`<button class="btn quiet" data-act="all">Dismiss all</button>` : ''}
      <button class="btn primary" data-act="next" autofocus>${queue.length ? 'Next' : 'Dismiss'}</button>
    </div>`);
  if (!box.open) box.showModal();
}

function wirePopup() {
  const box = $('#popup');
  box.addEventListener('click', (e) => {
    const act = e.target.closest('[data-act]')?.dataset.act;
    if (act === 'replay' && shown && !play(shown.level)) toast('Sound is turned off or blocked. Use the Sound button at the top of the page.', true);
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
