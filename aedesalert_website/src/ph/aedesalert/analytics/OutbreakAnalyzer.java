package ph.aedesalert.analytics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ph.aedesalert.model.Locality;
import ph.aedesalert.model.MorbidityWeek;
import ph.aedesalert.model.Settings;
import ph.aedesalert.model.WeeklyRecord;

/**
 * Turns a locality's weekly records into ratios, statuses and a trend. Each record is placed on the
 * morbidity-week calendar first ({@link MorbidityWeek#index}), so the classifier, the trend and the
 * alerts can tell consecutive weeks from weeks that are missing.
 */
public final class OutbreakAnalyzer {
    private final OutbreakClassifier classifier;
    private final TrendAnalyzer trends = new TrendAnalyzer();
    private final Settings settings;

    public OutbreakAnalyzer(OutbreakClassifier classifier, Settings settings) {
        this.classifier = classifier;
        this.settings = settings;
    }

    public Analysis analyze(Locality loc, List<WeeklyRecord> history) {
        List<WeeklyRecord> sorted = new ArrayList<>(history);
        Collections.sort(sorted);
        int n = sorted.size();
        double[] rates = new double[n];
        int[] cases = new int[n];
        IncidenceRatio[] ratios = new IncidenceRatio[n];
        long[] weeks = new long[n];
        for (int i = 0; i < n; i++) {
            weeks[i] = MorbidityWeek.index(sorted.get(i).getYear(), sorted.get(i).getWeek());
            ratios[i] = new IncidenceRatio(sorted.get(i).getCases(), loc.getPopulation());
            rates[i] = ratios[i].per100k();
            cases[i] = sorted.get(i).getCases();
        }

        List<WeekPoint> series = new ArrayList<>();
        int window = settings.getBaselineWeeks();
        double lastZ = 0;
        for (int i = 0; i < n; i++) {
            WeeklyRecord r = sorted.get(i);
            OutbreakClassifier.Classification c = classifier.classify(rates, cases, weeks, i, loc.getPopulation());
            lastZ = c.zScore();
            int missingBefore = i == 0 ? 0 : (int) Math.max(0, weeks[i] - weeks[i - 1] - 1);
            // Weeks the window should hold: the full window, or fewer when the area's records start later.
            int expected = (int) Math.min(window, weeks[i] - weeks[0]);
            series.add(new WeekPoint(r.getYear(), r.getWeek(), MorbidityWeek.label(r.getYear(), r.getWeek()), r.getCases(),
                    round(rates[i], 2), ratios[i].oneIn(), c.status(), round(c.alertThreshold()), round(c.epidemicThreshold()),
                    missingBefore, c.baselineUsed(), window, c.baselineUsed() >= expected));
        }
        WeekPoint latest = series.isEmpty() ? null : series.get(n - 1);
        return new Analysis(loc, series, latest, trends.analyze(rates, weeks, lastZ), lastZ);
    }

    private static Double round(Double v) { return v == null ? null : round(v, 2); }

    private static double round(double v, int places) {
        double f = Math.pow(10, places);
        return Math.round(v * f) / f;
    }
}
