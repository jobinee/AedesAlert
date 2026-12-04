// Health worker: response scenario analysis. Choose measures and coverage, see the simulated effect on cases and the resources needed.
import { api, state } from '../api.js';
import { html, show, $, $$, num, dec, when, statusBadge, STATUS, toast } from '../util.js';
import { mount, scenarioChart, scenarioLegend } from '../charts.js';

const EVIDENCE = { MODERATE: 'Evidence: moderate (trial data)', LOW: 'Evidence: limited', NOT_ESTIMATED: 'Effect not estimated' };
const ui = { picks: {}, horizon: 8 };   // remembered while the health worker moves between pages
const pct = (v) => `${dec(v * 100, v < 0.1 && v > 0 ? 1 : 0)}%`;

export async function render(el) {
  const [setup, saved] = await Promise.all([api(`/api/scenario/setup?locality=${state.locality}`), api('/api/scenarios')]);
  const area = state.localities.find((l) => l.id === state.locality);
  const name = (id) => state.localities.find((l) => l.id === id)?.name || id;
  const ivName = (id) => setup.interventions.find((i) => i.id === id)?.name.split(' (')[0] || id;

  show(el, html`
    <div class="page-head"><h1>Response scenarios for ${area.name}</h1>
      <p>Pick prevention measures and how much of the community they would reach. AedesAlert estimates how many cases each would prevent over the planning period, using published effect sizes, and what it would take to do it.</p></div>
    <div class="grid">
      <section class="panel" aria-labelledby="pick"><h2 id="pick">1. Choose measures</h2>
        <div class="actions" style="margin-bottom:1rem"><span id="hz-label" class="small muted">Planning period</span>
          <div class="seg" role="group" aria-labelledby="hz-label">${setup.horizons.map((h) => html`<button type="button" data-h="${h}" aria-pressed="${h === ui.horizon}">${h} weeks</button>`)}</div></div>
        ${setup.interventions.map((iv) => { const on = ui.picks[iv.id] != null; return html`
          <div class="iv ${on ? 'on' : ''}" data-id="${iv.id}">
            <div class="iv-head"><input type="checkbox" id="iv-${iv.id}" ${on ? 'checked' : ''}><label for="iv-${iv.id}">${iv.name}</label><span class="ev">${EVIDENCE[iv.evidence]}</span></div>
            <div class="iv-body"><p>${iv.description}</p>
              <p>${iv.estimated ? `Effect at full coverage: ${pct(iv.low)} to ${pct(iv.high)}, expected ${pct(iv.expected)}.` : 'Effect on cases: not estimated, because no study has measured one. No cases prevented are counted.'} Repeated every ${iv.roundEveryWeeks} weeks. About ${dec(iv.workerDaysPerHousehold, 2)} worker-days per household reached (planning placeholder).</p>
              <p class="small">Source: ${iv.source}</p></div>
            <div class="iv-cover" ${on ? '' : 'hidden'}><label><span class="small">Share of households reached</span><input type="range" min="5" max="100" step="5" value="${Math.round((ui.picks[iv.id] ?? setup.defaultCoverage) * 100)}" aria-label="Households reached by ${iv.name}"></label><output>${Math.round((ui.picks[iv.id] ?? setup.defaultCoverage) * 100)}%</output></div></div>`; })}
        <p class="small muted">${num(setup.households)} households in ${area.name}, from the population and an average of ${setup.householdSize} people per household. Change this under Thresholds and settings.</p></section>

      <section class="panel sticky" aria-labelledby="res" aria-live="polite"><h2 id="res">2. Expected result</h2><div id="result"><p class="muted">Calculating.</p></div></section>
    </div>
    <section class="panel" aria-labelledby="cmp"><h2 id="cmp">3. Compare strategies</h2><div id="compare"></div></section>

    <section class="panel" aria-labelledby="sv"><h2 id="sv">Saved scenarios</h2>
      ${saved.length ? html`<div class="scroll"><table class="data"><thead><tr><th>Name</th><th>Area</th><th>Measures</th><th class="r">Cases prevented</th><th class="r">Reduction</th><th class="r">Worker-days</th><th>Saved</th><th><span class="sr">Action</span></th></tr></thead><tbody>
        ${saved.map((s) => html`<tr><td>${s.name}<div class="small muted">${s.horizon} weeks, area was ${s.summary.status}</div></td><td>${name(s.locality)}</td>
          <td>${s.picks.map((p) => html`<div>${ivName(p.id)} ${Math.round(p.coverage * 100)}%</div>`)}</td>
          <td class="r">${num(Math.round(s.summary.averted))}<div class="small muted">${num(Math.round(s.summary.avertedLow))} to ${num(Math.round(s.summary.avertedHigh))}</div></td>
          <td class="r">${dec(s.summary.reductionPct, 1)}%</td><td class="r">${num(Math.round(s.summary.workerDays))}</td><td>${when(s.time)}</td>
          <td><button class="btn small danger rm-sc" data-id="${s.id}" aria-label="Delete scenario ${s.name}">Delete</button></td></tr>`)}</tbody></table></div>
        <p class="small muted">Worker-days use the planning placeholders above. Compare scenarios for the same area and period only.</p>` : html`<p class="empty">Nothing saved yet. Build a scenario above and save it to compare later or include it in a report.</p>`}</section>`);

  const result = $('#result', el);
  let timer;
  const picksNow = () => Object.entries(ui.picks).map(([id, coverage]) => ({ id, coverage }));
  const run = async () => {
    try {
      const r = await api('/api/scenario/run', { method: 'POST', body: { locality: state.locality, horizon: ui.horizon, picks: picksNow() } });
      if (result.isConnected) draw(r, setup);   // the person may have left the page while this was calculating
    } catch (err) { show(result, html`<div class="notice bad" role="alert"><p>${err.message}</p></div>`); }
  };
  const later = () => { clearTimeout(timer); timer = setTimeout(run, 200); };

  $$('.seg button', el).forEach((b) => b.addEventListener('click', () => { ui.horizon = +b.dataset.h; $$('.seg button', el).forEach((x) => x.setAttribute('aria-pressed', x === b)); later(); }));
  $$('.iv', el).forEach((card) => {
    const id = card.dataset.id, box = $('input[type=checkbox]', card), slider = $('input[type=range]', card), out = $('output', card);
    box.addEventListener('change', () => {
      if (box.checked) ui.picks[id] = slider.value / 100; else delete ui.picks[id];
      card.classList.toggle('on', box.checked); $('.iv-cover', card).hidden = !box.checked; later();
    });
    slider.addEventListener('input', () => { out.textContent = slider.value + '%'; if (ui.picks[id] != null) { ui.picks[id] = slider.value / 100; later(); } });
  });
  $$('.rm-sc', el).forEach((b) => b.addEventListener('click', async () => {
    if (!confirm('Delete this saved scenario?')) return;
    await api(`/api/scenarios/${b.dataset.id}`, { method: 'DELETE' }); toast('Scenario deleted.'); render(el);
  }));
  run();

  function draw(r, setup) {
    const x = r.result, e = x.expected, none = !x.lines.length;
    show(result, html`
      <p class="small muted">${area.name} is at ${r.statusLabel} level now. Over the next ${x.horizon} weeks, about ${num(Math.round(x.baselineTotal))} cases are expected with no action.</p>
      ${none ? html`<div class="notice"><p>Choose at least one measure on the left to see its effect. The table below already compares every measure on its own at ${Math.round(r.referenceCoverage * 100)}% coverage.</p></div>` : html`
      <div class="kpis"><div><b>${num(Math.round(e.averted))}</b><span>cases prevented, expected. Plausible range ${num(Math.round(x.low.averted))} to ${num(Math.round(x.high.averted))}</span></div>
        <div><b>${dec(e.reductionPct, 1)}%</b><span>fewer cases than with no action</span></div>
        <div><b>${num(Math.round(x.workerDays))}</b><span>worker-days needed${x.workerDaysPerCaseAverted ? `, ${dec(x.workerDaysPerCaseAverted, 1)} per case prevented` : ''}</span></div></div>`}
      <h3>Expected weekly cases</h3>${scenarioLegend}<div class="chart" id="sc-chart"></div>
      <details><summary>View as a table</summary><div class="scroll"><table class="data"><thead><tr><th>Week</th><th class="r">No action</th><th class="r">With measures</th></tr></thead><tbody>${x.baseline.map((b, i) => html`<tr><td>Week ${i + 1}</td><td class="r">${num(Math.round(b))}</td><td class="r">${num(Math.round(x.projected[i]))}</td></tr>`)}</tbody></table></div></details>
      ${x.notes.map((n) => html`<div class="notice warn"><p>${n}</p></div>`)}
      <details><summary>How this is calculated</summary>
        <p>For each week, projected cases = baseline cases × (1 − effect of each measure). A measure's effect = its published reduction at full coverage × how much of the community it reaches × a ramp-up factor, because clean-ups and traps take weeks to work. The calculation is repeated with the low, expected and high ends of each published range to give the plausible range.</p>
        <p>${setup.projectionNote}</p>
        <p>Worker-days are planning placeholders per household reached, not DOH figures. Peso costs are not shown, because there are no published local unit prices and a placeholder price would give a misleading budget. Fogging has no measured effect on cases, so it counts no cases prevented.</p></details>
      ${none ? '' : html`<form id="save-form" class="no-print" style="margin-top:1rem"><div class="actions"><label class="field" style="margin:0;flex:1 1 14rem"><span>Save this scenario as</span><input name="name" maxlength="60" required placeholder="For example, Clean-up and larviciding"></label><button class="btn primary" type="submit" style="align-self:flex-end">Save scenario</button></div></form>`}`);
    show($('#compare', el), html`<p class="small muted">Single measures are shown alone at ${Math.round(r.referenceCoverage * 100)}% coverage, so they can be compared like with like.${none ? '' : ' Your selection is listed first.'}</p>
      <div class="scroll" style="max-height:none"><table class="data"><thead><tr><th>Strategy</th><th class="r">Cases prevented</th><th class="r">Reduction</th><th class="r">Worker-days</th><th class="r">Worker-days per case prevented</th></tr></thead><tbody>
        ${[...x.strategies].sort((a, b) => (a.name === 'Your selection' ? -1 : b.name === 'Your selection' ? 1 : (b.estimated - a.estimated) || b.averted - a.averted)).map((s) => html`<tr class="${s.name === 'Your selection' ? 'sel' : ''}"><td>${s.name}</td>${s.estimated ? html`<td class="r">${num(Math.round(s.averted))}</td><td class="r">${dec(s.reductionPct, 1)}%</td>` : html`<td class="r" colspan="2">Not estimated</td>`}<td class="r">${num(Math.round(s.workerDays))}</td><td class="r">${s.workerDaysPerCaseAverted ? dec(s.workerDaysPerCaseAverted, 1) : 'n/a'}</td></tr>`)}</tbody></table></div>`);
    mount($('#sc-chart', el), scenarioChart(x.baseline, x.projected));
    const form = $('#save-form', el);
    if (form) form.addEventListener('submit', async (ev) => {
      ev.preventDefault();
      try { await api('/api/scenarios', { method: 'POST', body: { name: form.elements.name.value, locality: state.locality, horizon: ui.horizon, picks: picksNow() } }); toast('Scenario saved.'); render(el); }
      catch (err) { toast(err.message, true); }
    });
  }
}