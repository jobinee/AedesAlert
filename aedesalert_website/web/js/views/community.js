// Health worker: review resident reports of possible breeding sites.
import { api, state } from '../api.js';
import { html, show, $, $$, when, toast } from '../util.js';

const STATUS_TEXT = { PENDING: ['alert', '▲', 'Waiting for review'], VERIFIED: ['epidemic', '◆', 'Verified, needs clearing'], RESOLVED: ['normal', '●', 'Resolved'], REJECTED: ['none', '○', 'Rejected'] };

export async function render(el, ctx, filter = 'PENDING') {
  const all = await api('/api/community-reports');
  const counts = Object.fromEntries(Object.keys(STATUS_TEXT).map((k) => [k, all.filter((r) => r.status === k).length]));
  const list = filter === 'ALL' ? all : all.filter((r) => r.status === filter);
  const name = (id) => state.localities.find((l) => l.id === id)?.name || id;

  show(el, html`
    <div class="page-head"><h1>Community reports</h1><p>Reports from residents about stagnant water and possible breeding sites. Check each one on site, then record what you found.</p></div>
    <div class="actions" role="group" aria-label="Filter reports" style="margin-bottom:1rem">
      ${[['PENDING', 'Waiting'], ['VERIFIED', 'Verified'], ['RESOLVED', 'Resolved'], ['REJECTED', 'Rejected'], ['ALL', 'All']].map(([k, label]) => html`<button class="btn small filter" data-f="${k}" aria-pressed="${k === filter}" ${k === filter ? 'style="background:var(--brand);color:#fff"' : ''}>${label}${k === 'ALL' ? ` (${all.length})` : ` (${counts[k]})`}</button>`)}</div>
    ${list.length ? html`<ul class="cards">${list.map((r) => { const [css, shape, text] = STATUS_TEXT[r.status]; return html`
      <li class="card s-${css}"><div class="card-meta"><span class="badge s-${css}"><span aria-hidden="true">${shape}</span> ${text}</span><span>${name(r.locality)}</span><span>${when(r.time)}</span><span>Report ${r.id}</span></div>
        <h3>${r.location}</h3><p>${r.description}</p>${r.contact ? html`<p class="small muted">Contact: ${r.contact}</p>` : ''}
        <form class="review" data-id="${r.id}"><div class="row"><label class="field"><span>Note for the record</span><input name="note" maxlength="300" value="${r.note}"></label></div>
          <div class="actions">${['VERIFIED', 'RESOLVED', 'REJECTED', 'PENDING'].filter((s) => s !== r.status).map((s) => html`<button class="btn small ${s === 'RESOLVED' ? 'primary' : ''}" data-s="${s}" type="submit">${{ VERIFIED: 'Mark verified', RESOLVED: 'Mark resolved', REJECTED: 'Reject', PENDING: 'Back to waiting' }[s]}</button>`)}</div></form></li>`; })}</ul>`
      : html`<p class="empty">${filter === 'PENDING' ? 'No reports are waiting for review.' : 'No reports in this list.'}</p>`}`);

  $$('.filter', el).forEach((b) => b.addEventListener('click', () => render(el, ctx, b.dataset.f)));
  $$('.review', el).forEach((f) => f.addEventListener('submit', async (e) => {
    e.preventDefault();
    const status = e.submitter.dataset.s;
    try { await api(`/api/community-reports/${f.dataset.id}`, { method: 'PUT', body: { status, note: f.elements.note.value } }); toast('Report updated.'); await render(el, ctx, filter); }
    catch (err) { toast(err.message, true); }
  }));
}
