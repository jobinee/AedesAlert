// Advisories for everyone. Health workers also see system alerts and a form to publish advisories.
import { api, state } from '../api.js';
import { html, show, $, $$, levelBadge, LEVEL, when, toast } from '../util.js';
import { pushNow } from '../alerts.js';
import { advisory } from './dashboard.js';

export async function render(el) {
  const worker = state.user.authorized;
  const [list, alerts] = await Promise.all([api(`/api/advisories?locality=${state.locality}`), worker ? api('/api/alerts') : []]);
  const name = (id) => state.localities.find((l) => l.id === id)?.name || 'All areas';

  show(el, html`
    <div class="page-head"><h1>Advisories</h1><p>Announcements from your barangay health workers for ${name(state.locality)}. New ones also appear as a pop-up with a sound.</p></div>
    ${worker ? html`
    <div class="grid">
      <section class="panel" aria-labelledby="pub"><h2 id="pub">Publish an advisory</h2>
        <form id="pub-form" novalidate>
          <div class="row">
            <label class="field"><span>Send to</span><select name="locality"><option value="${state.locality}">${name(state.locality)}</option><option value="all">All areas</option></select></label>
            <label class="field"><span>Type</span><select name="level">${Object.entries(LEVEL).map(([k, v]) => html`<option value="${k}">${v.label}</option>`)}</select></label></div>
          <label class="field"><span>Title</span><input name="title" maxlength="100" required></label>
          <label class="field"><span>Message</span><textarea name="message" maxlength="600" required></textarea><small>10 to 600 characters. Say what is happening and what residents should do.</small></label>
          <div class="actions"><button class="btn primary" type="submit">Publish advisory</button></div>
          <p class="notice bad" id="pub-error" role="alert" hidden></p></form></section>
      <section class="panel" aria-labelledby="sys"><h2 id="sys">System alerts</h2>
        <p class="small muted">Created automatically when status changes, cases rise two weeks in a row, or weather strongly favours breeding. Only health workers see these.</p>
        <div class="actions no-print"><button class="btn small" id="evaluate">Check for new alerts</button><button class="btn small" id="test">Send a test alert</button></div>
        ${alerts.length ? html`<ul class="cards" style="margin-top:1rem">${alerts.slice(0, 8).map((a, i) => html`<li class="card s-${LEVEL[a.level].css}"><div class="card-meta">${levelBadge(a.level)}<span>${name(a.locality)}</span><span>${when(a.time)}</span></div><h3>${a.title}</h3><p class="small">${a.message}</p><button class="btn small use" data-i="${i}">Use as advisory</button></li>`)}</ul>` : html`<p class="empty" style="margin-top:1rem">No system alerts yet.</p>`}</section></div>` : ''}
    <section class="panel" aria-labelledby="pubd"><h2 id="pubd">Published advisories</h2>
      ${list.length ? html`<ul class="cards">${list.map((a) => html`${advisory(a)}`)}</ul>` : html`<p class="empty">No advisories have been published for ${name(state.locality)}.</p>`}
      ${worker && list.length ? html`<details><summary>Remove an advisory</summary><ul class="cards" style="margin-top:.6rem">${list.map((a) => html`<li class="card"><strong>${a.title}</strong><div><button class="btn small danger rm" data-id="${a.id}">Remove</button></div></li>`)}</ul></details>` : ''}</section>`);

  if (!worker) return;
  const form = $('#pub-form', el);
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const f = Object.fromEntries(new FormData(form));
    try {
      await api('/api/advisories', { method: 'POST', body: f });
      toast('Advisory published. Residents will see it within seconds.');
      render(el);
    } catch (err) { const box = $('#pub-error', el); box.textContent = err.message; box.hidden = false; }
  });
  $('#evaluate', el).addEventListener('click', async () => { const r = await api('/api/alerts/evaluate', { method: 'POST' }); toast(r.created ? `${r.created} new alert(s) created.` : 'No new alerts. Everything is already up to date.'); render(el); });
  $('#test', el).addEventListener('click', async () => { const a = await api(`/api/alerts/test?locality=${state.locality}`, { method: 'POST' }); pushNow({ type: 'alert', ...a }); });
  $$('.use', el).forEach((b) => b.addEventListener('click', () => {
    const a = alerts[Number(b.dataset.i)];
    const f = form.elements;   // form.title would be the form's own title attribute, so use elements
    f.title.value = a.title; f.message.value = a.message; f.level.value = a.level;
    if (a.locality === state.locality) f.locality.value = a.locality;
    form.scrollIntoView({ behavior: 'smooth' }); f.message.focus();
  }));
  $$('.rm', el).forEach((b) => b.addEventListener('click', async () => {
    if (!confirm('Remove this advisory for all residents?')) return;
    await api(`/api/advisories/${b.dataset.id}`, { method: 'DELETE' }); toast('Advisory removed.'); render(el);
  }));
}
