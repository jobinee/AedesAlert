# AedesAlert

A dengue early-warning website for Philippine communities. Residents can see their area's dengue status, weather risk, and
prevention advice, while barangay health workers can track weekly cases, detect outbreaks early, and plan a response.

<!-- Screenshot: save a dashboard screenshot as docs/dashboard.png, then remove these comment markers.
![AedesAlert dashboard showing the Laguna area at Alert level, with the weekly trend chart, weather and breeding risk, announcements, and an all-areas summary](docs/dashboard.png)

*The resident dashboard: current status, incidence ratio, weekly trend, weather risk, and announcements.*
-->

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
| **Advisories** that appear as a pop-up with sound when a health worker publishes one | **Automatic alerts** for status changes, two or more consecutive weekly rises, and high-risk weather, shown as pop-ups with sound |
| **Breeding-site reports** with optional contact details | **Community report review:** verify, resolve, or reject each report with a note |
| | **Response scenarios:** compare measures, coverage, and worker-days; save and compare scenarios |
| | **Advisories, situation reports, and settings:** publish announcements, print a situation report, and adjust thresholds |

### How outbreak status is determined

1. **Incidence ratio.** Weekly cases are converted to a rate per 100,000 population (`cases / population x 100,000`), which
   allows areas of different sizes to be compared fairly. The dashboard also shows it as "about 1 in N residents".
2. **Comparison with the area's own history.** The mean and sample standard deviation of the ratio are computed over the
   previous 12 morbidity weeks. **Alert** begins at the mean plus 2 standard deviations, and **Epidemic** at the mean plus 3.
3. **Safeguards against false alarms.**
   - At least 6 recorded weeks must fall inside the 12-week window; until then the area stays Normal.
   - A week with fewer than 5 cases always remains Normal.
   - The spread is never allowed to fall below Poisson noise, so a flat history cannot make the thresholds too tight.
   - Weeks with no record are left out of the calculation, never counted as zero cases.
4. **Trend.** Week-over-week change, consecutive weekly rises, and overall direction (the last 3 weeks compared with the 3
   before; more than 10% higher is Rising, more than 10% lower is Falling) are tracked. Only consecutive morbidity weeks are
   compared, so a missing week stops a run of rises and makes the direction Unknown rather than a guess.

The 2 and 3 standard deviations, the 12-week window, the 6-week minimum, and the 5-case minimum can all be changed under
*Thresholds and settings*. Invalid combinations are refused (for example, an Epidemic level that is not higher than the
Alert level).

Because each area is judged against its own usual range, a larger ratio does not always translate to a higher status. In
the starter data for MW 41, Batangas (5.38 per 100,000) is at Epidemic after a 44% one-week jump, while Quezon
(15.30 per 100,000) is Normal because that level is usual for it in recent weeks.

### Weather and breeding risk

Weather comes from Open-Meteo for each area's coordinates and is cached for 30 minutes. A breeding-risk score is built from
WHO conditions that favour *Aedes*:

| Condition (last 7 days) | Points |
|---|---|
| Rain of 50 mm or more (20 mm or more) | 2 (1) |
| Average temperature between 25 and 32 °C | 1 |
| Current humidity of 70% or more | 1 |

A score of 4 or more is **High**, 2 to 3 is **Moderate**, and below 2 is **Low**. The rainfall cut-offs can be adjusted in
settings. Weather does not change the outbreak status; it is used for the weather alert below and shown on the dashboard.
If the weather service cannot be reached, the last reading is shown and marked as old.

### Automatic alerts

Every area is checked 10 seconds after start-up and then every 30 minutes. Three rules each decide on their own whether an
alert is needed:

| Rule | Raised when |
|---|---|
| Status change | The latest week's status differs from the previous recorded week (Epidemic is marked Critical). If weeks are missing in between, the alert says so. |
| Rising trend | Cases rose for 2 or more consecutive weeks **and** the area is above Normal, the DOH Enhanced 4S condition for hotspot fogging. |
| Weather risk | Breeding risk is High **and** the area is above Normal. |

The same alert is never raised twice. When the newest record is 2 or more weeks old, the alert still goes out with a note
that the figures may be out of date.

### How the response simulation works

For every week in the planning period:

```
projected cases = baseline cases x (1 - effect of measure 1) x (1 - effect of measure 2) x ...
effect of a measure = published reduction at full coverage x ramp-up for that week x share of households reached
```

The "do nothing" baseline starts from the average of the last three weeks and carries it forward with the recent trend
(the last 3 weeks compared with the 3 before). Growth is capped at 12% per week and fades by 15% each projected week. If any
of those 6 weeks is missing, no growth is assumed. The calculation is run three times, using the low, expected, and high end
of each published range, to produce a plausible range of outcomes.

Each measure has its own ramp-up. For example, a clean-up drive works at 25% in week 1, 60% in week 2, and full strength
from week 3, while window screening has no effect in week 1 while it is being installed.

| Measure | Low / expected / high (full coverage) | Repeated every | Basis |
|---|---|---|---|
| Clean-up drive | 3.8% / 29.5% / 55.3% | 4 weeks | Camino Verde cluster randomised trial, BMJ 2015; DOH 4S (search and destroy) |
| Larviciding (Bti) | 12% / 24% / 48% | 8 weeks | Cambodian field programme (halved, as before-after design); Boyce 2013 review |
| Hotspot fogging | **Not estimated** (0 cases prevented) | 2 weeks | No trial shows an effect on dengue cases (Bowman 2016; Esu 2010). Only worker-days are counted, and a warning is shown unless the DOH hotspot condition is met |
| OL traps | 6.4% / 16% / 85% | 8 weeks | DOST field reports (uncontrolled; lowest barangay result halved) |
| Window and door screening | 7% / 39% / 78% | One-time | Bowman et al. meta-analysis, PLoS NTD 2016 |

> **Please note.** DOH publishes the strategy (4S, fogging criteria) but not effect sizes, so effects are drawn from
> peer-reviewed studies and DOST reports. Combined measures are assumed to act independently, which overstates the benefit
> where they target the same breeding sites; the app shows this warning whenever more than one measure is chosen.
> Resources are reported as **worker-days only**. Peso costs are deliberately not modelled, because no local unit prices
> are published and a placeholder price multiplied across a province gives a misleading budget. The worker-days per
> household are **planning assumptions, not DOH figures**; replace them in
> `src/ph/aedesalert/intervention/*.java` with local values before using them for staffing plans.

### Object-oriented design

| Pillar | Where it appears |
|---|---|
| **Abstraction** | `Intervention` (abstract class defining what any prevention measure must provide, including the abstract `timing()` method); `OutbreakClassifier`, `AuthProvider`, and `AlertRule` (interfaces); abstract `User` |
| **Encapsulation** | Private final fields with validation in `Locality`, `WeeklyRecord`, and `CommunityReport`; `Settings` changes only through `update()`, which validates the whole set before applying it; `WeatherService` hides HTTP, caching, and risk scoring behind `get(locality)`; `AuthService` keeps sessions private |
| **Inheritance** | `CleanUpDrive`, `Larviciding`, `HotspotFogging`, `OvitrapProgram`, and `HouseScreening` extend `Intervention`; `Resident` and `HealthWorker` extend `User` |
| **Polymorphism** | `ScenarioSimulator` runs any `Intervention` through a single loop using each subclass's own `timing()`, and `HotspotFogging` overrides `caution()`; `AlertService` runs every `AlertRule` in the same way; `AuthService` works with either an `ApiAuthProvider` or a `LocalAuthProvider`; the route guard calls `user.isAuthorized()` without checking the kind of user |

Because of this design, a new prevention measure is added by writing one subclass of `Intervention`, and a new alert by
writing one class that implements `AlertRule`; in both cases the class is added to the list in `App.java` and nothing else
changes.

### Project structure

```
AedesAlert/
├── README.md
├── DEPLOY.md                    How to put the site online (Render, Docker)
├── Dockerfile                   Builds the app, runs the checks, and starts the server
└── aedesalert_website/
    ├── config.properties        Server, login, and weather settings
    ├── run.sh / run.bat         Compile and start the server
    ├── run-tests.sh / .bat      Compile and run the automated checks
    ├── src/ph/aedesalert/
    │   ├── App.java             Wires the modules together and starts the server
    │   ├── MissingWeekTest.java Automated checks for missing weeks, gaps, and morbidity-week dates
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

The application stores its data as plain files in `data/`: `localities.csv`, `dengue_records.csv`,
`community_reports.json`, and `advisories.json` ship with the project, while `alerts.json`, `scenarios.json`, and
`settings.properties` are created when first needed.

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

Morbidity weeks follow the DOH convention: each runs Sunday to Saturday, and MW 1 starts on the first Sunday of the year
(MW 1 of 2026 was Jan 4 to 10).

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

When the `PORT` environment variable is set (as on Render or in Docker), the server uses that port and listens on
`0.0.0.0` instead of the values above.

Outbreak thresholds and related parameters can also be adjusted inside the application under *Thresholds and settings*.

### Executing program

1. Open a terminal in the `aedesalert_website` folder.
2. Start the application:

```
./run.sh          # Windows: run.bat
```

3. Open <http://localhost:8080> in your browser.
4. To use the health worker features, choose *Health worker login* and sign in:

| Mode | Username | Password | Notes |
|---|---|---|---|
| Default (`auth.provider=api`) | `emilys` | `emilyspass` | Verified against the free DummyJSON login API |
| Offline (`auth.provider=local`) | `bhw` | `bhw123` | Set in `config.properties`; requires no internet connection |

### Running the tests

From the `aedesalert_website` folder:

```
./run-tests.sh    # Windows: run-tests.bat
```

The checks confirm that missing weeks are never treated as zero cases or as consecutive weeks, that alerts after a gap
mention the missing weeks, that the forecast stays flat across a gap, and that morbidity weeks roll over correctly between
years (including 53-week years). All 20 checks should report `PASS`.

### Putting it online

The included `Dockerfile` compiles the code, runs the checks, and starts the server, so the site can be hosted on any
Docker host. Step-by-step instructions for the free Render plan, including its limits, are in [DEPLOY.md](DEPLOY.md).

```
docker build -t aedesalert .
docker run --rm -p 8080:8080 aedesalert
```

## Help

**The page says the figures may be out of date.** The application warns when records fall 2 or more weeks behind the
current morbidity week. The starter data ends at MW 41, so this is expected until newer counts are added.

**I want to use real data.**

1. Obtain weekly counts from your city or municipal health office (CESU / EDCS).
2. Log in as a health worker and open *Dengue records > Import*. Run *Check only* first to review any validation issues.
3. Add your barangay as an area, with its population and coordinates.

`data/sample_import.csv` is a deliberately flawed file you can use to see the validator in action.

**A new area always shows Normal.** At least 6 weeks of records are needed before the system can tell what is unusual for
that area. Until then, watch the weekly counts directly.

**Login fails or the weather does not load.** Both features call external services (`auth.api.url` and `weather.api.url`).
Check your internet connection, or set `auth.provider=local` in `config.properties` to sign in offline. Outbreak status
does not depend on either service.

**The port is already in use.** Change `server.port` in `config.properties` and restart.

**Security notes.** Sessions use an `HttpOnly`, `SameSite=Strict` cookie, and failed logins are throttled (5 attempts in
5 minutes). Only usernames in `auth.allowed` may act as health workers, since the DummyJSON test API accepts anyone in its
sample database. State-changing requests must come from the same origin, resident reports are limited to 5 per 10 minutes
from one address, all text is escaped before display, CSV exports neutralise spreadsheet formulas, and static files are
served with a Content-Security-Policy and path-traversal protection. Sessions are kept in memory, so restarting the server
signs everyone out. For a public deployment, place the application behind HTTPS (and add the `Secure` cookie flag) and
replace the demo login API with a proper identity provider.

## Known limitations

* The 12-week baseline adapts to the season, so an area that stays high for many weeks can return to Normal. DOH's
  multi-year same-week baseline could be added as another `OutbreakClassifier` without changing the rest of the system.
* Validation catches impossible values but not plausible typos; unusual spikes should be checked by a person.
* The simulation assumes measures act independently and is a planning aid, not a prediction.
* The weather risk cut-offs are rules of thumb based on WHO breeding conditions.
* Data is stored in files rather than a database, which keeps the project dependency-free but suits a single office rather
  than many simultaneous users.

## Testing

* `MissingWeekTest` (run with `run-tests.sh` / `run-tests.bat`) covers missing weeks, gaps, forecasts, and morbidity-week
  dates; the Docker build runs it automatically and stops if any check fails.
* The classification was checked against an independent calculation, the simulator against hand arithmetic, and the CSV
  validator against the flawed sample file.
* The browser interface was exercised in headless Chrome at desktop and phone widths.
* The weather and login APIs were tested against local stand-in servers returning the same response format, so please
  confirm both once on your own machine.

## Authors

* Mary Jobine Arago
* Psalm Jireh Castillo
* Lyren Rodriguez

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