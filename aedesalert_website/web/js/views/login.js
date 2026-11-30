// Health worker login. Credentials are checked by the login API on the server.
import { api, state } from '../api.js';
import { html, show, $ } from '../util.js';
import { resetAlerts } from '../alerts.js';

export async function render(el, { go, refreshShell }) {
  if (state.user.authorized) { go('/records'); return; }
  show(el, html`
    <div class="grid">
      <section class="panel" aria-labelledby="lg"><h1 id="lg">Health worker login</h1>
        <p class="muted">For barangay health workers who manage dengue records and publish advisories. Residents do not need to log in.</p>
        <form id="login-form" novalidate>
          <label class="field"><span>Username</span><input name="username" autocomplete="username" required autofocus></label>
          <label class="field"><span>Password</span><input name="password" type="password" autocomplete="current-password" required></label>
          <div class="actions"><button class="btn primary" type="submit">Log in</button><a class="btn quiet" href="#/">Continue as resident</a></div>
          <p class="notice bad" id="login-error" role="alert" hidden></p></form></section>
      <aside class="panel"><h2>Demo account</h2><p>This copy checks logins against the DummyJSON test API. Use username <strong>emilys</strong> with password <strong>emilyspass</strong>.</p>
        <p class="small muted">Only accounts listed in <code>auth.allowed</code> in <code>config.properties</code> may act as health workers.</p></aside>
    </div>`);

  $('#login-form', el).addEventListener('submit', async (e) => {
    e.preventDefault();
    const form = e.target, btn = form.querySelector('button'), box = $('#login-error', el);
    btn.disabled = true; btn.textContent = 'Checking';
    try {
      state.user = await api('/api/login', { method: 'POST', body: Object.fromEntries(new FormData(form)) });
      resetAlerts(); refreshShell(); go('/records');
    } catch (err) {
      box.textContent = err.message; box.hidden = false; btn.disabled = false; btn.textContent = 'Log in';
    }
  });
}
