package ph.aedesalert.analytics;

import ph.aedesalert.model.OutbreakStatus;
import ph.aedesalert.model.Settings;

/**
 * Compares this week's incidence ratio with the locality's own recent baseline:
 * Alert at mean + k1 x SD and Epidemic at mean + k2 x SD (k1 and k2 are configurable).
 * This follows the DOH convention of alert and epidemic thresholds built from a locality's own
 * past incidence. A rolling baseline already contains the seasonal rise, so the defaults sit
 * one SD above the usual multi-year convention (2 and 3) to avoid flagging ordinary seasonal increases.
 */
public final class StatisticalClassifier implements OutbreakClassifier {
    private final Settings settings;

    public StatisticalClassifier(Settings settings) { this.settings = settings; }

    @Override
    public Classification classify(double[] rates, int[] cases, int index, long population) {
        int from = Math.max(0, index - settings.getBaselineWeeks());
        int n = index - from;
        if (n < settings.getMinBaselineWeeks()) return new Classification(OutbreakStatus.NORMAL, null, null, 0);

        double mean = 0;
        for (int i = from; i < index; i++) mean += rates[i];
        mean /= n;
        double var = 0;
        for (int i = from; i < index; i++) var += (rates[i] - mean) * (rates[i] - mean);
        double sd = Math.sqrt(var / n);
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
        return new Classification(status, alert, epidemic, z);
    }
}
