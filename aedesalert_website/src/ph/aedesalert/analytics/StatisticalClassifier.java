package ph.aedesalert.analytics;

import ph.aedesalert.model.OutbreakStatus;
import ph.aedesalert.model.Settings;

/**
 * Compares this week's incidence ratio with the locality's own recent baseline:
 * Alert at mean + k1 x SD and Epidemic at mean + k2 x SD (k1 and k2 are configurable, 2 and 3 by default).
 * This follows the DOH convention of alert and epidemic thresholds built from a locality's own past incidence.
 *
 * The baseline is a window of CALENDAR weeks (the 12 morbidity weeks before this one by default), not the
 * last 12 records. Weeks with no record are left out, never counted as zero cases, and the thresholds are
 * only set when enough recorded weeks fall inside the window.
 */
public final class StatisticalClassifier implements OutbreakClassifier {
    private final Settings settings;

    public StatisticalClassifier(Settings settings) { this.settings = settings; }

    @Override
    public Classification classify(double[] rates, int[] cases, long[] weeks, int index, long population) {
        long current = weeks[index], windowStart = current - settings.getBaselineWeeks();

        // Recorded weeks inside [windowStart, current). Records are sorted, so walk back until the window ends.
        double sum = 0;
        int n = 0;
        for (int i = index - 1; i >= 0 && weeks[i] >= windowStart; i--) {
            if (weeks[i] < current) { sum += rates[i]; n++; }
        }
        if (n < settings.getMinBaselineWeeks()) return new Classification(OutbreakStatus.NORMAL, null, null, 0, n);

        double mean = sum / n, var = 0;
        for (int i = index - 1; i >= 0 && weeks[i] >= windowStart; i--) {
            if (weeks[i] < current) var += (rates[i] - mean) * (rates[i] - mean);
        }
        // Sample standard deviation (divide by n - 1): the recorded weeks are a sample of the area's usual weeks.
        double sd = Math.sqrt(var / (n - 1));
        // Counts vary at least as much as a Poisson process, so never let a flat baseline produce a zero spread.
        double poissonSd = Math.sqrt(mean * population / 100_000.0) * 100_000.0 / population;
        sd = Math.max(sd, poissonSd);

        double alert = mean + settings.getAlertSd() * sd;
        double epidemic = mean + settings.getEpidemicSd() * sd;
        double z = sd > 0 ? (rates[index] - mean) / sd : 0;
        OutbreakStatus status = OutbreakStatus.NORMAL;
        if (cases[index] >= settings.getMinCases()) {
            if (rates[index] >= epidemic) status = OutbreakStatus.EPIDEMIC;
            else if (rates[index] >= alert) status = OutbreakStatus.ALERT;
        }
        return new Classification(status, alert, epidemic, z, n);
    }
}
