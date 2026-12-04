// Health worker: manage weekly dengue records (CSV import, manual entry, validation, deletion, export).
import { api, state, loadLocalities } from '../api.js';
import { html, show, $, $$, num, dec, STATUS, statusBadge, toast } from '../util.js';
import { missingNote } from '../charts.js';

const TEMPLATE = 'locality,year,week,cases,source\ncavite,2026,42,415,Municipal Health Office\n';

function weekRange(year, week) {
  const d = new Date(Date.UTC(year, 0, 1));
  while (d.getUTCDay() !== 0) d.setUTCDate(d.getUTCDate() + 1);   // MW 1 starts on the first Sunday of the year
  d.setUTCDate(d.getUTCDate() + (week - 1) * 7);
  const end = new Date(d); end.setUTCDate(end.getUTCDate() + 6);
  const f = (x) => x.toLocaleDateString('en-PH', { month: 'short', day: 'numeric', timeZone: 'UTC' });
  return `${f(d)} to ${f(end)}, ${end.getUTCFullYear()}`;
}

export async function render(el, ctx, lastResult = null) {
  const d = await api(`/api/records?locality=${state.locality}`);
  const area = d.locality, rows = [...d.series].reverse(), thisYear = new Date().getFullYear();
  const ids = state.localities.map((l) => l.id).join(', ');

  show(el, html`
    <div class="page-head"><h1>Dengue records for ${area.name}</h1>
      <p>${rows.length} weeks recorded${rows.length ? `, newest ${rows[0].label}` : ''}${d.sources.length ? `. Source: ${d.sources.join(', ')}` : ''}. Population ${num(area.population)}. Every change is checked before it is saved, then the outbreak status and alerts are updated.</p></div>
    ${d.warnings.length ? html`<div class="notice warn"><p><strong>Gaps in the records</strong></p><ul>${d.warnings.map((w) => html`<li>${w}</li>`)}</ul></div>` : ''}

    <div class="grid even">
      <section class="panel" aria-labelledby="imp"><h2 id="imp">Import weekly counts</h2>
        <p class="small muted">Use a CSV file with the columns <code>locality, year, week, cases, source</code>. Area names must be one of: ${ids}. The week is the DOH morbidity week (Sunday to Saturday).</p>
        <label class="field"><span>Choose a CSV file</span><input type="file" id="csv-file" accept=".csv,text/csv"></label>
        <label class="field"><span>Or paste the rows here</span><textarea id="csv-text" spellcheck="false" placeholder="${TEMPLATE.split('\n')[0]}"></textarea></label>
        <label class="check"><input type="checkbox" id="csv-replace"><span>Replace weeks that are already recorded</span></label>
        <div class="actions"><button class="btn" id="csv-check">Check only</button><button class="btn primary" id="csv-import">Import valid rows</button><button class="btn quiet" id="csv-template">Download template</button></div>
        <div id="csv-result" aria-live="polite">${lastResult ? resultBox(lastResult) : ''}</div></section>

      <section class="panel" aria-labelledby="one"><h2 id="one">Add or correct one week</h2>
        <form id="one-form" novalidate>
          <div class="row tight"><label class="field"><span>Year</span><input name="year" type="number" value="${thisYear}" min="2000" max="${thisYear}" required></label>
            <label class="field"><span>Morbidity week</span><input name="week" type="number" min="1" max="53" required></label>
            <label class="field"><span>Cases</span><input name="cases" type="number" min="0" required></label></div>
          <p class="small muted" id="week-preview" aria-live="polite">Enter a week number to see its dates.</p>
          <label class="check"><input type="checkbox" name="replace" checked><span>Replace this week if it is already recorded</span></label>
          <div class="actions"><button class="btn primary" type="submit">Save week</button></div>
          <p class="notice bad" id="one-error" role="alert" hidden></p></form>
        <details><summary>Add a new area</summary>
          <form id="area-form" novalidate>
            <label class="field"><span>Name</span><input name="name" maxlength="60" required></label>
            <div class="row"><label class="field"><span>Type</span><select name="level"><option>Barangay</option><option>Municipality</option><option>City</option><option>Province</option></select></label>
              <label class="field"><span>Population</span><input name="population" type="number" min="1" required></label></div>
            <div class="row"><label class="field"><span>Latitude</span><input name="latitude" type="number" step="any" required></label><label class="field"><span>Longitude</span><input name="longitude" type="number" step="any" required></label></div>
            <p class="small muted">Latitude and longitude are used to fetch the weather. Copy them from any map application.</p>
            <div class="actions"><button class="btn" type="submit">Add area</button></div><p class="notice bad" id="area-error" role="alert" hidden></p></form></details>
      </section>
    </div>

    <section class="panel" aria-labelledby="hist"><div class="actions" style="justify-content:space-between"><h2 id="hist">Recorded weeks</h2>
      ${rows.length ? html`<a class="btn small no-print" href="/api/records/export?locality=${area.id}">Download CSV</a>` : ''}</div>
      ${rows.length ? html`<div class="scroll"><table class="data"><thead><tr><th>Week</th><th class="r">Cases</th><th class="r">Per 100,000</th><th>Status</th><th><span class="sr">Action</span></th></tr></thead><tbody>
        ${rows.map((r) => html`<tr><td>${r.label}${missingNote(r)}</td><td class="r">${num(r.cases)}</td><td class="r">${dec(r.per100k, 2)}</td><td>${statusBadge(r.status)}</td>
          <td><button class="btn small danger del" data-y="${r.year}" data-w="${r.week}" aria-label="Delete ${r.label}">Delete</button></td></tr>`)}</tbody></table></div>` : html`<p class="empty">No weeks recorded for this area yet. Import a CSV or add a week above.</p>`}</section>`);

  const text = $('#csv-text', el);
  $('#csv-file', el).addEventListener('change', async (e) => { const f = e.target.files[0]; if (f) text.value = await f.text(); });
  $('#csv-template', el).addEventListener('click', () => {
    const a = Object.assign(document.createElement('a'), { href: URL.createObjectURL(new Blob([TEMPLATE], { type: 'text/csv' })), download: 'aedesalert-template.csv' });
    a.click(); URL.revokeObjectURL(a.href);
  });
  const run = async (dryRun) => {
    if (!text.value.trim()) { toast('Choose a file or paste some rows first.', true); return; }
    try {
      const r = await api('/api/records/import', { method: 'POST', body: { csv: text.value, replace: $('#csv-replace', el).checked, dryRun } });
      if (dryRun) $('#csv-result', el).innerHTML = resultBox(r).text;
      else { await loadLocalities(); toast(`${r.accepted} week(s) saved.`); await render(el, ctx, r); }
    } catch (err) { toast(err.message, true); }
  };
  $('#csv-check', el).addEventListener('click', () => run(true));
  $('#csv-import', el).addEventListener('click', () => run(false));

  const one = $('#one-form', el), preview = $('#week-preview', el);
  const showWeek = () => { const y = +one.year.value, w = +one.week.value; preview.textContent = w >= 1 && w <= 53 && y ? `Morbidity week ${w} of ${y} runs ${weekRange(y, w)}.` : 'Enter a week number from 1 to 53 to see its dates.'; };
  one.addEventListener('input', showWeek);
  one.addEventListener('submit', async (e) => {
    e.preventDefault();
    const box = $('#one-error', el); box.hidden = true;
    try {
      await api('/api/records', { method: 'POST', body: { locality: state.locality, year: one.year.value, week: one.week.value, cases: one.cases.value, replace: one.replace.checked } });
      await loadLocalities(); toast('Week saved.'); await render(el, ctx);
    } catch (err) { box.textContent = err.message; box.hidden = false; }
  });

  $$('.del', el).forEach((b) => b.addEventListener('click', async () => {
    if (!confirm(`Delete ${b.getAttribute('aria-label').replace('Delete ', '')} for ${area.name}? This cannot be undone.`)) return;
    try { await api(`/api/records?locality=${area.id}&year=${b.dataset.y}&week=${b.dataset.w}`, { method: 'DELETE' }); await loadLocalities(); toast('Week deleted.'); await render(el, ctx); }
    catch (err) { toast(err.message, true); }
  }));

  $('#area-form', el).addEventListener('submit', async (e) => {
    e.preventDefault();
    const f = e.target, box = $('#area-error', el); box.hidden = true;
    try {
      const made = await api('/api/localities', { method: 'POST', body: Object.fromEntries(new FormData(f)) });
      state.locality = made.id; await loadLocalities(); toast(`${made.name} added. Now add its weekly counts.`); await render(el, ctx);
    } catch (err) { box.textContent = err.message; box.hidden = false; }
  });
}

function resultBox(r) {
  const ok = r.rejected === 0;
  return html`<div class="notice ${ok ? '' : 'warn'}" style="margin-top:1rem"><p><strong>${r.dryRun ? 'Check complete, nothing saved yet.' : 'Import complete.'}</strong>
    ${num(r.total)} row(s) read: ${num(r.accepted)} ${r.dryRun ? 'can be imported' : 'saved'}${r.replaced ? ` (${r.replaced} replacing existing weeks)` : ''}, ${num(r.rejected)} rejected.</p></div>
    ${r.issues.length ? html`<div class="scroll"><table class="data"><thead><tr><th>Line</th><th>Result</th><th>What to fix</th></tr></thead><tbody>${r.issues.map((i) => html`<tr><td>${i.line}</td><td>${i.level === 'ERROR' ? '◆ Rejected' : '▲ Check'}</td><td>${i.message}</td></tr>`)}</tbody></table></div>` : ''}`;
}
