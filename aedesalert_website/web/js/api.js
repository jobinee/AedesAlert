// Talks to the Java server and remembers who is signed in and which area is selected.
import { prefs } from './util.js';

export const state = { user: { role: 'RESIDENT', name: 'Resident', authorized: false }, localities: [], locality: prefs.get('locality', 'cavite') };

export async function api(path, { method = 'GET', body } = {}) {
  let res;
  try {
    res = await fetch(path, {
      method,
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials: 'same-origin',
    });
  } catch {
    throw new Error('Cannot reach the AedesAlert server. Check that it is running and try again.');
  }
  const type = res.headers.get('Content-Type') || '';
  const data = type.includes('json') ? await res.json() : await res.text();
  if (!res.ok) {
    if (res.status === 401 && state.user.authorized) document.dispatchEvent(new Event('session-expired'));
    throw new Error(data.error || 'Something went wrong. Please try again.');
  }
  return data;
}

export function chooseLocality(id) {
  state.locality = id;
  prefs.set('locality', id);
}

export const currentLocality = () => state.localities.find((l) => l.id === state.locality) || state.localities[0];

/** Reloads the area list (with each area's latest status) and tells the page header to redraw. */
export async function loadLocalities() {
  state.localities = await api('/api/localities');
  if (!state.localities.some((l) => l.id === state.locality)) chooseLocality(state.localities[0]?.id);
  document.dispatchEvent(new Event('localities-changed'));
}
