package ph.aedesalert.service;

import java.util.Optional;

import ph.aedesalert.analytics.Trend;
import ph.aedesalert.analytics.WeekPoint;
import ph.aedesalert.model.OutbreakStatus;

/**
 * Alert when cases rise for two weeks in a row while the area is above Normal.
 * That is the DOH Enhanced 4S condition under which fogging in a hotspot is supported.
 * Rises are only counted across consecutive morbidity weeks (see TrendAnalyzer), so a missing week
 * can never make two separate increases look like a run.
 */
public final class RisingTrendRule implements AlertRule {

    @Override
    public Optional<Draft> check(Context c) {
        Trend t = c.analysis().trend();
        WeekPoint now = c.analysis().latest();
        if (now == null || t.consecutiveRises() < 2 || now.status() == OutbreakStatus.NORMAL) return Optional.empty();

        String name = c.locality().getName();
        return Optional.of(new Draft("TREND:" + c.locality().getId() + ":" + now.year() + "-" + now.week(), "WARNING", "RISING_TREND",
                "Cases in " + name + " rose for " + t.consecutiveRises() + " weeks in a row",
                String.format("The ratio is now %.1f per 100,000 (%+.0f%% on the previous week) and the area is at %s level. "
                        + "Under DOH's Enhanced 4S, targeted fogging in hotspots is supported after two consecutive weeks of increase; step up search-and-destroy and early consultation messaging.",
                        now.per100k(), t.weekChangePct(), now.status().getLabel())));
    }
}
