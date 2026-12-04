package ph.aedesalert.service;

import java.util.List;
import java.util.Optional;

import ph.aedesalert.analytics.WeekPoint;
import ph.aedesalert.model.OutbreakStatus;

/**
 * Alert when the outbreak status of the latest week differs from the previous recorded week.
 * If weeks are missing in between, the alert says so, because the change did not happen in one week.
 */
public final class StatusChangeRule implements AlertRule {

    @Override
    public Optional<Draft> check(Context c) {
        List<WeekPoint> s = c.analysis().series();
        if (s.size() < 2) return Optional.empty();
        WeekPoint now = s.get(s.size() - 1), before = s.get(s.size() - 2);
        if (now.status() == before.status()) return Optional.empty();

        String name = c.locality().getName();
        boolean worse = now.status().isHigherThan(before.status());
        String level = now.status() == OutbreakStatus.EPIDEMIC ? "CRITICAL" : worse ? "WARNING" : "INFO";
        String title = name + " is now at " + now.status().getLabel() + " level";
        String message = String.format("%s moved from %s to %s in %s: %d cases, %.1f per 100,000 residents (about 1 in %,d).",
                name, before.status().getLabel(), now.status().getLabel(), now.label(), now.cases(), now.per100k(), now.oneIn());
        if (now.missingBefore() > 0)
            message += String.format(" The previous recorded week was %s; %d week(s) in between have no record, so this is not a one-week change.",
                    before.label(), now.missingBefore());
        return Optional.of(new Draft("STATUS:" + c.locality().getId() + ":" + now.year() + "-" + now.week() + ":" + now.status(),
                level, "STATUS_CHANGE", title, message));
    }
}
