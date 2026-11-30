package ph.aedesalert.service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import ph.aedesalert.core.ApiException;
import ph.aedesalert.core.JsonStore;
import ph.aedesalert.model.Advisory;
import ph.aedesalert.model.CommunityReport;

/** Resident reports of breeding sites, and the advisories health workers publish back to residents. */
public final class CommunityService {
    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    private static final Set<String> LEVELS = Set.of("INFO", "WARNING", "CRITICAL");

    private final JsonStore<CommunityReport> reports;
    private final JsonStore<Advisory> advisories;

    public CommunityService(JsonStore<CommunityReport> reports, JsonStore<Advisory> advisories) {
        this.reports = reports;
        this.advisories = advisories;
    }

    // ------------------------------------------------------------------ resident reports

    public CommunityReport submit(String locality, String location, String description, String contact) {
        if (location.length() < 3 || location.length() > 120) throw ApiException.badRequest("Describe where the site is (3 to 120 characters).");
        if (description.length() < 10 || description.length() > 500) throw ApiException.badRequest("Describe what you saw (10 to 500 characters).");
        if (contact.length() > 60) throw ApiException.badRequest("Contact details are limited to 60 characters.");
        OffsetDateTime now = OffsetDateTime.now(MANILA);
        return reports.add(id -> new CommunityReport(id, now.toInstant().toEpochMilli(), now.toString(), locality, location, description, contact, "PENDING", ""));
    }

    public List<CommunityReport> reports() {
        List<CommunityReport> all = reports.all();
        all.sort(Comparator.comparingLong(CommunityReport::getTs).reversed());
        return all;
    }

    public CommunityReport review(long id, String status, String note) {
        if (note.length() > 300) throw ApiException.badRequest("Notes are limited to 300 characters.");
        CommunityReport updated = reports.update(id, r -> r.withStatus(status, note));
        if (updated == null) throw ApiException.notFound("Report not found.");
        return updated;
    }

    // ------------------------------------------------------------------ advisories

    public Advisory publish(String locality, String level, String title, String message, String author) {
        if (!LEVELS.contains(level)) throw ApiException.badRequest("Level must be INFO, WARNING or CRITICAL.");
        if (title.length() < 3 || title.length() > 100) throw ApiException.badRequest("Title must be 3 to 100 characters.");
        if (message.length() < 10 || message.length() > 600) throw ApiException.badRequest("Message must be 10 to 600 characters.");
        OffsetDateTime now = OffsetDateTime.now(MANILA);
        return advisories.add(id -> new Advisory(id, now.toInstant().toEpochMilli(), now.toString(), locality, level, title, message, author));
    }

    /** Advisories for one locality (plus those addressed to everyone), newest first. */
    public List<Advisory> advisoriesFor(String locality) {
        List<Advisory> out = new ArrayList<>();
        for (Advisory a : advisories.all()) if (locality == null || a.locality().equals("all") || a.locality().equals(locality)) out.add(a);
        out.sort(Comparator.comparingLong(Advisory::ts).reversed());
        return out;
    }

    public List<Advisory> advisoriesSince(long ts) {
        List<Advisory> out = new ArrayList<>();
        for (Advisory a : advisories.all()) if (a.ts() > ts) out.add(a);
        out.sort(Comparator.comparingLong(Advisory::ts));
        return out;
    }

    public boolean removeAdvisory(long id) { return advisories.remove(id); }
}
