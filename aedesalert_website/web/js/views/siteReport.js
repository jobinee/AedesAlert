// Residents report stagnant water or a possible breeding site; health workers verify it later.
import { api, state } from '../api.js';
import { html, show, $ } from '../util.js';

export async function render(el) {
  show(el, html`
    <div class="page-head"><h1>Report a breeding site</h1><p>Tell your barangay health workers about stagnant water, discarded containers or clogged drains. They will check the report and update its status.</p></div>
    <div class="grid">
      <section class="panel" aria-labelledby="f"><h2 id="f">What did you see?</h2>
        <form id="site-form" novalidate>
          <label class="field"><span>Area</span><select name="locality">${state.localities.map((l) => html`<option value="${l.id}" ${l.id === state.locality ? 'selected' : ''}>${l.name}</option>`)}</select></label>
          <label class="field"><span>Where is it?</span><input name="location" maxlength="120" required autocomplete="off"><small>Street, purok or landmark, for example "beside the covered court, Purok 3".</small></label>
          <label class="field"><span>What is the problem?</span><textarea name="description" maxlength="500" required></textarea><small>For example: old tires holding rainwater, a clogged canal, an uncovered drum.</small></label>
          <label class="field"><span>Your contact number or name (optional)</span><input name="contact" maxlength="60" autocomplete="off"><small>Only health workers can see this. Leave it blank to report without it.</small></label>
          <div class="actions"><button class="btn primary" type="submit">Send report</button></div>
          <p class="notice bad" id="site-error" role="alert" hidden></p></form></section>
      <aside class="panel"><h2>Good to know</h2><p>Reports are reviewed by health workers, who mark each one as verified, resolved or rejected.</p><p>This form is not for emergencies. If someone is very sick, go to the nearest health facility.</p></aside>
    </div>`);

  $('#site-form', el).addEventListener('submit', async (e) => {
    e.preventDefault();
    const form = e.target, btn = form.querySelector('button');
    btn.disabled = true;
    try {
      const r = await api('/api/community-reports', { method: 'POST', body: Object.fromEntries(new FormData(form)) });
      show(el, html`<div class="panel"><h1>Report sent</h1><p>${r.message}</p><div class="actions"><a class="btn primary" href="#/">Back to dashboard</a><a class="btn" href="#/report-site" id="again">Send another report</a></div></div>`);
    } catch (err) {
      const box = $('#site-error', el); box.textContent = err.message; box.hidden = false; btn.disabled = false;
    }
  });
}
