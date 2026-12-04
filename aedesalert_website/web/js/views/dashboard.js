// Resident dashboard: current dengue status, environmental conditions and announcements for one area.
import { api, state, chooseLocality, loadLocalities } from '../api.js';
import { html, show, $, $$, STATUS, statusBadge, levelBadge, num, dec, when } from '../util.js';
import { mount, caseChart, caseLegend, caseTable, ruler } from '../charts.js';

const LEDE = {
  NORMAL: 'Cases are within the usual range for this area. Keep up the weekly clean-up of water containers.',
  ALERT: 'Cases are higher than usual for this area. Search for and remove breeding sites around your home and see a doctor early if you have a fever.',
  EPIDEMIC: 'Cases are far above the usual range. Remove breeding sites now, protect yourself from bites, and go to a health facility early if you have a fever.',
};
const RISK = { LOW: ['normal', 'Low', '\u25CF'], MODERATE: ['alert', 'Moderate', '\u25B2'], HIGH: ['epidemic', 'High', '\u25C6'] };

// National emergency hotlines, checked against DILG (Unified 911) and the Philippine Red Cross in December 2026.
const HOTLINES = [
  ['911', 'Unified 911 Emergency Hotline', 'Police, fire, medical and rescue, nationwide. Free to call.'],
  ['143', 'Philippine Red Cross', 'Ambulance and emergency medical help, 24/7. Toll-free.'],
];

export async function render(el) {
  const [d] = await Promise.all([api(`/api/dashboard?locality=${state.locality}`), loadLocalities()]);
  const area = d.locality, latest = d.latest;
  if (!latest) {
    show(el, html`<div class="empty"><h1>${area.name}</h1><p>No dengue records have been entered for this area yet.</p>${state.user.authorized ? html`<a class="btn primary" href="#/records">Add dengue records</a>` : ''}</div>${hotlinesPanel()}`);
    return;
  }
  const s = STATUS[latest.status], t = d.trend;
  const trendText = t.direction === 'RISING' ? (t.consecutiveRises > 1 ? `Rising for ${t.consecutiveRises} weeks` : 'Rising')
    : t.direction === 'FALLING' ? 'Falling' : t.direction === 'UNKNOWN' ? 'Not enough consecutive weeks' : 'Steady';
  const gapsNow = t.missingRecentWeeks > 0 || !latest.complete;

  show(el, html`
    ${d.weeksBehind >= 2 ? html`<div class="notice warn"><p><strong>These figures may be out of date.</strong> The newest record is ${latest.label}, and the current week is ${d.currentWeek}. Health workers can add newer counts under Dengue records.</p></div>` : ''}
    ${gapsNow ? html`<div class="notice warn"><p><strong>Some recent weeks have no record.</strong> ${t.missingRecentWeeks > 0 ? `${t.missingRecentWeeks} of the last 6 morbidity weeks are missing. ` : ''}Missing weeks are left out of the calculations, never counted as zero, and changes are only compared between consecutive weeks. The status below uses ${latest.baselineUsed} of the previous ${latest.baselineWindow} weeks.</p></div>` : ''}
    <section class="hero s-${s.css}" aria-labelledby="hero-title">
      <div class="hero-top"><span>${area.name}, ${latest.label}</span>${statusBadge(latest.status)}</div>
      <h1 id="hero-title">${area.name} is at ${s.label} level</h1>
      <p class="hero-lede">${LEDE[latest.status]}</p>
      ${ruler(latest, d.rules)}
      <dl class="facts">
        <div><dt>Cases reported</dt><dd>${num(latest.cases)}</dd></div>
        <div><dt>Cases per 100,000 residents</dt><dd>${dec(latest.per100k, 2)}<small>About 1 in ${num(latest.oneIn)} people</small></dd></div>
        <div><dt>Change from last week</dt><dd>${t.weekChangePct == null ? html`Not available<small>The previous week has no record</small>` : `${t.weekChangePct > 0 ? '+' : ''}${dec(t.weekChangePct, 1)}%`}</dd></div>
        <div><dt>Direction</dt><dd>${trendText}</dd></div>
      </dl>
      <details class="how"><summary>How this status was worked out</summary>
        <p><strong>Step 1, the ratio.</strong> ${num(latest.cases)} cases divided by ${num(area.population)} residents, times 100,000, gives ${dec(latest.per100k, 2)} cases per 100,000. Using a ratio lets areas of different sizes be compared fairly.</p>
        <p><strong>Step 2, the comparison.</strong> The ratio is compared with the same area's average over the previous ${d.rules.baselineWeeks} morbidity weeks. Weeks with no record are left out, not counted as zero; this week's levels use ${latest.baselineUsed} recorded weeks. Alert starts ${d.rules.alertSd} standard deviations above that average and Epidemic starts ${d.rules.epidemicSd}. An area with fewer than ${d.rules.minCases} cases in a week stays at Normal because very small counts swing widely.</p>
        <p class="muted">Health workers can change these levels under Thresholds and settings.</p></details>
    </section>

    <div class="grid">
      <div class="stack">
      <section class="panel" aria-labelledby="chart-title">
        <h2 id="chart-title">Weekly cases per 100,000 residents</h2>
        ${caseLegend}
        <div class="chart" id="case-chart"></div>
        <p class="small muted">Horizontal axis: morbidity week, Sunday to Saturday. Bars above the Alert line are marked.</p>
        <details><summary>View as a table</summary><div class="scroll">${caseTable(d.series)}</div></details>
      </section>
    <section class="panel" aria-labelledby="all-title"><h2 id="all-title">All areas</h2>
      <div class="scroll"><table class="data"><thead><tr><th>Area</th><th class="hide-sm">Latest week</th><th class="r">Cases</th><th class="r">Per 100,000</th><th>Status</th></tr></thead><tbody>
        ${state.localities.map((l) => html`<tr class="${l.id === state.locality ? 'sel' : ''}"><td><button class="btn quiet small pick" data-id="${l.id}">${l.name}</button></td><td class="hide-sm">${l.week}</td><td class="r">${num(l.cases)}</td><td class="r">${dec(l.per100k, 2)}</td><td>${statusBadge(l.status)}</td></tr>`)}
      </tbody></table></div>
      <p class="small muted" style="margin-top:.8rem">Each area is judged against its own recent weeks, so a larger ratio does not always mean a higher status.</p>
    </section>
      </div>
      <div class="stack">
        ${weatherPanel(d.weather)}
        <section class="panel" aria-labelledby="ann-title"><h2 id="ann-title">Announcements</h2>
          ${d.advisories.length ? html`<ul class="cards">${d.advisories.map(advisory)}</ul><p style="margin-top:.8rem"><a href="#/advisories">All advisories</a></p>` : html`<p class="muted">No announcements yet for ${area.name}.</p>`}
        </section>
      </div>
    </div>

    ${/estimate/i.test(d.source) ? html`<div class="notice"><p><strong>About these counts.</strong> Weekly counts shown here are estimates scaled to the Department of Health's published regional totals. Health workers should replace them with official counts from their city or municipal health office using Dengue records, then import.</p></div>` : ''}

    ${hotlinesPanel()}`);

  mount($('#case-chart', el), caseChart(d.series));
  $$('.pick', el).forEach((b) => b.addEventListener('click', () => { chooseLocality(b.dataset.id); document.dispatchEvent(new Event('area-changed')); }));
}

function hotlinesPanel() {
  return html`<section class="panel hotlines" aria-labelledby="hot-title"><h2 id="hot-title">Emergency hotlines</h2>
    <ul class="hotline-list">${HOTLINES.map(([num, name, what]) => html`<li><a class="hotline" href="tel:${num}" aria-label="Call ${num}, ${name}">
      <span class="hotline-num">${num}</span><span class="hotline-text"><strong>${name}</strong><span class="small muted">${what}</span></span></a></li>`)}</ul>
    <p class="small">Severe stomach pain, vomiting that does not stop, bleeding, or unusual sleepiness are dengue warning signs: go to the nearest hospital right away. <a href="#/prevention">See all warning signs</a>.</p>
    <p class="small muted" style="margin-bottom:0">Sources: Department of the Interior and Local Government (Unified 911) and Philippine Red Cross, checked December 2026.</p></section>`;
}

function weatherPanel(w) {
  if (!w.available) return html`<section class="panel"><h2>Weather and breeding risk</h2><p class="muted">${w.message}</p></section>`;
  const [css, label, shape] = RISK[w.risk];
  return html`<section class="panel" aria-labelledby="wx-title"><h2 id="wx-title">Weather and breeding risk</h2>
    <p><span class="badge s-${css}"><span aria-hidden="true">${shape}</span> ${label} mosquito breeding risk</span></p>
    <dl class="kv">
      <dt>Temperature now</dt><dd>${dec(w.temperature, 1)} °C</dd>
      <dt>Humidity now</dt><dd>${dec(w.humidity, 0)}%</dd>
      <dt>Rain, last 7 days</dt><dd>${dec(w.rain7d, 0)} mm</dd>
      <dt>Average temperature, 7 days</dt><dd>${dec(w.avgTemp7d, 1)} °C</dd></dl>
    <ul class="small" style="padding-left:1.1rem">${w.reasons.map((r) => html`<li>${r}</li>`)}</ul>
    <p class="small muted">${w.stale ? w.message + ' ' : ''}Updated ${when(w.fetchedAt)}.</p></section>`;
}

export const advisory = (a) => html`<li class="card s-${a.level === 'CRITICAL' ? 'epidemic' : a.level === 'WARNING' ? 'alert' : 'normal'}">
  <div class="card-meta">${levelBadge(a.level)}<span>${when(a.time)}</span></div><h3>${a.title}</h3><p>${a.message}</p><p class="small muted">From ${a.author}</p></li>`;