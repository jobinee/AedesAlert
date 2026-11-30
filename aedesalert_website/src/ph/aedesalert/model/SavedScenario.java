package ph.aedesalert.model;

import java.util.List;
import java.util.Map;

import ph.aedesalert.core.Json;

/** A response scenario a health worker chose to keep, with the headline results at the time it was run. */
public record SavedScenario(long id, long ts, String time, String name, String locality, int horizon,
                            List<Object> picks, Map<String, Object> summary) {

    public static SavedScenario fromMap(Map<String, Object> m) {
        return new SavedScenario(Json.lng(m, "id"), Json.lng(m, "ts"), Json.str(m, "time"), Json.str(m, "name"),
                Json.str(m, "locality"), (int) Json.num(m, "horizon", 8), Json.asList(m.get("picks")), Json.asMap(m.get("summary")));
    }
}
