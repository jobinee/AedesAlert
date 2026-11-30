package ph.aedesalert.service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import ph.aedesalert.analytics.Analysis;
import ph.aedesalert.analytics.OutbreakAnalyzer;
import ph.aedesalert.core.JsonStore;
import ph.aedesalert.model.Alert;
import ph.aedesalert.model.Locality;
import ph.aedesalert.service.AlertRule.Context;
import ph.aedesalert.service.AlertRule.Draft;
import ph.aedesalert.service.WeatherService.Weather;

/** Runs every {@link AlertRule} for a locality and stores the alerts it has not raised before. */
public final class AlertService {
    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");

    private final JsonStore<Alert> store;
    private final RecordService records;
    private final OutbreakAnalyzer analyzer;
    private final WeatherService weather;
    private final List<AlertRule> rules;

    public AlertService(JsonStore<Alert> store, RecordService records, OutbreakAnalyzer analyzer, WeatherService weather, List<AlertRule> rules) {
        this.store = store;
        this.records = records;
        this.analyzer = analyzer;
        this.weather = weather;
        this.rules = rules;
    }

    /** Evaluates every locality; returns how many new alerts were raised. */
    public int evaluateAll() {
        int created = 0;
        for (Locality loc : records.localities()) {
            try { created += evaluate(loc); }
            catch (RuntimeException e) { System.err.println("Alert check failed for " + loc.getName() + ": " + e); }
        }
        return created;
    }

    public int evaluate(Locality loc) {
        Analysis analysis = analyzer.analyze(loc, records.history(loc.getId()));
        if (analysis.latest() == null) return 0;
        Weather w = weather.get(loc);
        int created = 0;
        for (AlertRule rule : rules) {
            var draft = rule.check(new Context(loc, analysis, w));
            if (draft.isPresent() && !alreadyRaised(draft.get().key())) { raise(loc.getId(), draft.get()); created++; }
        }
        return created;
    }

    public Alert test(String locality) {
        return raise(locality, new Draft("TEST:" + System.nanoTime(), "CRITICAL", "TEST", "Test alert",
                "This is a test of the AedesAlert pop-up and sound. No action is needed."));
    }

    public List<Alert> latest(int limit) {
        List<Alert> all = store.all();
        all.sort(Comparator.comparingLong(Alert::ts).reversed());
        return new ArrayList<>(all.subList(0, Math.min(limit, all.size())));
    }

    public List<Alert> since(long ts) {
        List<Alert> out = new ArrayList<>();
        for (Alert a : store.all()) if (a.ts() > ts) out.add(a);
        out.sort(Comparator.comparingLong(Alert::ts));
        return out;
    }

    private boolean alreadyRaised(String key) { return store.all().stream().anyMatch(a -> a.key().equals(key)); }

    private Alert raise(String locality, Draft d) {
        OffsetDateTime now = OffsetDateTime.now(MANILA);
        return store.add(id -> new Alert(id, now.toInstant().toEpochMilli(), now.toString(), d.key(), locality, d.level(), d.kind(), d.title(), d.message()));
    }
}
