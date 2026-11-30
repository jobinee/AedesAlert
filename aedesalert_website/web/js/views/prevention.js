// Prevention guide for residents: DOH Enhanced 4S, household practices and warning signs.
import { html, show } from '../util.js';

const FOUR_S = [
  ['Search and destroy', 'Check in and around your home every week for places where water collects: water drums and pails, flower vases, plant saucers, used tires, cans, coconut shells and clogged gutters. Empty, scrub, cover or throw them away.'],
  ['Self-protection', 'Wear long sleeves and pants, use mosquito repellent, and sleep under a net or in a screened room. Dengue mosquitoes bite mostly in the daytime, especially early morning and late afternoon.'],
  ['Seek early consultation', 'Go to your barangay health center or a doctor when a fever lasts two days, most of all in the rainy season. Early care helps prevent severe dengue.'],
  ['Support fogging only in hotspots', 'Fogging or spraying kills adult mosquitoes for a short time and does not remove breeding sites. The DOH supports it in hotspot areas where cases have risen for two weeks in a row, to stop an outbreak.'],
];

const HOUSEHOLD = [
  'Cover water drums, pails and tanks tightly.',
  'Change the water in flower vases and pet bowls every week and scrub the sides, because mosquito eggs stick to them.',
  'Clear roof gutters and drains so rain cannot pool.',
  'Store tires, cans, bottles and buckets under a roof or upside down.',
  'Keep window and door screens in good repair and use a net for infants who nap.',
  'Join the barangay clean-up drive. Following the DOH 4 o’clock habit, set aside a few minutes each afternoon to tip out standing water. A weekly check at the very least is needed, because mosquito eggs can become adults in about a week.',
];

const SYMPTOMS = ['Sudden high fever lasting 2 to 7 days', 'Headache and pain behind the eyes', 'Muscle and joint pain', 'Skin rash', 'Nausea or vomiting', 'Mild bleeding such as a nosebleed or bleeding gums'];
const DANGER = ['Severe stomach pain', 'Vomiting that does not stop', 'Bleeding from the nose or gums that will not stop', 'Vomiting blood or black stools', 'Cold, clammy skin or restlessness', 'Difficulty breathing', 'Unusual sleepiness or weakness'];

export async function render(el) {
  show(el, html`
    <div class="page-head"><h1>Preventing dengue</h1><p>Dengue is spread by Aedes mosquitoes that breed in clean, standing water. Removing that water is the most effective protection.</p></div>

    <section class="panel" aria-labelledby="s4"><h2 id="s4">The DOH Enhanced 4S strategy</h2>
      <div class="term">${FOUR_S.map(([title, text]) => html`<div><h3>${title}</h3><p>${text}</p></div>`)}</div></section>

    <div class="grid even">
      <section class="panel" aria-labelledby="home"><h2 id="home">Household practices</h2><ul>${HOUSEHOLD.map((t) => html`<li>${t}</li>`)}</ul></section>
      <section class="panel" aria-labelledby="signs"><h2 id="signs">Know the signs</h2>
        <h3>Common symptoms</h3><ul>${SYMPTOMS.map((t) => html`<li>${t}</li>`)}</ul>
        <div class="notice bad"><p><strong>Go to a hospital right away if you see:</strong></p><ul>${DANGER.map((t) => html`<li>${t}</li>`)}</ul>
          <p class="small">These warning signs often appear 3 to 7 days after the first symptoms, just when the fever goes down. Do not wait.</p></div>
        <h3>While getting care</h3>
        <p>Rest, drink plenty of fluids and use paracetamol for fever as your doctor advises. Do not take aspirin or ibuprofen, which can raise the risk of bleeding. Keep the patient under a net so mosquitoes do not carry the virus to others.</p>
      </section>
    </div>
    <section class="panel"><h2>See stagnant water or a breeding site?</h2><p>Tell your barangay health workers so it can be checked and cleared.</p><a class="btn primary" href="#/report-site">Report a breeding site</a></section>`);
}
