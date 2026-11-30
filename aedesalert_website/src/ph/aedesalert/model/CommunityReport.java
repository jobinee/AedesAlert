package ph.aedesalert.model;

import java.util.List;
import java.util.Map;

import ph.aedesalert.core.Json;

/**
 * A resident's report of a possible breeding site.
 * ENCAPSULATION: the status can only move through the allowed values, via {@link #withStatus}.
 */
public final class CommunityReport {
    public static final List<String> STATUSES = List.of("PENDING", "VERIFIED", "RESOLVED", "REJECTED");

    private final long id;
    private final long ts;
    private final String time, locality, location, description, contact, status, note;

    public CommunityReport(long id, long ts, String time, String locality, String location, String description,
                           String contact, String status, String note) {
        if (!STATUSES.contains(status)) throw new IllegalArgumentException("Status must be one of " + STATUSES + ".");
        this.id = id; this.ts = ts; this.time = time; this.locality = locality; this.location = location;
        this.description = description; this.contact = contact; this.status = status; this.note = note;
    }

    public static CommunityReport fromMap(Map<String, Object> m) {
        return new CommunityReport(Json.lng(m, "id"), Json.lng(m, "ts"), Json.str(m, "time"), Json.str(m, "locality"),
                Json.str(m, "location"), Json.str(m, "description"), Json.str(m, "contact"), Json.str(m, "status"), Json.str(m, "note"));
    }

    public CommunityReport withStatus(String newStatus, String newNote) {
        return new CommunityReport(id, ts, time, locality, location, description, contact, newStatus, newNote);
    }

    public long getId() { return id; }
    public long getTs() { return ts; }
    public String getTime() { return time; }
    public String getLocality() { return locality; }
    public String getLocation() { return location; }
    public String getDescription() { return description; }
    public String getContact() { return contact; }
    public String getStatus() { return status; }
    public String getNote() { return note; }
}
