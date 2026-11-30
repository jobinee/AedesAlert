package ph.aedesalert.model;

import java.util.Map;

import ph.aedesalert.core.Json;

/** A system-generated warning for health workers. {@code key} stops the same alert from being raised twice. */
public record Alert(long id, long ts, String time, String key, String locality, String level, String kind, String title, String message) {

    public static Alert fromMap(Map<String, Object> m) {
        return new Alert(Json.lng(m, "id"), Json.lng(m, "ts"), Json.str(m, "time"), Json.str(m, "key"), Json.str(m, "locality"),
                Json.str(m, "level"), Json.str(m, "kind"), Json.str(m, "title"), Json.str(m, "message"));
    }
}
