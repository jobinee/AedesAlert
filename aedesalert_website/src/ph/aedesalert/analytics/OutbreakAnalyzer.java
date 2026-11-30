package ph.aedesalert.analytics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ph.aedesalert.model.Locality;
import ph.aedesalert.model.MorbidityWeek;
import ph.aedesalert.model.WeeklyRecord;

/** Turns a locality's weekly records into ratios, statuses and a trend. */
public final class OutbreakAnalyzer {
    private final OutbreakClassifier classifier;
    private final TrendAnalyzer trends = new TrendAnalyzer();

    public OutbreakAnalyzer(OutbreakClassifier classifier) { this.classifier = classifier; }

    public Analysis analyze(Locality loc, List<WeeklyRecord> history) {
        List<WeeklyRecord> sorted = new ArrayList<>(history);
        Collections.sort(sorted);
        int n = sorted.size();
        double[] rates = new double[n];
        int[] cases = new int[n];
        IncidenceRatio[] ratios = new IncidenceRatio[n];
        for (int i = 0; i < n; i++) {
            ratios[i] = new IncidenceRatio(sorted.get(i).getCases(), loc.getPopulation());
            rates[i] = ratios[i].per100k();
            cases[i] = sorted.get(i).getCases();
        }

        List<WeekPoint> series = new ArrayList<>();
        double lastZ = 0;
        for (int i = 0; i < n; i++) {
            WeeklyRecord r = sorted.get(i);
            OutbreakClassifier.Classification c = classifier.classify(rates, cases, i, loc.getPopulation());
            lastZ = c.zScore();
            series.add(new WeekPoint(r.getYear(), r.getWeek(), MorbidityWeek.label(r.getYear(), r.getWeek()), r.getCases(),
                    round(rates[i], 2), ratios[i].oneIn(), c.status(), round(c.alertThreshold()), round(c.epidemicThreshold())));
        }
        WeekPoint latest = series.isEmpty() ? null : series.get(n - 1);
        return new Analysis(loc, series, latest, trends.analyze(rates, lastZ), lastZ);
    }

    private static Double round(Double v) { return v == null ? null : round(v, 2); }

    private static double round(double v, int places) {
        double f = Math.pow(10, places);
        return Math.round(v * f) / f;
    }
}
