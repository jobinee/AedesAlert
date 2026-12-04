package ph.aedesalert.intervention;

import java.util.List;

import ph.aedesalert.analytics.WeekPoint;
import ph.aedesalert.model.MorbidityWeek;

/**
 * The "do nothing" projection: recent level carried forward with its recent growth, fading week by week.
 * Both 3-week blocks are taken by morbidity-week date. If any of those 6 weeks is missing, no growth is
 * assumed (the level is carried forward flat) instead of measuring growth across the gap.
 */
public final class Forecast {
    private static final double MAX_WEEKLY_GROWTH = 0.12;   // never assume more than +/-12% a week
    private static final double FADE = 0.85;                // growth shrinks by 15% each projected week

    private Forecast() {}

    public static double[] project(List<WeekPoint> series, int horizon) {
        double[] out = new double[horizon];
        int n = series.size();
        if (n == 0) return out;
        WeekPoint last = series.get(n - 1);
        long lastWeek = MorbidityWeek.index(last.year(), last.week());

        Block recent = block(series, lastWeek - 2, lastWeek), before = block(series, lastWeek - 5, lastWeek - 3);
        double level = recent.mean();
        double growth = 0;
        if (recent.count() == 3 && before.count() == 3 && before.mean() > 0 && level > 0)
            growth = Math.max(-MAX_WEEKLY_GROWTH, Math.min(MAX_WEEKLY_GROWTH, Math.pow(level / before.mean(), 1.0 / 3) - 1));
        double value = last.cases() > 0 ? (level + last.cases()) / 2 : level;
        for (int w = 0; w < horizon; w++) {
            value *= 1 + growth * Math.pow(FADE, w);
            out[w] = value;
        }
        return out;
    }

    private record Block(double mean, int count) {}

    /** Mean cases of the recorded weeks between two morbidity-week indexes (inclusive); missing weeks are left out. */
    private static Block block(List<WeekPoint> s, long from, long to) {
        double sum = 0;
        int count = 0;
        for (WeekPoint p : s) {
            long w = MorbidityWeek.index(p.year(), p.week());
            if (w >= from && w <= to) { sum += p.cases(); count++; }
        }
        return new Block(count == 0 ? 0 : sum / count, count);
    }
}
