// Page shell: header, navigation, hash routing and the area picker. Each screen lives in js/views/.
import { api, state, chooseLocality, loadLocalities } from './api.js';
import { html, show, $, toast } from './util.js';
import { startAlerts, resetAlerts, isSoundOn, setSound } from './alerts.js';
import * as dashboard from './views/dashboard.js';
import * as prevention from './views/prevention.js';
import * as advisories from './views/advisories.js';
import * as siteReport from './views/siteReport.js';
import * as login from './views/login.js';
import * as records from './views/records.js';
import * as community from './views/community.js';
import * as scenarios from './views/scenarios.js';
import * as reports from './views/reports.js';
import * as settings from './views/settings.js';

const PUBLIC = [
  ['/', 'Dashboard', dashboard], ['/prevention', 'Prevention', prevention],
  ['/advisories', 'Advisories', advisories], ['/report-site', 'Report a breeding site', siteReport],
];
const WORKER = [
  ['/records', 'Dengue records', records], ['/community', 'Community reports', community],
  ['/scenarios', 'Response scenarios', scenarios], ['/reports', 'Reports', reports], ['/settings', 'Thresholds and settings', settings],
];
const ROUTES = Object.fromEntries([...PUBLIC, ...WORKER].map(([path, title, view]) => [path, { title, view, worker: WORKER.some((w) => w[0] === path) }]));
ROUTES['/login'] = { title: 'Health worker login', view: login, worker: false };

const MARK = html`<svg viewBox="0 0 64 64" aria-hidden="true"><rect width="64" height="64" rx="12" fill="#fff" fill-opacity=".12"/><path d="M32 9C24 21 17 28 17 38a15 15 0 0 0 30 0C47 28 40 21 32 9z" fill="#fff"/><path d="M19 38h8l3-7 5 14 3-7h7" fill="none" stroke="#d03b3b" stroke-width="3.5" stroke-linecap="round" stroke-linejoin="round"/></svg>`;

function drawHeader() {
  const u = state.user;
  show($('#masthead'), html`<div class="wrap">
    <a class="brand" href="#/" aria-label="AedesAlert home">${MARK}<span><span class="brand-name">AedesAlert</span><span class="brand-tag">Dengue early warning for Philippine communities</span></span></a>
    <div class="controls no-print">
      <label for="area">Area</label>
      <select id="area">${state.localities.map((l) => html`<option value="${l.id}" ${l.id === state.locality ? 'selected' : ''}>${l.name}</option>`)}</select>
      <button class="btn" id="sound" aria-pressed="${isSoundOn()}" title="Turn alert sound on or off">Sound ${isSoundOn() ? 'on' : 'off'}</button>
      ${u.authorized ? '' : html`<a class="btn" href="#/login">Health worker login</a>`}
    </div></div>`);
  $('#area').addEventListener('change', (e) => { chooseLocality(e.target.value); document.dispatchEvent(new Event('area-changed')); });
  $('#sound').addEventListener('click', () => { setSound(!isSoundOn()); drawHeader(); $('#sound').focus(); });
}

function drawNav(path) {
  const link = ([p, title]) => html`<a href="#${p}" ${p === path ? 'aria-current="page"' : ''}>${title}</a>`;
  show($('#nav'), html`<div class="wrap">${PUBLIC.map(link)}</div>`);
  const wn = $('#worker-nav');
  wn.hidden = !state.user.authorized;
  if (state.user.authorized) {
    show(wn, html`<div class="wrap"><span class="who">${state.user.name}, health worker</span>${WORKER.map(link)}<a href="#/" id="logout">Log out</a></div>`);
    $('#logout').addEventListener('click', async (e) => {
      e.preventDefault();
      await api('/api/logout', { method: 'POST' }).catch(() => {});
      endSession('You have been logged out.');
    });
  }
}

function endSession(message) {
  state.user = { role: 'RESIDENT', name: 'Resident', authorized: false };
  resetAlerts();
  drawHeader();
  if (location.hash === '#/') route(); else location.hash = '#/';
  if (message) toast(message);
}

let routeToken = 0;   // a newer navigation makes any slower, older page load stop caring about its result

async function route() {
  const token = ++routeToken;
  let path = location.hash.slice(1).split('?')[0] || '/';
  let r = ROUTES[path] || ROUTES['/'];
  if (!ROUTES[path]) path = '/';
  if (r.worker && !state.user.authorized) { path = '/login'; r = ROUTES[path]; location.hash = '#/login'; }
  document.title = `${r.title} | AedesAlert`;
  drawNav(path);
  const main = $('#main');
  show(main, html`<div class="wrap" id="view"><p class="muted">Loading.</p></div>`);
  try {
    await r.view.render($('#view'), { go: (p) => { location.hash = '#' + p; }, refreshShell });
  } catch (e) {
    if (token !== routeToken) return;
    show($('#view'), html`<div class="notice bad" role="alert"><p><strong>This page could not load.</strong></p><p>${e.message}</p></div>`);
  }
  window.scrollTo(0, 0);
}

function refreshShell() { drawHeader(); drawNav(location.hash.slice(1) || '/'); }

function drawFooter() {
  show($('#footer'), html`<div class="wrap"><p>AedesAlert supports barangay health workers and residents. It does not replace medical advice. If someone has dengue warning signs, go to the nearest health facility right away.</p>
    <p>Population: PSA 2020 Census of Population and Housing. Case counts: Department of Health (DOH) morbidity weeks, or records entered by health workers. Weather: Open-Meteo. Prevention guidance: DOH and WHO.</p></div>`);
}

async function start() {
  drawFooter();
  try {
    const [me] = await Promise.all([api('/api/me'), loadLocalities()]);
    state.user = me;
  } catch (e) {
    show($('#main'), html`<div class="wrap"><div class="notice bad" role="alert"><p>${e.message}</p></div></div>`);
    return;
  }
  document.addEventListener('localities-changed', () => drawHeader());
  document.addEventListener('area-changed', () => { drawHeader(); route(); });
  document.addEventListener('session-expired', () => { toast('Your session ended. Please log in again.', true); endSession(); setTimeout(() => { location.hash = '#/login'; }, 0); });
  window.addEventListener('hashchange', route);
  drawHeader();
  await route();
  startAlerts();
}

start();
