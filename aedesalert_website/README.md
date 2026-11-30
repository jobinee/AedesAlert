# AedesAlert

A dengue early-warning website for Philippine communities, written in plain Java 17+ with no libraries to install.
Residents see their area's dengue status, weather risk, prevention advice and announcements. Barangay health workers
manage weekly records, classify outbreak status, receive alerts, simulate prevention measures and publish advisories.

## Run it

```
./run.sh          (Windows: run.bat)
```

Then open http://localhost:8080. The script compiles `src/` into `out/` and starts the server. Needs Java 17 or newer and an
internet connection for the weather and login APIs.

**Health worker login:** username `emilys`, password `emilyspass` (checked against the free DummyJSON login API).
No internet or want your own accounts? Set `auth.provider=local` in `config.properties` and log in with `bhw` / `bhw123`.

## What each person can do

| Resident (no login) | Barangay health worker (login) |
|---|---|
| Dashboard: current status, cases-to-population ratio, weekly chart, weather and breeding risk, announcements | Dengue records: weekly CSV import or manual entry, with validation (missing values, invalid numbers, duplicate weeks, unknown areas, future weeks, impossible counts) and gap warnings |
| Prevention: DOH Enhanced 4S, household practices, warning signs | Trend analysis and Normal / Alert / Epidemic classification with configurable thresholds |
| Advisories: pop-up with sound when a health worker publishes one | Automatic alerts (status change, two or more weeks rising, high-risk weather) as pop-ups with sound |
| Report a breeding site (optional contact) | Review community reports: verify, resolve or reject with a note |
| | Response scenarios: compare measures, coverage and resources, save and compare scenarios |
| | Publish advisories; printable situation report; thresholds and settings |

## How outbreak status is decided

1. **Ratio first.** `cases / population x 100,000` (`IncidenceRatio`). This makes areas of different sizes comparable.
2. **Compare with the area's own recent weeks.** The mean and standard deviation of the ratio over the previous 12 weeks
   (`StatisticalClassifier`). **Alert** starts at mean + 2 SD, **Epidemic** at mean + 3 SD. The spread is never smaller than
   Poisson noise, at least 6 earlier weeks are required, and fewer than 5 cases in a week always stays Normal.
   All of these numbers are editable under *Thresholds and settings*.
3. **Trend:** week-over-week change, consecutive weekly rises, and direction. Two consecutive rises with status above Normal
   is the DOH Enhanced 4S condition for hotspot fogging, so it raises an alert.

A larger ratio does not always mean a higher status: each area is judged against its own usual range.

## How the simulation works

For every week of the planning period:

```
projected cases = baseline cases x (1 - effect of measure 1) x (1 - effect of measure 2) x ...
effect of a measure = published reduction at full coverage x ramp-up for that week x share of households reached
```

The baseline carries the last three weeks forward with a damped trend (growth capped at 12% a week and fading). The
calculation runs three times, with the low, expected and high end of each published range, to give a plausible range.

| Measure | Low / expected / high (full coverage) | Basis |
|---|---|---|
| Clean-up drive | 3.8% / 29.5% / 55.3% | Camino Verde cluster randomised trial, BMJ 2015 (also DOH 4S: search and destroy) |
| Larviciding (Bti) | 12% / 24% / 48% | Cambodian field programme (halved because before-after); Boyce 2013 review |
| Hotspot fogging | 0% / 5% / 15% | **Placeholder.** DOH supports it only in hotspots; no trial shows an effect on cases |
| OL traps | 6.4% / 16% / 85% | DOST field reports (uncontrolled; lowest barangay result halved) |
| Window and door screening | 7% / 39% / 78% | Bowman et al. meta-analysis, PLoS NTD 2016 |

Each measure card in the app shows its evidence grade and source. **DOH publishes the strategy (4S, fogging criteria)
but not effect sizes**, so effects come from peer-reviewed studies and DOST reports. Combined measures are assumed to
work independently, which overstates the gain where they target the same breeding sites.

**Worker-days and pesos per household are planning placeholders, not DOH figures.** Replace them in
`src/ph/aedesalert/intervention/*.java` with local prices before using cost numbers for a budget.

## The four pillars of OOP

| Pillar | Where |
|---|---|
| **Abstraction** | `Intervention` (abstract class: what any prevention measure must provide), `OutbreakClassifier`, `AuthProvider` and `AlertRule` (interfaces), abstract `User` |
| **Encapsulation** | Private final fields with validation in `Locality`, `WeeklyRecord`, `CommunityReport`; `Settings` validates every change; `WeatherService` hides HTTP, caching and risk scoring behind `get(locality)` |
| **Inheritance** | `CleanUpDrive`, `Larviciding`, `HotspotFogging`, `OvitrapProgram`, `HouseScreening` extend `Intervention`; `Resident` and `HealthWorker` extend `User` |
| **Polymorphism** | `ScenarioSimulator` runs any `Intervention` through one loop using each subclass's own `timing()`; `AlertService` runs every `AlertRule`; `AuthService` works with an `ApiAuthProvider` or a `LocalAuthProvider`; the route guard calls `user.isAuthorized()` without checking the kind of user |

## Project layout

```
src/ph/aedesalert/
  App.java            wires the modules together and starts the server
  core/               Json, Csv, Config, JsonStore, Router (small HTTP toolkit)
  model/              Locality, WeeklyRecord, MorbidityWeek, Settings, Alert, Advisory, CommunityReport, User...
  analytics/          IncidenceRatio, StatisticalClassifier, TrendAnalyzer, OutbreakAnalyzer
  intervention/       Intervention + 5 subclasses, Forecast, ScenarioSimulator
  service/            RecordService, WeatherService, AuthService + providers, AlertService + rules, CommunityService
  web/Api.java        every route
web/                  single-page front end (ES modules in js/, views in js/views/, fonts bundled)
data/                 dengue_records.csv, localities.csv, advisories.json, sample_import.csv (a deliberately flawed file to try validation)
tools/build_seed.py   how the starter data was built
```

## About the data (please read)

DOH does not publish weekly provincial dengue counts for 2026 in a downloadable form. The starter data in
`data/dengue_records.csv` is therefore a **"DOH-anchored estimate"**, labelled as such in every row and in the app:
DOH's published national cumulative totals (through MW 41, Oct 14) are converted to weekly counts, Calabarzon is
taken as its published share (10,320 of 93,155 cases for Jan 4 to Aug 1), and that is split across the five provinces
using DOH-CHD IV-A's latest published provincial breakdown (Lucena City is reported separately and left out).
See `tools/build_seed.py` for every anchor and source. It is realistic enough to demonstrate the system, but it is
not an official line list.

- **To use real data:** get weekly counts from your city or municipal health office (CESU / EDCS) and use
  *Dengue records > Import*. Use *Check only* first. Add your barangay as an area with its population and coordinates.
- Populations are PSA 2020 Census of Population and Housing counts. Update them to the latest PSA figures.
- The newest starter week is MW 41; the app warns when records fall behind the current week.

## Security notes

Login sessions use an HttpOnly, SameSite=Strict cookie; failed logins are throttled (5 in 5 minutes); only usernames in
`auth.allowed` may act as health workers (the DummyJSON test API accepts anyone in its sample database); state-changing
requests must come from the same origin; resident reports are rate limited; all text is escaped before display; CSV
exports neutralise spreadsheet formulas; static files are served with a Content-Security-Policy and path-traversal
protection. For a public deployment put it behind HTTPS (add the `Secure` cookie flag) and use a real identity provider
instead of the demo login API.

## Testing done

Built and run on Java 21. The classification was checked against an independent calculation, the simulator against
hand arithmetic, and the CSV validator against the flawed sample file. The browser interface was exercised in headless
Chrome (desktop and phone width). The weather and login APIs are called through the `weather.api.url` and `auth.api.url`
settings; in the build environment those two websites were not reachable, so those calls were tested against local
stand-in servers that return the same response format. Please confirm them once on your machine.

## Sources

- DOH Enhanced 4S strategy and fogging criterion (two consecutive weeks of increase); DOH dengue case totals reported by
  GMA News, Manila Bulletin, SunStar, Philstar and Daily Tribune (see `tools/build_seed.py`); DOH-CHD IV-A provincial breakdown.
- Andersson N, et al. Evidence based community mobilization for dengue prevention in Nicaragua and Mexico (Camino Verde). BMJ 2015;351:h3267.
- Bowman LR, et al. Is dengue vector control deficient in effectiveness or evidence? PLoS Negl Trop Dis 2016;10:e0004551.
- Bti field programme in Cambodia, PLoS Negl Trop Dis 2016 (before-after design).
- Boyce R, et al. Bacillus thuringiensis israelensis for control of Aedes. Trop Med Int Health 2013;18:564-577.
- Esu E, et al. Effectiveness of peridomestic space spraying with insecticide on dengue transmission. Trop Med Int Health 2010.
- DOST ovicidal-larvicidal trap field reports (Philippine Daily Inquirer, 27 Jul 2012).
- PSA 2020 Census of Population and Housing. Weather: Open-Meteo. Login: DummyJSON auth API.
- Fonts: Public Sans and Source Serif 4 (SIL Open Font License, files in `web/fonts`).
