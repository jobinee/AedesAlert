// Health worker: configurable outbreak thresholds, weather cut-offs and planning assumptions.
import { api, state, loadLocalities } from '../api.js';
import { html, show, $, toast, statusBadge } from '../util.js';
import { pushNow } from '../alerts.js';

const DEFAULTS = { alertSd: 2, epidemicSd: 3, baselineWeeks: 12, minBaselineWeeks: 6, minCases: 5, rainModerateMm: 20, rainHighMm: 50, householdSize: 4 };

const FIELDS = [
  ['Outbreak levels', [
    ['alertSd', 'Alert level (standard deviations above the recent average)', 0.5, 5, 0.1, 'Lower values raise alerts sooner but more often.'],
    ['epidemicSd', 'Epidemic level (standard deviations above the recent average)', 1, 8, 0.1, 'Must be higher than the Alert level.'],
    ['baselineWeeks', 'Weeks of history used as the usual range', 4, 52, 1, 'DOH-style comparisons often use the weeks just before the current one.'],
    ['minBaselineWeeks', 'Recorded weeks needed in that window before levels are set', 3, 52, 1, 'Weeks with no record are left out, not counted as zero. Until enough are recorded, an area stays at Normal.'],
    ['minCases', 'Fewest weekly cases that can trigger Alert or Epidemic', 0, 100, 1, 'Stops very small counts from raising alarms.'],
  ]],
  ['Weather risk', [
    ['rainModerateMm', 'Rain in 7 days counted as moderate (mm)', 1, 500, 1, 'Heavy rain leaves containers and puddles that breed mosquitoes.'],
    ['rainHighMm', 'Rain in 7 days counted as heavy (mm)', 2, 500, 1, 'Must be higher than the moderate level.'],
  ]],
  ['Planning', [['householdSize', 'Average people per household', 1, 10, 0.1, 'Used to turn population into households for scenario worker-days.']]],
];

export async function render(el) {
  const s = await api('/api/settings');
  show(el, html`
    <div class="page-head"><h1>Thresholds and settings</h1><p>These settings decide how Normal, Alert and Epidemic are assigned. Saving recalculates every area and may create new alerts.</p></div>
    <div class="grid">
      <section class="panel"><form id="settings-form" novalidate>
        ${FIELDS.map(([title, fields]) => html`<fieldset style="border:0;padding:0;margin:0 0 1rem"><legend><h2>${title}</h2></legend>
          ${fields.map(([key, label, min, max, step, help]) => html`<label class="field"><span>${label}</span><input name="${key}" type="number" min="${min}" max="${max}" step="${step}" value="${s[key]}" required><small>${help} Default: ${DEFAULTS[key]}.</small></label>`)}</fieldset>`)}
        <div class="actions"><button class="btn primary" type="submit">Save settings</button><button class="btn" type="button" id="reset">Restore defaults</button></div>
        <p class="notice bad" id="set-error" role="alert" hidden></p></form></section>
      <div>
        <section class="panel"><h2>How levels are set</h2>
          <p>For each week AedesAlert divides cases by population to get cases per 100,000 residents. It then averages that ratio over the previous ${s.baselineWeeks} weeks for the same area and measures how much it normally varies (the standard deviation).</p>
          <p>${statusBadge('ALERT')} starts at the average plus ${s.alertSd} standard deviations. ${statusBadge('EPIDEMIC')} starts at the average plus ${s.epidemicSd}. Everything below is ${statusBadge('NORMAL')}.</p></section>
        <section class="panel"><h2>Test the pop-up</h2><p>Check that the pop-up works on this device before an emergency.</p>
          <button class="btn" id="test">Send a test alert</button></section></div>
    </div>`);

  const form = $('#settings-form', el);
  $('#reset', el).addEventListener('click', () => Object.entries(DEFAULTS).forEach(([k, v]) => { form.elements[k].value = v; }));
  $('#test', el).addEventListener('click', async () => { const a = await api(`/api/alerts/test?locality=${state.locality}`, { method: 'POST' }); pushNow({ type: 'alert', ...a }); });
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const box = $('#set-error', el); box.hidden = true;
    try {
      await api('/api/settings', { method: 'PUT', body: Object.fromEntries(new FormData(form)) });
      await loadLocalities(); toast('Settings saved. Statuses were recalculated.'); await render(el);
    } catch (err) { box.textContent = err.message; box.hidden = false; }
  });
}