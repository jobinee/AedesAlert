# AedesAlert

A dengue early-warning website for Philippine communities. Residents can see their area's dengue status, weather risk, and
prevention advice, while barangay health workers can track weekly cases, detect outbreaks early, and plan a response.

## Description

Dengue is transmitted by *Aedes* mosquitoes and remains a recurring public health concern in the Philippines. Timely action
depends on two things: noticing a rise in cases early, and responding with measures that are known to work. AedesAlert
supports both. It is written in plain Java 17+ with no external libraries and a lightweight single-page front end, so it
can be compiled and started with a single command.

The system serves two kinds of users.

| Residents (no login required) | Barangay health workers (login required) |
|---|---|
| **Dashboard** with current status, cases-to-population ratio, a weekly trend chart, weather and breeding risk, and announcements | **Dengue records:** weekly CSV import or manual entry, with validation for missing values, invalid numbers, duplicate weeks, unknown areas, future weeks, and impossible counts, plus gap warnings |
| **Prevention** guidance based on the DOH Enhanced 4S strategy, household practices, and warning signs | **Trend analysis** and Normal / Alert / Epidemic classification with configurable thresholds |
| **Advisories** that appear as a pop-up when a health worker publishes one | **Automatic alerts** for status changes, two or more consecutive weekly rises, and high-risk weather, shown as pop-ups |
| **Breeding-site reports** with optional contact details | **Community report review:** verify, resolve, or reject each report with a note |
| | **Response scenarios:** compare measures, coverage, and worker-days; save and compare scenarios |
| | **Advisories, situation reports, and settings:** publish announcements, print a situation report, and adjust thresholds |

### How outbreak status is determined

1. **Incidence ratio.** Weekly cases are converted to a rate per 100,000 population (`cases / population x 100,000`), which
   allows areas of different sizes to be compared fairly.
2. **Comparison with the area's own history.** The mean and sample standard deviation of the ratio over the previous 12
   morbidity weeks are computed. **Alert** begins at the mean plus 2 standard deviations, and **Epidemic** at the mean plus 3.
   The spread is never allowed to fall below Poisson noise, at least 6 recorded weeks are required in that window, and a week
   with fewer than 5 cases always remains Normal. Every one of these values is editable.
3. **Trend.** Week-over-week change, consecutive weekly rises, and overall direction are tracked. Two consecutive rises with
   a status above Normal match the DOH Enhanced 4S condition for hotspot fogging and trigger an alert.
4. **Missing weeks.** Records are placed on the morbidity-week calendar before analysis. Weeks with no record are left out,
   never counted as zero, and trends only compare consecutive weeks, so MW 12 to MW 16 is not treated as a one-week rise.
   Every week shows how many recorded weeks its levels were based on (for example 10 of 12). A week with no cases should
   be entered as 0.
5. **Out-of-date data.** When the newest record is 2 or more weeks old, the dashboard warns about it and new alerts say
   which week they are based on.

Because each area is judged against its own usual range, a larger ratio does not always translate to a higher status.

### How the response simulation works

For every week in the planning period:

```
projected cases = baseline cases x (1 - effect of measure 1) x (1 - effect of measure 2) x ...
effect of a measure = published reduction at full coverage x ramp-up for that week x share of households reached
```

The baseline carries the last three weeks forward with a damped trend (growth capped at 12% per week and fading). The
calculation is run three times, using the low, expected, and high end of each published range, to produce a plausible
range of outcomes.

| Measure | Low / expected / high (full coverage) | Basis |
|---|---|---|
| Clean-up drive | 3.8% / 29.5% / 55.3% | Camino Verde cluster randomised trial, BMJ 2015; DOH 4S (search and destroy) |
| Larviciding (Bti) | 12% / 24% / 48% | Cambodian field programme (48%, halved as a before-after design); low value halved again given Boyce 2013's very limited evidence on cases |
| Hotspot fogging | **Not estimated** | DOH supports fogging only in hotspots; no trial shows an effect on cases, so no cases prevented are counted (only worker-days) |
| OL traps | 6.4% / 16% / 85% | DOST field reports (uncontrolled; lowest barangay result halved) |
| Window and door screening | 7% / 39% / 78% | Bowman et al. meta-analysis, PLoS NTD 2016 |

> **Please note.** DOH publishes the strategy (4S, fogging criteria) but not effect sizes, so effects are drawn from
> peer-reviewed studies and DOST reports. Combined measures are assumed to act independently, which overstates the benefit
> where they target the same breeding sites. Worker-days per household are **planning placeholders, not DOH figures**;
> replace them in `src/ph/aedesalert/intervention/*.java` with local figures. Peso costs are deliberately not shown, because
> there are no published local unit prices and a placeholder price over a whole province gives a misleading budget.

### Object-oriented design

| Pillar | Where it appears |
|---|---|
| **Abstraction** | `Intervention` (abstract class defining what any prevention measure must provide); `OutbreakClassifier`, `AuthProvider`, and `AlertRule` (interfaces); abstract `User` |
| **Encapsulation** | Private final fields with validation in `Locality`, `WeeklyRecord`, and `CommunityReport`; `Settings` validates every change; `WeatherService` hides HTTP, caching, and risk scoring behind `get(locality)` |
| **Inheritance** | `CleanUpDrive`, `Larviciding`, `HotspotFogging`, `OvitrapProgram`, and `HouseScreening` extend `Intervention`; `Resident` and `HealthWorker` extend `User` |
| **Polymorphism** | `ScenarioSimulator` runs any `Intervention` through a single loop using each subclass's own `timing()`; `AlertService` runs every `AlertRule`; `AuthService` works with either an `ApiAuthProvider` or a `LocalAuthProvider`; the route guard calls `user.isAuthorized()` without checking the kind of user |

### Project structure

```
AedesAlert/
├── Dockerfile                   Container image used for online hosting (see DEPLOY.md)
├── DEPLOY.md                    How to run it with Docker and put it online on Render
└── aedesalert_website/
    ├── config.properties        Server, login, and weather settings
    ├── run.sh / run.bat         Compile and start the server
    ├── run-tests.sh / .bat      Compile and run the automatic missing-week checks
    ├── src/ph/aedesalert/
    │   ├── App.java             Wires the modules together and starts the server
    │   ├── core/                Json, Csv, Config, JsonStore, Router (small HTTP toolkit)
    │   ├── model/               Locality, WeeklyRecord, MorbidityWeek, Settings, Alert, Advisory, CommunityReport, User, ...
    │   ├── analytics/           IncidenceRatio, StatisticalClassifier, TrendAnalyzer, OutbreakAnalyzer
    │   ├── intervention/        Intervention and its five subclasses, Forecast, ScenarioSimulator
    │   ├── service/             RecordService, WeatherService, AuthService and providers, AlertService and rules, CommunityService
    │   └── web/Api.java         All HTTP routes
    ├── web/                     Single-page front end (ES modules in js/, views in js/views/, bundled fonts)
    ├── data/                    Starter data and sample files
    └── tools/build_seed.py      Script documenting how the starter data was built
```

### About the data

DOH does not publish weekly provincial dengue counts for 2026 in a downloadable form. The starter data in
`data/dengue_records.csv` is therefore a **"DOH-anchored estimate"**, labelled as such in every row and throughout the
application:

- DOH's published national cumulative totals (through MW 41, Oct 14) are converted to weekly counts.
- Calabarzon is taken as its published share (10,320 of 93,155 cases for Jan 4 to Aug 1).
- That share is split across the five provinces using DOH-CHD IV-A's latest published provincial breakdown. Lucena City is
  reported separately and is left out.

Every anchor and source is documented in `tools/build_seed.py`. The data is realistic enough to demonstrate the system, but
it is **not an official line list**. Populations are PSA 2020 Census of Population and Housing counts and should be updated
to the latest PSA figures.

## Getting Started

### Dependencies

* Java 17 or newer (the project was built and run on Java 21)
* A terminal: `sh` on macOS and Linux, or Command Prompt on Windows
* An internet connection for the weather and login APIs (an offline login option is described below)
* A modern web browser

### Installing

* Download or clone the repository, then open the `aedesalert_website` folder.
* No libraries or build tools need to be installed. The run script compiles the source code for you.
* Optional: edit `config.properties` to change the port, login mode, or weather source. Restart the server after any change.

| Key | Default | Description |
|---|---|---|
| `server.host` | `127.0.0.1` | Address the server binds to |
| `server.port` | `8080` | Port the server listens on |
| `data.dir` | `data` | Folder for records, localities, alerts, advisories, and saved scenarios |
| `web.dir` | `web` | Folder containing the front end |
| `auth.provider` | `api` | `api` checks credentials against a web API; `local` uses `auth.local.users` |
| `auth.api.url` | `https://dummyjson.com/auth/login` | Login API endpoint |
| `auth.allowed` | `emilys,michaelw,sophiab,bhw` | Usernames permitted to act as health workers; leave empty to allow every account the login API accepts |
| `auth.local.users` | `bhw:bhw123:Demo Health Worker` | Local accounts in `username:password:Display Name` format, comma separated |
| `session.minutes` | `120` | Session lifetime |
| `weather.api.url` | `https://api.open-meteo.com/v1/forecast` | Weather source (Open-Meteo, no key required) |

Outbreak thresholds and related parameters can also be adjusted inside the application under *Thresholds and settings*.

### Executing program

1. Open a terminal in the `aedesalert_website` folder.
2. Start the application:

```
./run.sh          # Windows: run.bat
```

3. Open <http://localhost:8080> in your browser.

To run the automatic checks, use `./run-tests.sh` (Windows: `run-tests.bat`). To put the site online, see `DEPLOY.md`.
4. To use the health worker features, choose *Health worker login* and sign in:

| Mode | Username | Password | Notes |
|---|---|---|---|
| Default (`auth.provider=api`) | `emilys` | `emilyspass` | Verified against the free DummyJSON login API |
| Offline (`auth.provider=local`) | `bhw` | `bhw123` | Set in `config.properties`; requires no internet connection |

## Help

**The page says the figures may be out of date.** The application warns when records fall behind the current week. The
starter data ends at MW 41, so this is expected until newer counts are added.

**I want to use real data.**

1. Obtain weekly counts from your city or municipal health office (CESU / EDCS).
2. Log in as a health worker and open *Dengue records > Import*. Run *Check only* first to review any validation issues.
3. Add your barangay as an area, with its population and coordinates.

`data/sample_import.csv` is a deliberately flawed file you can use to see the validator in action.

**Login fails or the weather does not load.** Both features call external services (`auth.api.url` and `weather.api.url`).
The weather panel shows the exact reason. "HTTP 429 ... Daily API request limit exceeded" means Open-Meteo's free daily
limit for your internet address is used up; it recovers the next day. This is more likely on shared hosting such as Render,
where many apps share one address. Otherwise check your internet connection, or set `auth.provider=local` in
`config.properties` to sign in offline.

**The port is already in use.** Another copy of the app (or a Docker container started with `-p 8080:8080`) is still
running. Stop it, or change `server.port` in `config.properties` and restart.

**Security notes.** Sessions use an `HttpOnly`, `SameSite=Strict` cookie, and failed logins are throttled (5 attempts in
5 minutes). Only usernames in `auth.allowed` may act as health workers, since the DummyJSON test API accepts anyone in its
sample database. State-changing requests must come from the same origin, resident reports are rate limited, all text is
escaped before display, CSV exports neutralise spreadsheet formulas, and static files are served with a
Content-Security-Policy and path-traversal protection. For a public deployment, place the application behind HTTPS (and add
the `Secure` cookie flag) and replace the demo login API with a proper identity provider.

**Testing.** `MissingWeekTest` runs 20 automatic checks on missing-week handling (also run during every Docker build). The
classification was checked against an independent calculation, the simulator against hand arithmetic, and the CSV validator
against the flawed sample file. The browser interface was exercised in headless Chrome at desktop and
phone widths. The weather and login APIs were tested against local stand-in servers returning the same response format, so
please confirm both once on your own machine.

## Authors

* Psalm Jireh Castillo
* Jobine Arago
* Lyren Rodriguez

## Version History

* 0.2
    * Missing-week handling, worker-days instead of peso costs, fogging effect no longer estimated
    * Docker image and Render deployment; clearer weather errors; sample standard deviation
* 0.1
    * Initial release

## License

License information has not yet been specified for this project.

## Acknowledgments

* DOH Enhanced 4S strategy and fogging criterion (two consecutive weeks of increase); DOH dengue case totals as reported by
  GMA News, Manila Bulletin, SunStar, Philstar, and Daily Tribune (see `tools/build_seed.py`); DOH-CHD IV-A provincial
  breakdown.
* Andersson N, et al. Evidence based community mobilization for dengue prevention in Nicaragua and Mexico (Camino Verde).
  *BMJ* 2015;351:h3267.
* Bowman LR, et al. Is dengue vector control deficient in effectiveness or evidence? *PLoS Negl Trop Dis* 2016;10:e0004551.
* Bti field programme in Cambodia, *PLoS Negl Trop Dis* 2016 (before-after design).
* Boyce R, et al. *Bacillus thuringiensis israelensis* for control of *Aedes*. *Trop Med Int Health* 2013;18:564-577.
* Esu E, et al. Effectiveness of peridomestic space spraying with insecticide on dengue transmission. *Trop Med Int Health* 2010.
* DOST ovicidal-larvicidal trap field reports (Philippine Daily Inquirer, 27 Jul 2012).
* PSA 2020 Census of Population and Housing. Weather data: Open-Meteo. Login: DummyJSON auth API.
* Fonts: Public Sans and Source Serif 4, licensed under the SIL Open Font License (files in `web/fonts`).
* README structure based on a standard README template.
