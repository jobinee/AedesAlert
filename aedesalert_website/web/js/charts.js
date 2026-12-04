// Charts drawn as plain SVG (no library). Each chart has a legend, hover/focus tooltips and a table alternative on the page.
import { html, esc, dec, num, STATUS } from './util.js';

const C = { bar: '#2a78d6', alert: '#fab219', epidemic: '#d03b3b', grid: '#dce3e6', axis: '#52606b', base: '#6b7c88', surface: '#ffffff' };

/** Draws into a container now and again whenever its width changes. draw(width) returns { svg, tips }. */
export function mount(container, draw) {
  let lastWidth = 0;
  const render = () => {
    const width = Math.max(300, Math.floor(container.clientWidth));
    if (width === lastWidth) return;
    lastWidth = width;
    const { svg, tips } = draw(width);
    container.innerHTML = svg + '<div class="tip" hidden></div>';
    const tip = container.querySelector('.tip');
    const place = (hit) => {
      tip.innerHTML = tips[Number(hit.dataset.i)].text;
      tip.hidden = false;
      const box = container.getBoundingClientRect(), r = hit.getBoundingClientRect();
      const x = r.left - box.left + r.width / 2;
      tip.style.left = Math.min(Math.max(x - tip.offsetWidth / 2, 0), box.width - tip.offsetWidth) + 'px';
      tip.style.top = '4px';
    };
    container.querySelectorAll('.hit').forEach((hit) => {
      hit.addEventListener('pointerenter', () => place(hit));
      hit.addEventListener('focus', () => place(hit));
      hit.addEventListener('pointerleave', () => { tip.hidden = true; });
      hit.addEventListener('blur', () => { tip.hidden = true; });
    });
  };
  render();
  if (window.ResizeObserver) new ResizeObserver(render).observe(container);
}

const niceMax = (v) => {
  if (!(v > 0)) return 1;
  const p = 10 ** Math.floor(Math.log10(v));
  return [1, 2, 2.5, 5, 10].map((m) => m * p).find((m) => v <= m) || 10 * p;
};

/** A bar whose top corners are rounded and whose bottom sits flat on the baseline. */
const barPath = (x, y, w, h, r = 4) => {
  r = Math.min(r, w / 2, h);
  return `M${x},${y + h}V${y + r}Q${x},${y} ${x + r},${y}H${x + w - r}Q${x + w},${y} ${x + w},${y + r}V${y + h}Z`;
};

function frame(width, height, m, max, ticks = 4) {
  const w = width - m.l - m.r, h = height - m.t - m.b, y = (v) => m.t + h - (v / max) * h;
  const grid = Array.from({ length: ticks + 1 }, (_, i) => {
    const v = (max / ticks) * i;
    return `<line x1="${m.l}" x2="${m.l + w}" y1="${y(v)}" y2="${y(v)}" stroke="${C.grid}" stroke-width="1"/>
            <text x="${m.l - 8}" y="${y(v) + 4}" text-anchor="end" font-size="12" fill="${C.axis}">${Number.isInteger(v) ? v : dec(v, 1)}</text>`;
  }).join('');
  return { w, h, y, grid };
}

// ------------------------------------------------------------------ weekly cases per 100,000 with Alert / Epidemic levels

export function caseChart(series) {
  return (width) => {
    const height = width < 520 ? 240 : 290, wide = width > 640;
    const m = { l: 44, r: wide ? 104 : 12, t: 16, b: 34 };
    const max = niceMax(Math.max(...series.map((p) => Math.max(p.per100k, p.epidemicThreshold ?? 0))) * 1.08);
    const { w, h, y, grid } = frame(width, height, m, max);
    const band = w / series.length, bw = Math.min(16, Math.max(3, band * 0.6));
    const cx = (i) => m.l + band * (i + 0.5);

    const bars = series.map((p, i) => `<path d="${barPath(cx(i) - bw / 2, y(p.per100k), bw, y(0) - y(p.per100k))}" fill="${C.bar}"/>`).join('');
    const marks = series.map((p, i) => {
      if (p.status === 'NORMAL') return '';
      const s = 7, top = y(p.per100k) - 11, fill = p.status === 'ALERT' ? C.alert : C.epidemic;
      const shape = p.status === 'ALERT' ? `${cx(i)},${top - s} ${cx(i) + s},${top + s * 0.7} ${cx(i) - s},${top + s * 0.7}` : `${cx(i)},${top - s} ${cx(i) + s},${top} ${cx(i)},${top + s} ${cx(i) - s},${top}`;
      return `<polygon points="${shape}" fill="${fill}" stroke="${C.surface}" stroke-width="2" stroke-linejoin="round"/>`;
    }).join('');

    const line = (key, color) => {
      const runs = [];   // a gap (no threshold yet) starts a new run
      let current = null;
      series.forEach((p, i) => {
        if (p.missingBefore > 0) current = null;   // never draw a level across missing weeks
        if (p[key] == null) { current = null; return; }
        if (!current) { current = []; runs.push(current); }
        current.push(`${cx(i)},${y(p[key])}`);
      });
      return runs.map((pts) => `<polyline points="${pts.join(' ')}" fill="none" stroke="${color}" stroke-width="2" stroke-dasharray="6 4" stroke-linecap="round"/>`).join('');
    };

    const gaps = series.map((p, i) => (i > 0 && p.missingBefore > 0
      ? `<line x1="${m.l + band * i}" x2="${m.l + band * i}" y1="${m.t}" y2="${y(0)}" stroke="${C.axis}" stroke-width="1.5" stroke-dasharray="3 3"/>` : '')).join('');
    const gapNote = (p) => (p.missingBefore > 0 ? `${p.missingBefore} missing week${p.missingBefore > 1 ? 's' : ''} before this week` : '');

    const lastIdx = series.length - 1, last = series[lastIdx];
    const labels = wide && last.alertThreshold != null ? (() => {
      let ya = y(last.alertThreshold), ye = y(last.epidemicThreshold);
      if (ya - ye < 14) ye = ya - 14;
      const x = m.l + w + 8;
      return `<text x="${x}" y="${ya + 4}" font-size="12" fill="${C.axis}">Alert level</text><text x="${x}" y="${ye + 4}" font-size="12" fill="${C.axis}">Epidemic level</text>`;
    })() : '';

    const every = Math.ceil(series.length / (width < 520 ? 7 : 13));
    const xlabels = series.map((p, i) => ((lastIdx - i) % every === 0 ? `<text x="${cx(i)}" y="${height - 12}" text-anchor="middle" font-size="12" fill="${C.axis}">${p.week}</text>` : '')).join('');
    const hits = series.map((p, i) => `<rect class="hit" data-i="${i}" tabindex="0" role="img" aria-label="${esc(`${p.label}: ${p.cases} cases, ${dec(p.per100k, 2)} per 100,000, ${STATUS[p.status].label}${p.missingBefore > 0 ? `. ${gapNote(p)}` : ''}`)}" x="${m.l + band * i}" y="${m.t}" width="${band}" height="${h}" fill="transparent"/>`).join('');

    const tips = series.map((p) => html`<strong>${p.label}</strong><br>${num(p.cases)} cases, ${dec(p.per100k, 2)} per 100,000<br>About 1 in ${num(p.oneIn)} people<br>${STATUS[p.status].shape} ${STATUS[p.status].label}${p.alertThreshold != null ? html`<br><span class="muted">Alert from ${dec(p.alertThreshold, 2)}, Epidemic from ${dec(p.epidemicThreshold, 2)} (${p.baselineUsed} of ${p.baselineWindow} weeks)</span>` : ''}${p.missingBefore > 0 ? html`<br><strong>${gapNote(p)}</strong>` : ''}`);

    const svg = `<svg viewBox="0 0 ${width} ${height}" width="${width}" height="${height}" role="group" aria-label="Weekly dengue cases per 100,000 residents">
      ${grid}${gaps}${bars}${line('alertThreshold', C.alert)}${line('epidemicThreshold', C.epidemic)}${marks}${labels}${xlabels}${hits}</svg>`;
    return { svg, tips };
  };
}

export const caseLegend = html`<ul class="legend" aria-label="Chart key">
  <li><span class="key key-bar"></span>Cases per 100,000 residents</li>
  <li><span class="key key-line" style="--c:${C.alert}"></span>Alert level</li>
  <li><span class="key key-line" style="--c:${C.epidemic}"></span>Epidemic level</li>
  <li><span class="key-shape" style="color:${C.alert}" aria-hidden="true">▲</span>Alert week</li>
  <li><span class="key-shape" style="color:${C.epidemic}" aria-hidden="true">◆</span>Epidemic week</li>
  <li><span aria-hidden="true" style="display:inline-block;height:14px;border-left:2px dashed ${C.axis};margin-right:.45rem;vertical-align:middle"></span>Missing weeks</li></ul>`;

/** A short line under a week's label when weeks before it have no record. */
export const missingNote = (p) => (p.missingBefore > 0
  ? html`<div class="small muted">${p.missingBefore} missing week${p.missingBefore > 1 ? 's' : ''} before this</div>` : '');

export function caseTable(series) {
  return html`<table class="data"><thead><tr><th>Week</th><th class="r">Cases</th><th class="r">Per 100,000</th><th>Status</th></tr></thead><tbody>
    ${[...series].reverse().map((p) => html`<tr><td>${p.label}${missingNote(p)}</td><td class="r">${num(p.cases)}</td><td class="r">${dec(p.per100k, 2)}</td><td>${STATUS[p.status].shape} ${STATUS[p.status].label}</td></tr>`)}</tbody></table>`;
}

// ------------------------------------------------------------------ scenario: expected weekly cases with and without measures

export function scenarioChart(baseline, projected) {
  return (width) => {
    const height = width < 520 ? 240 : 280, wide = width > 640;
    const m = { l: 52, r: wide ? 112 : 14, t: 16, b: 34 };
    const max = niceMax(Math.max(...baseline) * 1.08);
    const { w, y, grid } = frame(width, height, m, max);
    const n = baseline.length, x = (i) => m.l + (n === 1 ? w / 2 : (w * i) / (n - 1));
    const path = (a) => a.map((v, i) => `${x(i)},${y(v)}`).join(' ');
    const area = `${path(baseline)} ${[...projected].reverse().map((v, i) => `${x(n - 1 - i)},${y(v)}`).join(' ')}`;
    const dots = (a, color) => a.map((v, i) => `<circle cx="${x(i)}" cy="${y(v)}" r="4" fill="${color}" stroke="${C.surface}" stroke-width="2"/>`).join('');
    const labels = wide ? `<text x="${x(n - 1) + 12}" y="${y(baseline[n - 1]) + 4}" font-size="12" fill="${C.axis}">No action</text>
      <text x="${x(n - 1) + 12}" y="${Math.max(y(projected[n - 1]) + 4, y(baseline[n - 1]) + 20)}" font-size="12" fill="${C.axis}">With measures</text>` : '';
    const xl = baseline.map((_, i) => `<text x="${x(i)}" y="${height - 12}" text-anchor="middle" font-size="12" fill="${C.axis}">${i + 1}</text>`).join('');
    const step = n === 1 ? w : w / (n - 1);
    const hits = baseline.map((b, i) => `<rect class="hit" data-i="${i}" tabindex="0" role="img" aria-label="${esc(`Week ${i + 1}: ${num(Math.round(b))} cases with no action, ${num(Math.round(projected[i]))} with measures`)}" x="${x(i) - step / 2}" y="${m.t}" width="${step}" height="${height - m.t - m.b}" fill="transparent"/>`).join('');
    const tips = baseline.map((b, i) => html`<strong>Week ${i + 1} from now</strong><br>No action: ${num(Math.round(b))} cases<br>With measures: ${num(Math.round(projected[i]))} cases<br><span class="muted">${num(Math.round(b - projected[i]))} fewer</span>`);
    const svg = `<svg viewBox="0 0 ${width} ${height}" width="${width}" height="${height}" role="group" aria-label="Expected weekly cases with and without the selected measures">
      ${grid}<polygon points="${area}" fill="${C.bar}" opacity="0.12"/>
      <polyline points="${path(baseline)}" fill="none" stroke="${C.base}" stroke-width="2" stroke-dasharray="6 4" stroke-linecap="round"/>
      <polyline points="${path(projected)}" fill="none" stroke="${C.bar}" stroke-width="2.5" stroke-linejoin="round"/>
      ${dots(baseline, C.base)}${dots(projected, C.bar)}${labels}${xl}${hits}</svg>`;
    return { svg, tips };
  };
}

export const scenarioLegend = html`<ul class="legend" aria-label="Chart key">
  <li><span class="key key-line" style="--c:${C.base}"></span>No action (baseline)</li>
  <li><span class="key key-line key-solid" style="--c:${C.bar}"></span>With selected measures</li>
  <li><span class="key key-area"></span>Cases prevented</li></ul>`;

// ------------------------------------------------------------------ the status ruler used in the dashboard hero

export function ruler(latest, rules) {
  if (latest.alertThreshold == null)
    return html`<p class="ruler-note">Only ${latest.baselineUsed} of the previous ${latest.baselineWindow} weeks have records, and ${rules.minBaselineWeeks} are needed to set Alert and Epidemic levels, so this area is shown as Normal. Missing weeks are left out, not counted as zero.</p>`;
  const a = latest.alertThreshold, e = latest.epidemicThreshold, r = latest.per100k;
  const max = Math.max(e * 1.45, r * 1.12), p = (v) => Math.min(100, (v / max) * 100);
  return html`<div class="ruler" role="img" aria-label="${`Now ${dec(r, 1)} per 100,000. Alert from ${dec(a, 1)}, Epidemic from ${dec(e, 1)}.`}">
    <div class="ruler-bar"><span class="z-normal" style="width:${p(a)}%"></span><span class="z-alert" style="width:${p(e) - p(a)}%"></span><span class="z-epidemic" style="width:${100 - p(e)}%"></span>
      <span class="ruler-pin" style="left:${Math.min(Math.max(p(r), 1.5), 98.5)}%"><b>${dec(r, 1)}</b></span></div>
    <div class="ruler-scale"><span style="left:${p(a)}%">Alert from ${dec(a, 1)}</span><span style="left:${p(e)}%">Epidemic from ${dec(e, 1)}</span></div></div>
    <p class="ruler-note">Levels based on ${latest.baselineUsed} recorded week${latest.baselineUsed === 1 ? '' : 's'} out of the previous ${latest.baselineWindow}.${latest.complete ? '' : ' Some of those weeks have no record; they are left out, not counted as zero.'}</p>`;
}
