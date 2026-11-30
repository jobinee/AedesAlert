package ph.aedesalert.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import ph.aedesalert.model.OutbreakStatus;
import ph.aedesalert.service.WeatherService.Weather;

/** Alert when weather strongly favours mosquito breeding and dengue is not at Normal level. */
public final class WeatherRiskRule implements AlertRule {

    @Override
    public Optional<Draft> check(Context c) {
        Weather w = c.weather();
        if (w == null || !w.available() || !w.risk().equals("HIGH") || c.analysis().latest() == null
                || c.analysis().latest().status() == OutbreakStatus.NORMAL) return Optional.empty();

        String name = c.locality().getName();
        String today = LocalDate.now(ZoneId.of("Asia/Manila")).toString();
        return Optional.of(new Draft("WEATHER:" + c.locality().getId() + ":" + today, "WARNING", "WEATHER_RISK",
                "Weather in " + name + " favours mosquito breeding",
                String.join(" ", w.reasons()) + " Dengue is already at " + c.analysis().latest().status().getLabel() + " level, so remind residents to empty and cover water containers."));
    }
}
