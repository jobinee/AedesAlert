// Small helpers shared by every screen: safe HTML templates, number formats, status labels.

class Raw { constructor(text) { this.text = text; } }

const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
export const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) => ESCAPES[c]);
const piece = (v) => (v instanceof Raw ? v.text : Array.isArray(v) ? v.map(piece).join('') : esc(v));

/** Tagged template: every interpolated value is escaped unless it came from another html`` call. */
export function html(strings, ...values) {
  return new Raw(strings.reduce((out, s, i) => out + s + (i < values.length ? piece(values[i]) : ''), ''));
}
export const raw = (text) => new Raw(text);
export const show = (el, content) => { el.innerHTML = content.text; };

export const $ = (selector, root = document) => root.querySelector(selector);
export const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];

export const num = (n) => (n == null ? 'n/a' : Number(n).toLocaleString('en-PH'));
export const dec = (n, places = 1) => (n == null ? 'n/a' : Number(n).toLocaleString('en-PH', { minimumFractionDigits: places, maximumFractionDigits: places }));
export function peso(n) {
  if (n >= 1e9) return '₱' + dec(n / 1e9, 2) + ' billion';
  if (n >= 1e6) return '₱' + dec(n / 1e6, 1) + ' million';
  return '₱' + num(Math.round(n));
}
export const when = (iso) => new Date(iso).toLocaleString('en-PH', { dateStyle: 'medium', timeStyle: 'short' });

/** Status words, shapes and CSS names. The shape keeps meaning when colour is not visible. */
export const STATUS = {
  NORMAL: { label: 'Normal', shape: '●', css: 'normal' },
  ALERT: { label: 'Alert', shape: '▲', css: 'alert' },
  EPIDEMIC: { label: 'Epidemic', shape: '◆', css: 'epidemic' },
};
export const LEVEL = {
  INFO: { label: 'Notice', shape: '●', css: 'normal' },
  WARNING: { label: 'Warning', shape: '▲', css: 'alert' },
  CRITICAL: { label: 'Critical alert', shape: '◆', css: 'epidemic' },
};
export const statusBadge = (status) => {
  const s = STATUS[status] || { label: 'No data', shape: '○', css: 'none' };
  return html`<span class="badge s-${s.css}"><span aria-hidden="true">${s.shape}</span> ${s.label}</span>`;
};
export const levelBadge = (level) => {
  const s = LEVEL[level] || LEVEL.INFO;
  return html`<span class="badge s-${s.css}"><span aria-hidden="true">${s.shape}</span> ${s.label}</span>`;
};

export function toast(message, isError = false) {
  const el = document.createElement('div');
  el.className = 'toast' + (isError ? ' toast-error' : '');
  el.setAttribute('role', isError ? 'alert' : 'status');
  el.textContent = message;
  document.body.append(el);
  setTimeout(() => el.remove(), isError ? 7000 : 3500);
}

/** localStorage can throw (private mode, blocked cookies); treat it as optional. */
export const prefs = {
  get(key, fallback = null) { try { return localStorage.getItem('aedes.' + key) ?? fallback; } catch { return fallback; } },
  set(key, value) { try { localStorage.setItem('aedes.' + key, value); } catch { /* optional */ } },
};
export const session = {
  get(key, fallback = null) { try { return sessionStorage.getItem('aedes.' + key) ?? fallback; } catch { return fallback; } },
  set(key, value) { try { sessionStorage.setItem('aedes.' + key, value); } catch { /* optional */ } },
};
