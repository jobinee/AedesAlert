package ph.aedesalert.analytics;

/**
 * Finds increases and unusual changes in a weekly series of ratios. Every comparison is between
 * consecutive morbidity weeks: a rise from MW 12 to MW 16 is not treated as a one-week rise.
 */
public final class TrendAnalyzer {
    private static final int DIRECTION_WEEKS = 6;   // last 3 weeks compared with the 3 before

    /**
     * @param rates cases per 100,000, oldest first
     * @param weeks {@link ph.aedesalert.model.MorbidityWeek#index} of the same records
     */
    public Trend analyze(double[] rates, long[] weeks, double zScore) {
        int n = rates.length;
        if (n == 0) return new Trend(null, 0, "UNKNOWN", 0, 0);
        int last = n - 1;

        // Week-on-week change only when the previous morbidity week was recorded.
        Double change = null;
        if (n > 1 && weeks[last] - weeks[last - 1] == 1)
            change = rates[last - 1] > 0 ? Math.round((rates[last] - rates[last - 1]) / rates[last - 1] * 1000) / 10.0 : 0.0;

        // Rises in a row, stopping at the first missing week.
        int rises = 0;
        for (int i = last; i > 0 && weeks[i] - weeks[i - 1] == 1 && rates[i] > rates[i - 1]; i--) rises++;

        // Weeks missing from the last 6 (weeks before the first record are not missing, just not reported yet).
        long windowStart = Math.max(weeks[last] - (DIRECTION_WEEKS - 1), weeks[0]);
        int present = 0;
        for (int i = last; i >= 0 && weeks[i] >= windowStart; i--) present++;
        int missing = (int) (weeks[last] - windowStart + 1) - present;

        // Direction needs all 6 consecutive weeks; otherwise it is UNKNOWN rather than a guess.
        String direction = "UNKNOWN";
        if (n >= DIRECTION_WEEKS && weeks[last] - weeks[last - DIRECTION_WEEKS + 1] == DIRECTION_WEEKS - 1) {
            double recent = (rates[last] + rates[last - 1] + rates[last - 2]) / 3, before = (rates[last - 3] + rates[last - 4] + rates[last - 5]) / 3;
            direction = "STABLE";
            if (before > 0 && recent > before * 1.10) direction = "RISING";
            else if (before > 0 && recent < before * 0.90) direction = "FALLING";
        }
        return new Trend(change, rises, direction, Math.round(zScore * 100) / 100.0, missing);
    }
}
