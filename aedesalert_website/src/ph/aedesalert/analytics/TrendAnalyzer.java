package ph.aedesalert.analytics;

/** Finds increases and unusual changes in a weekly series of ratios. */
public final class TrendAnalyzer {

    public Trend analyze(double[] rates, double zScore) {
        int n = rates.length;
        if (n == 0) return new Trend(0, 0, "STABLE", 0);

        double change = n > 1 && rates[n - 2] > 0 ? (rates[n - 1] - rates[n - 2]) / rates[n - 2] * 100 : 0;
        int rises = 0;
        for (int i = n - 1; i > 0 && rates[i] > rates[i - 1]; i--) rises++;

        String direction = "STABLE";
        if (n >= 6) {
            double recent = (rates[n - 1] + rates[n - 2] + rates[n - 3]) / 3, before = (rates[n - 4] + rates[n - 5] + rates[n - 6]) / 3;
            if (before > 0 && recent > before * 1.10) direction = "RISING";
            else if (before > 0 && recent < before * 0.90) direction = "FALLING";
        }
        return new Trend(Math.round(change * 10) / 10.0, rises, direction, Math.round(zScore * 100) / 100.0);
    }
}
