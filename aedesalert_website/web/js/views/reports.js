// Health worker: a printable situation report (trends, history, alerts, weather, scenarios). Print to PDF from the browser.
import { api, state } from '../api.js';
import { html, show, $, num, dec, when, statusBadge, levelBadge, STATUS } from '../util.js';
import { mount, caseChart, caseLegend, caseTable } from '../charts.js';

export async function render(el) {
  const r = await api(`/api/report?locality=${state.locality}`);
  const area = r.locality, latest = r.latest, w = r.weather;
  const name = (id) => state.localities.find((l) => l.id === id)?.name || id;
  if (!latest) { show(el, html`<div class="empty"><h1>Reports</h1><p>There are no dengue records for ${area.name} yet, so there is nothing to report.</p><a class="btn primary" href="#/records">Add dengue records</a></div>`); return; }
  const t = r.trend, recent = r.series.slice(-26);

  show(el, html`
    <div class="page-head no-print"><h1>Reports</h1><p>A situation report for ${area.name}. Use Print, then choose Save as PDF, to keep or share a copy.</p>
      <div class="actions"><button class="btn primary" id="print">Print or save as PDF</button><a class="btn" href="/api/records/export?locality=${area.id}">Download records (CSV)</a></div></div>

    <article class="panel report-sheet">
      <h1>Dengue situation report: ${area.name}</h1>
      <p class="muted">Prepared ${when(r.generatedAt)} by ${r.preparedBy}. Data up to ${latest.label}. Population ${num(area.population)} (${area.level}).</p>

      <h2>Current status</h2>
      <p>${statusBadge(latest.status)} ${latest.cases} cases in ${latest.label}, which is ${dec(latest.per100k, 2)} per 100,000 residents (about 1 in ${num(latest.oneIn)}). ${t.weekChangePct == null ? 'The previous week has no record, so the weekly change is not shown' : `Cases changed ${t.weekChangePct > 0 ? '+' : ''}${dec(t.weekChangePct, 1)}% from the previous week`}${t.consecutiveRises > 1 ? ` and have risen for ${t.consecutiveRises} weeks in a row` : ''}. ${t.direction === 'UNKNOWN' ? 'The trend cannot be judged because some of the last 6 weeks have no record.' : `The trend is ${t.direction.toLowerCase()}.`}</p>
      <p class="small muted">Levels used: Alert from ${r.rules.alertSd} and Epidemic from ${r.rules.epidemicSd} standard deviations above the average of the previous ${r.rules.baselineWeeks} weeks. ${latest.alertThreshold != null ? `This week: Alert from ${dec(latest.alertThreshold, 2)}, Epidemic from ${dec(latest.epidemicThreshold, 2)} per 100,000, based on ${latest.baselineUsed} of the previous ${latest.baselineWindow} weeks.` : `There was not yet enough history to set levels (${latest.baselineUsed} of the previous ${latest.baselineWindow} weeks recorded).`} Weeks with no record are left out, never counted as zero.</p>

      <h2>Trend</h2>${caseLegend}<div class="chart" id="r-chart"></div>
      <div class="scroll">${caseTable(r.series.slice(-12))}</div>
      <p class="small muted">The table shows the latest 12 weeks.</p>

      <h2>Alerts issued</h2>
      ${r.alerts.length ? html`<table class="data"><thead><tr><th>When</th><th>Type</th><th>Alert</th></tr></thead><tbody>${r.alerts.map((a) => html`<tr><td>${when(a.time)}</td><td>${levelBadge(a.level)}</td><td><strong>${a.title}</strong><br>${a.message}</td></tr>`)}</tbody></table>` : html`<p class="muted">No system alerts have been issued for this area.</p>`}

      <h2>Weather summary</h2>
      ${w.available ? html`<p>Breeding risk is <strong>${w.risk.toLowerCase()}</strong>. Rain in the last 7 days: ${dec(w.rain7d, 0)} mm. Average temperature: ${dec(w.avgTemp7d, 1)} °C. Humidity now: ${dec(w.humidity, 0)}%.</p><ul>${w.reasons.map((x) => html`<li>${x}</li>`)}</ul>` : html`<p class="muted">${w.message}</p>`}

      <h2>Community reports</h2>
      <p>${Object.entries(r.communityReports).map(([k, v]) => `${v} ${{ PENDING: 'waiting', VERIFIED: 'verified', RESOLVED: 'resolved', REJECTED: 'rejected' }[k]}`).join(', ')}.</p>

      <h2>Scenario comparison</h2>
      ${r.scenarios.length ? html`<table class="data"><thead><tr><th>Scenario</th><th>Period</th><th class="r">Cases prevented (range)</th><th class="r">Reduction</th><th class="r">Worker-days</th></tr></thead><tbody>
        ${r.scenarios.map((s) => html`<tr><td>${s.name}</td><td>${s.horizon} weeks</td><td class="r">${num(Math.round(s.summary.averted))} (${num(Math.round(s.summary.avertedLow))} to ${num(Math.round(s.summary.avertedHigh))})</td><td class="r">${dec(s.summary.reductionPct, 1)}%</td><td class="r">${num(Math.round(s.summary.workerDays))}</td></tr>`)}</tbody></table>
        <p class="small muted">Worker-days use planning placeholders and effects come from published studies. They are planning estimates, not forecasts.</p>` : html`<p class="muted">No scenarios have been saved for this area. Build and save one under Response scenarios.</p>`}

      <h2>Advisories published</h2>
      ${r.advisories.length ? html`<ul>${r.advisories.map((a) => html`<li><strong>${a.title}</strong> (${when(a.time)}). ${a.message}</li>`)}</ul>` : html`<p class="muted">None.</p>`}

      <h2>Historical records</h2>
      <div class="scroll" style="max-height:none"><table class="data"><thead><tr><th>Week</th><th class="r">Cases</th><th class="r">Per 100,000</th><th>Status</th></tr></thead><tbody>
        ${[...r.series].reverse().map((p) => html`<tr><td>${p.label}</td><td class="r">${num(p.cases)}</td><td class="r">${dec(p.per100k, 2)}</td><td>${STATUS[p.status].shape} ${STATUS[p.status].label}</td></tr>`)}</tbody></table></div>
      ${r.dataQuality.length ? html`<h2>Data quality notes</h2><ul>${r.dataQuality.map((x) => html`<li>${x}</li>`)}</ul>` : ''}
    </article>`);

  mount($('#r-chart', el), caseChart(recent));
  $('#print', el).addEventListener('click', () => window.print());
}
