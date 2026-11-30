package ph.aedesalert.intervention;

import java.util.List;

import ph.aedesalert.analytics.WeekPoint;

/** The "do nothing" projection: recent level carried forward with its recent growth, fading week by week. */
public final class Forecast {
    private static final double MAX_WEEKLY_GROWTH = 0.12;   // never assume more than +/-12% a week
    private static final double FADE = 0.85;                // growth shrinks by 15% each projected week

    private Forecast() {}

    public static double[] project(List<WeekPoint> series, int horizon) {
        double[] out = new double[horizon];
        int n = series.size();
        if (n == 0) return out;
        double level = mean(series, n - 3, n);
        double growth = 0;
        if (n >= 6) {
            double before = mean(series, n - 6, n - 3);
            if (before > 0 && level > 0) growth = Math.max(-MAX_WEEKLY_GROWTH, Math.min(MAX_WEEKLY_GROWTH, Math.pow(level / before, 1.0 / 3) - 1));
        }
        double value = series.get(n - 1).cases() > 0 ? (level + series.get(n - 1).cases()) / 2 : level;
        for (int w = 0; w < horizon; w++) {
            value *= 1 + growth * Math.pow(FADE, w);
            out[w] = value;
        }
        return out;
    }

    private static double mean(List<WeekPoint> s, int from, int to) {
        double sum = 0;
        for (int i = Math.max(0, from); i < to; i++) sum += s.get(i).cases();
        return sum / Math.max(1, to - Math.max(0, from));
    }
}
