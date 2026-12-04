package ph.aedesalert.intervention;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ph.aedesalert.core.ApiException;
import ph.aedesalert.intervention.Intervention.Variant;

/**
 * POLYMORPHISM: runs any mix of {@link Intervention}s through the same loop. For each week the
 * measures act independently, so the share of cases still occurring is the product of (1 - effect):
 *
 *   projected(w) = baseline(w) x (1 - e1(w)) x (1 - e2(w)) x ...
 *   e(w)         = reduction at full coverage x timing(w) x coverage
 *
 * The same run is repeated with the low, expected and high end of each published range.
 * Resources are reported as worker-days only; peso costs are not modelled (see {@link Intervention}).
 */
public final class ScenarioSimulator {

    public record Pick(String id, double coverage) {}
    public record Totals(double averted, double projected, double reductionPct) {}
    public record Line(String id, String name, boolean estimated, double coverage, int rounds, double workerDays, String caution) {}
    /** {@code estimated} is false when none of the measures has an estimated effect on cases. */
    public record Strategy(String name, boolean estimated, double averted, double reductionPct, double workerDays, double workerDaysPerCaseAverted) {}
    public record Result(int horizon, double[] baseline, double[] projected, double baselineTotal,
                         Totals low, Totals expected, Totals high, List<Line> lines,
                         double workerDays, double workerDaysPerCaseAverted, List<Strategy> strategies, List<String> notes) {}

    private final Map<String, Intervention> catalog = new LinkedHashMap<>();

    public ScenarioSimulator(List<Intervention> interventions) {
        for (Intervention i : interventions) catalog.put(i.getId(), i);
    }

    public List<Intervention> catalog() { return new ArrayList<>(catalog.values()); }

    public Result run(Situation s, List<Pick> picks, int horizon, double referenceCoverage) {
        double baselineTotal = sum(s.baseline(), horizon);
        double[] expectedWeekly = weekly(s, picks, horizon, Variant.EXPECTED);
        Totals expected = totals(baselineTotal, expectedWeekly), low = totals(baselineTotal, weekly(s, picks, horizon, Variant.LOW)),
                high = totals(baselineTotal, weekly(s, picks, horizon, Variant.HIGH));

        List<Line> lines = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        double workerDays = 0;
        for (Pick p : picks) {
            Intervention iv = find(p.id());
            double days = workerDays(iv, p.coverage(), s, horizon);
            workerDays += days;
            String caution = iv.caution(s);
            if (caution != null) notes.add(iv.getName() + ": " + caution);
            lines.add(new Line(iv.getId(), iv.getName(), iv.isEstimated(), p.coverage(), iv.rounds(horizon), round(days), caution));
        }
        if (picks.size() > 1) notes.add("Measures are assumed to work independently. Where they target the same breeding sites the real combined gain will be smaller.");

        List<Strategy> strategies = new ArrayList<>();
        if (!picks.isEmpty()) strategies.add(strategy("Your selection", s, picks, horizon));
        for (Intervention iv : catalog.values()) strategies.add(strategy(iv.getName() + " alone", s, List.of(new Pick(iv.getId(), referenceCoverage)), horizon));

        return new Result(horizon, round(s.baseline(), horizon), round(expectedWeekly, horizon), round(baselineTotal),
                round(low), round(expected), round(high), lines, round(workerDays),
                perCase(workerDays, expected.averted()), strategies, notes);
    }

    /** Worker-days per case prevented, or 0 when (almost) nothing is prevented. */
    private static double perCase(double workerDays, double averted) { return averted > 0.5 ? round(workerDays / averted) : 0; }

    private Strategy strategy(String name, Situation s, List<Pick> picks, int horizon) {
        double baselineTotal = sum(s.baseline(), horizon);
        Totals t = totals(baselineTotal, weekly(s, picks, horizon, Variant.EXPECTED));
        double workerDays = 0;
        boolean estimated = false;
        for (Pick p : picks) {
            Intervention iv = find(p.id());
            workerDays += workerDays(iv, p.coverage(), s, horizon);
            estimated |= iv.isEstimated();
        }
        return new Strategy(name, estimated, round(t.averted()), round(t.reductionPct()), round(workerDays), perCase(workerDays, t.averted()));
    }

    private double[] weekly(Situation s, List<Pick> picks, int horizon, Variant variant) {
        double[] projected = new double[horizon];
        for (int w = 1; w <= horizon; w++) {
            double remaining = 1;
            for (Pick p : picks) remaining *= 1 - find(p.id()).weeklyEffect(w, p.coverage(), s, variant);
            projected[w - 1] = s.baseline()[w - 1] * remaining;
        }
        return projected;
    }

    private Totals totals(double baselineTotal, double[] projected) {
        double after = sum(projected, projected.length);
        double averted = baselineTotal - after;
        return new Totals(averted, after, baselineTotal > 0 ? averted / baselineTotal * 100 : 0);
    }

    /** Household visits over the period (households x coverage x rounds) times the worker-days each visit takes. */
    private double workerDays(Intervention iv, double coverage, Situation s, int horizon) {
        double visits = s.households() * Math.max(0, Math.min(1, coverage)) * iv.rounds(horizon);
        return visits * iv.getWorkerDaysPerHousehold();
    }

    private Intervention find(String id) {
        Intervention iv = catalog.get(id);
        if (iv == null) throw ApiException.badRequest("Unknown intervention '" + id + "'.");
        return iv;
    }

    private static double sum(double[] a, int n) {
        double t = 0;
        for (int i = 0; i < n; i++) t += a[i];
        return t;
    }

    private static double round(double v) { return Math.round(v * 10) / 10.0; }

    private static double[] round(double[] a, int n) {
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = round(a[i]);
        return out;
    }

    private static Totals round(Totals t) { return new Totals(round(t.averted()), round(t.projected()), round(t.reductionPct())); }
}
