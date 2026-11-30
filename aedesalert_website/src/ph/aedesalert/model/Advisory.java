package ph.aedesalert.model;

import java.util.Map;

import ph.aedesalert.core.Json;

/** An announcement published by a health worker for residents. {@code locality} is an id or "all". */
public record Advisory(long id, long ts, String time, String locality, String level, String title, String message, String author) {

    public static Advisory fromMap(Map<String, Object> m) {
        return new Advisory(Json.lng(m, "id"), Json.lng(m, "ts"), Json.str(m, "time"), Json.str(m, "locality"),
                Json.str(m, "level"), Json.str(m, "title"), Json.str(m, "message"), Json.str(m, "author"));
    }
}
