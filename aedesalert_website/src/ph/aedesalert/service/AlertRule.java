package ph.aedesalert.service;

import java.util.Optional;

import ph.aedesalert.analytics.Analysis;
import ph.aedesalert.model.Locality;
import ph.aedesalert.service.WeatherService.Weather;

/**
 * ABSTRACTION + POLYMORPHISM: each rule decides on its own whether something deserves an alert.
 * AlertService runs every rule in the same way, so adding a rule never changes AlertService.
 */
public interface AlertRule {

    record Context(Locality locality, Analysis analysis, Weather weather) {}

    /** A rule's suggestion. {@code key} must be the same for the same situation so it is not alerted twice. */
    record Draft(String key, String level, String kind, String title, String message) {}

    Optional<Draft> check(Context context);
}
