package ph.aedesalert.web;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

import ph.aedesalert.analytics.Analysis;
import ph.aedesalert.analytics.OutbreakAnalyzer;
import ph.aedesalert.analytics.WeekPoint;
import ph.aedesalert.core.ApiException;
import ph.aedesalert.core.Json;
import ph.aedesalert.core.JsonStore;
import ph.aedesalert.core.Router;
import ph.aedesalert.core.Router.Ctx;
import ph.aedesalert.core.Router.Handler;
import ph.aedesalert.intervention.Forecast;
import ph.aedesalert.intervention.ScenarioSimulator;
import ph.aedesalert.intervention.ScenarioSimulator.Pick;
import ph.aedesalert.intervention.Situation;
import ph.aedesalert.model.*;
import ph.aedesalert.service.*;

/** Every route of the website. Public routes serve residents; routes wrapped in {@link #bhw} need a health-worker login. */
public final class Api {
    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    private static final String PROJECTION_NOTE = "Baseline = recent weekly cases carried forward with a damped trend (growth capped at 12% a week and fading). It is a planning aid, not a prediction.";

    private final AuthService auth;
    private final RecordService records;
    private final OutbreakAnalyzer analyzer;
    private final WeatherService weather;
    private final AlertService alerts;
    private final CommunityService community;
    private final ScenarioSimulator simulator;
    private final Settings settings;
    private final JsonStore<SavedScenario> scenarios;
    private final Map<String, Deque<Instant>> reportLog = new HashMap<>();

    public Api(AuthService auth, RecordService records, OutbreakAnalyzer analyzer, WeatherService weather, AlertService alerts,
               CommunityService community, ScenarioSimulator simulator, Settings settings, JsonStore<SavedScenario> scenarios) {
        this.auth = auth; this.records = records; this.analyzer = analyzer; this.weather = weather; this.alerts = alerts;
        this.community = community; this.simulator = simulator; this.settings = settings; this.scenarios = scenarios;
    }

    public void register(Router r) {
        accounts(r);
        residentRoutes(r);
        recordRoutes(r);
        alertAndAdvisoryRoutes(r);
        scenarioRoutes(r);
        reportAndSettingRoutes(r);
    }

    // ------------------------------------------------------------------ access control

    private User user(Ctx c) { return auth.userFor(c.cookie(AuthService.COOKIE)); }

    /** POLYMORPHISM: any User answers isAuthorized(); the guard never asks which kind of user it is. */
    private Handler bhw(Handler h) {
        return c -> {
            if (!user(c).isAuthorized()) throw ApiException.unauthorized("Log in as a barangay health worker to do this.");
            return h.handle(c);
        };
    }

    private static Map<String, Object> describe(User u) {
        return Json.obj("name", u.getName(), "role", u.getRole(), "authorized", u.isAuthorized());
    }

    private Locality locality(Ctx c) {
        String id = c.query("locality", "");
        if (!id.isBlank()) return records.locality(id);
        List<Locality> all = records.localities();
        if (all.isEmpty()) throw ApiException.notFound("No areas have been set up yet. Add at least one row to data/localities.csv, then restart the server.");
        return all.get(0);
    }

    private Analysis analysis(Locality l) { return analyzer.analyze(l, records.history(l.getId())); }

    private static List<WeekPoint> last(List<WeekPoint> s, int n) { return s.subList(Math.max(0, s.size() - n), s.size()); }

    // ------------------------------------------------------------------ login

    private void accounts(Router r) {
        r.post("/api/login", c -> {
            Map<String, Object> b = c.json();
            String token = auth.login(Json.str(b, "username"), Json.str(b, "password") + "");
            c.setHeader("Set-Cookie", AuthService.COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + auth.getSessionLength().toSeconds());
            return describe(auth.userFor(token));
        });
        r.post("/api/logout", c -> {
            auth.logout(c.cookie(AuthService.COOKIE));
            c.setHeader("Set-Cookie", AuthService.COOKIE + "=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0");
            return Json.obj("ok", true);
        });
        r.get("/api/me", c -> describe(user(c)));
    }

    // ------------------------------------------------------------------ resident views

    private void residentRoutes(Router r) {
        r.get("/api/localities", c -> {
            List<Object> out = new ArrayList<>();
            for (Locality l : records.localities()) {
                WeekPoint w = analysis(l).latest();
                out.add(Json.obj("id", l.getId(), "name", l.getName(), "level", l.getLevel(), "population", l.getPopulation(),
                        "status", w == null ? null : w.status(), "statusLabel", w == null ? "No data" : w.status().getLabel(),
                        "per100k", w == null ? null : w.per100k(), "cases", w == null ? null : w.cases(), "week", w == null ? "" : w.label()));
            }
            return out;
        });

        r.get("/api/dashboard", c -> {
            Locality l = locality(c);
            Analysis a = analysis(l);
            List<WeeklyRecord> history = records.history(l.getId());
            String source = history.isEmpty() ? "" : history.get(history.size() - 1).getSource();
            return Json.obj("locality", l, "latest", a.latest(), "statusLabel", a.latest() == null ? "No data" : a.latest().status().getLabel(),
                    "trend", a.trend(), "series", last(a.series(), 26), "weeksRecorded", history.size(), "source", source,
                    "weeksBehind", weeksBehind(a.latest()), "currentWeek", currentWeekLabel(),
                    "weather", weather.get(l), "advisories", first(community.advisoriesFor(l.getId()), 5),
                    "rules", Json.obj("alertSd", settings.getAlertSd(), "epidemicSd", settings.getEpidemicSd(),
                            "baselineWeeks", settings.getBaselineWeeks(), "minCases", settings.getMinCases(), "minBaselineWeeks", settings.getMinBaselineWeeks()));
        });

        r.get("/api/weather", c -> weather.get(locality(c)));
        r.get("/api/advisories", c -> community.advisoriesFor(locality(c).getId()));

        r.post("/api/community-reports", c -> {
            throttleReports(c.clientAddress());
            Map<String, Object> b = c.json();
            Locality l = records.locality(Json.str(b, "locality"));
            community.submit(l.getId(), Json.str(b, "location"), Json.str(b, "description"), Json.str(b, "contact"));
            return Json.obj("ok", true, "message", "Thank you. Your report was sent to the barangay health workers for verification.");
        });

        // One poll serves the pop-up: residents get advisories, health workers also get system alerts.
        r.get("/api/notifications", c -> {
            long now = System.currentTimeMillis();
            long since = (long) Json.num(Json.obj("s", c.query("since", "")), "s", now - Duration.ofHours(24).toMillis());
            String loc = c.query("locality", "");
            List<Map<String, Object>> items = new ArrayList<>();
            for (Advisory a : community.advisoriesSince(since))
                if (loc.isBlank() || a.locality().equals("all") || a.locality().equals(loc))
                    items.add(Json.obj("type", "advisory", "id", a.id(), "ts", a.ts(), "time", a.time(), "locality", a.locality(), "level", a.level(), "title", a.title(), "message", a.message()));
            if (user(c).isAuthorized())
                for (Alert a : alerts.since(since))
                    items.add(Json.obj("type", "alert", "id", a.id(), "ts", a.ts(), "time", a.time(), "locality", a.locality(), "level", a.level(), "title", a.title(), "message", a.message()));
            items.sort(Comparator.comparingLong(m -> (long) m.get("ts")));
            long next = items.isEmpty() ? since : (long) items.get(items.size() - 1).get("ts");
            return Json.obj("since", next, "items", items);
        });
    }

    /** How many morbidity weeks old the newest record is (0 means this week or last week). */
    private static long weeksBehind(WeekPoint latest) {
        return latest == null ? 0 : MorbidityWeek.weeksBehind(latest.year(), latest.week(), LocalDate.now(MANILA));
    }

    private static String currentWeekLabel() {
        int[] now = MorbidityWeek.of(LocalDate.now(MANILA));
        return MorbidityWeek.label(now[0], now[1]);
    }

    private static <T> List<T> first(List<T> list, int n) { return new ArrayList<>(list.subList(0, Math.min(n, list.size()))); }

    /** Limits anonymous report submissions to 5 per 10 minutes per address. */
    private void throttleReports(String address) {
        synchronized (reportLog) {
            Deque<Instant> log = reportLog.computeIfAbsent(address, k -> new ArrayDeque<>());
            log.removeIf(t -> t.isBefore(Instant.now().minus(Duration.ofMinutes(10))));
            if (log.size() >= 5) throw ApiException.tooMany("You have sent several reports recently. Please wait a few minutes before sending another.");
            log.add(Instant.now());
        }
    }

    // ------------------------------------------------------------------ records (health worker)

    private void recordRoutes(Router r) {
        r.post("/api/localities", bhw(c -> {
            Map<String, Object> b = c.json();
            return records.addLocality(Json.str(b, "name"), Json.str(b, "level"), (long) Json.num(b, "population", 0),
                    Json.num(b, "latitude", 91), Json.num(b, "longitude", 181));
        }));

        r.get("/api/records", bhw(c -> {
            Locality l = locality(c);
            Analysis a = analysis(l);
            return Json.obj("locality", l, "series", a.series(), "warnings", records.dataQuality(l.getId()),
                    "sources", records.history(l.getId()).stream().map(WeeklyRecord::getSource).distinct().toList());
        }));

        r.post("/api/records", bhw(c -> {
            Map<String, Object> b = c.json();
            var result = records.addOne(Json.str(b, "locality"), Json.str(b, "year"), Json.str(b, "week"), Json.str(b, "cases"), Json.bool(b, "replace"));
            if (result.rejected() > 0) throw ApiException.badRequest(result.issues().get(0).message());
            alerts.evaluateAll();
            return result;
        }));

        r.post("/api/records/import", bhw(c -> {
            Map<String, Object> b = c.json();
            var result = records.importCsv(Json.str(b, "csv"), Json.bool(b, "replace"), Json.bool(b, "dryRun"));
            if (!result.dryRun() && result.accepted() > 0) alerts.evaluateAll();
            return result;
        }));

        r.delete("/api/records", bhw(c -> {
            Locality l = locality(c);
            records.delete(l.getId(), Integer.parseInt(c.query("year", "0")), Integer.parseInt(c.query("week", "0")));
            return Json.obj("ok", true);
        }));

        r.get("/api/records/export", bhw(c -> {
            Locality l = locality(c);
            return Router.Response.csv("dengue-" + l.getId() + ".csv", records.exportCsv(l.getId()));
        }));
    }

    // ------------------------------------------------------------------ alerts, advisories, community review

    private void alertAndAdvisoryRoutes(Router r) {
        r.get("/api/alerts", bhw(c -> alerts.latest(50)));
        r.post("/api/alerts/evaluate", bhw(c -> Json.obj("created", alerts.evaluateAll())));
        r.post("/api/alerts/test", bhw(c -> alerts.test(locality(c).getId())));

        r.post("/api/advisories", bhw(c -> {
            Map<String, Object> b = c.json();
            String target = Json.str(b, "locality");
            if (!target.equals("all")) target = records.locality(target).getId();
            return community.publish(target, Json.str(b, "level"), Json.str(b, "title"), Json.str(b, "message"), user(c).getName());
        }));
        r.delete("/api/advisories/{id}", bhw(c -> {
            if (!community.removeAdvisory(Long.parseLong(c.param("id")))) throw ApiException.notFound("Advisory not found.");
            return Json.obj("ok", true);
        }));

        r.get("/api/community-reports", bhw(c -> community.reports()));
        r.put("/api/community-reports/{id}", bhw(c -> {
            Map<String, Object> b = c.json();
            return community.review(Long.parseLong(c.param("id")), Json.str(b, "status"), Json.str(b, "note"));
        }));
    }

    // ------------------------------------------------------------------ response scenario analysis

    private void scenarioRoutes(Router r) {
        r.get("/api/scenario/setup", bhw(c -> {
            Locality l = locality(c);
            return Json.obj("interventions", simulator.catalog(), "horizons", List.of(4, 8, 12), "defaultCoverage", 0.7,
                    "households", households(l), "householdSize", settings.getHouseholdSize(), "projectionNote", PROJECTION_NOTE);
        }));

        r.post("/api/scenario/run", bhw(c -> {
            Map<String, Object> b = c.json();
            Locality l = records.locality(Json.str(b, "locality"));
            return runScenario(l, (int) Json.num(b, "horizon", 8), picks(b));
        }));

        r.get("/api/scenarios", bhw(c -> {
            List<SavedScenario> all = scenarios.all();
            all.sort(Comparator.comparingLong(SavedScenario::ts).reversed());
            return all;
        }));

        r.post("/api/scenarios", bhw(c -> {
            Map<String, Object> b = c.json();
            String name = Json.str(b, "name");
            if (name.length() < 2 || name.length() > 60) throw ApiException.badRequest("Give the scenario a name of 2 to 60 characters.");
            Locality l = records.locality(Json.str(b, "locality"));
            int horizon = (int) Json.num(b, "horizon", 8);
            List<Pick> picks = picks(b);
            Map<String, Object> run = runScenario(l, horizon, picks);
            var result = (ScenarioSimulator.Result) run.get("result");
            Map<String, Object> summary = Json.obj("status", run.get("statusLabel"), "baselineTotal", result.baselineTotal(),
                    "averted", result.expected().averted(), "reductionPct", result.expected().reductionPct(),
                    "avertedLow", result.low().averted(), "avertedHigh", result.high().averted(),
                                        "workerDays", result.workerDays(), "workerDaysPerCaseAverted", result.workerDaysPerCaseAverted());
            List<Object> stored = new ArrayList<>();
            for (Pick p : picks) stored.add(Json.obj("id", p.id(), "coverage", p.coverage()));
            OffsetDateTime now = OffsetDateTime.now(MANILA);
            return scenarios.add(id -> new SavedScenario(id, now.toInstant().toEpochMilli(), now.toString(), name, l.getId(), horizon, stored, summary));
        }));

        r.delete("/api/scenarios/{id}", bhw(c -> {
            if (!scenarios.remove(Long.parseLong(c.param("id")))) throw ApiException.notFound("Scenario not found.");
            return Json.obj("ok", true);
        }));
    }

    private long households(Locality l) { return Math.round(l.getPopulation() / settings.getHouseholdSize()); }

    private List<Pick> picks(Map<String, Object> body) {
        List<Pick> picks = new ArrayList<>();
        for (Object o : Json.asList(body.get("picks"))) {
            Map<String, Object> m = Json.asMap(o);
            double coverage = Json.num(m, "coverage", -1);
            if (coverage < 0.05 || coverage > 1) throw ApiException.badRequest("Coverage must be between 5% and 100%.");
            picks.add(new Pick(Json.str(m, "id"), coverage));
        }
        if (picks.size() > 5) throw ApiException.badRequest("Choose at most five measures.");
        return picks;
    }

    private Map<String, Object> runScenario(Locality l, int horizon, List<Pick> picks) {
        if (horizon < 2 || horizon > 26) throw ApiException.badRequest("The planning period must be 2 to 26 weeks.");
        Analysis a = analysis(l);
        if (a.latest() == null) throw ApiException.badRequest("There are no dengue records for " + l.getName() + " yet.");
        Situation s = new Situation(Forecast.project(a.series(), horizon), a.latest().status(), a.trend().consecutiveRises(), households(l));
        double reference = picks.isEmpty() ? 0.7 : picks.stream().mapToDouble(Pick::coverage).average().orElse(0.7);
        return Json.obj("locality", l, "status", a.latest().status(), "statusLabel", a.latest().status().getLabel(),
                "households", s.households(), "referenceCoverage", Math.round(reference * 100) / 100.0,
                "projectionNote", PROJECTION_NOTE, "result", simulator.run(s, picks, horizon, reference));
    }

    // ------------------------------------------------------------------ reports and settings

    private void reportAndSettingRoutes(Router r) {
        r.get("/api/report", bhw(c -> {
            Locality l = locality(c);
            Analysis a = analysis(l);
            List<CommunityReport> mine = community.reports().stream().filter(x -> x.getLocality().equals(l.getId())).toList();
            Map<String, Long> byStatus = new LinkedHashMap<>();
            for (String st : CommunityReport.STATUSES) byStatus.put(st, mine.stream().filter(x -> x.getStatus().equals(st)).count());
            return Json.obj("generatedAt", OffsetDateTime.now(MANILA).toString(), "preparedBy", user(c).getName(),
                    "locality", l, "latest", a.latest(), "trend", a.trend(), "series", a.series(), "weather", weather.get(l),
                    "alerts", alerts.latest(200).stream().filter(x -> x.locality().equals(l.getId())).limit(15).toList(),
                    "advisories", first(community.advisoriesFor(l.getId()), 10),
                    "scenarios", scenarios.all().stream().filter(x -> x.locality().equals(l.getId())).sorted(Comparator.comparingLong(SavedScenario::ts).reversed()).toList(),
                    "communityReports", byStatus, "dataQuality", records.dataQuality(l.getId()),
                    "rules", Json.obj("alertSd", settings.getAlertSd(), "epidemicSd", settings.getEpidemicSd(), "baselineWeeks", settings.getBaselineWeeks(), "minCases", settings.getMinCases()));
        }));

        r.get("/api/settings", bhw(c -> settings));
        r.put("/api/settings", bhw(c -> {
            settings.update(c.json());
            alerts.evaluateAll();
            return settings;
        }));
    }
}
