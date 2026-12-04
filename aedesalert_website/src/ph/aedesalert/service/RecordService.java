package ph.aedesalert.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

import ph.aedesalert.core.ApiException;
import ph.aedesalert.core.Csv;
import ph.aedesalert.model.Locality;
import ph.aedesalert.model.MorbidityWeek;
import ph.aedesalert.model.WeeklyRecord;

/** Holds localities and weekly dengue records (flat CSV files) and validates everything that goes in. */
public final class RecordService {
    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");

    public record Issue(int line, String level, String message) {}
    public record ImportResult(int total, int accepted, int replaced, int rejected, boolean dryRun, List<Issue> issues) {}
    private record Raw(int line, String locality, String year, String week, String cases, String source) {}

    private final Path recordsFile, localitiesFile;
    private final Map<String, Locality> localities = new LinkedHashMap<>();
    private final List<WeeklyRecord> records = new ArrayList<>();

    public RecordService(Path recordsFile, Path localitiesFile) throws IOException {
        this.recordsFile = recordsFile;
        this.localitiesFile = localitiesFile;
        for (String[] c : rowsOf(localitiesFile)) {
            try { Locality l = Locality.fromRow(c); localities.put(l.getId(), l); }
            catch (RuntimeException e) { System.err.println("Skipped bad locality row: " + String.join(",", c)); }
        }
        for (String[] c : rowsOf(recordsFile)) {
            try { records.add(new WeeklyRecord(c[0], Integer.parseInt(c[1]), Integer.parseInt(c[2]), Integer.parseInt(c[3]), c.length > 4 ? c[4] : "")); }
            catch (RuntimeException e) { System.err.println("Skipped bad record row: " + String.join(",", c)); }
        }
    }

    private static List<String[]> rowsOf(Path file) throws IOException {
        if (!Files.exists(file)) return List.of();
        List<String[]> rows = Csv.parse(Files.readString(file, StandardCharsets.UTF_8));
        return rows.isEmpty() ? rows : rows.subList(1, rows.size());
    }

    // ------------------------------------------------------------------ localities

    public synchronized List<Locality> localities() { return new ArrayList<>(localities.values()); }

    public synchronized Locality locality(String id) {
        Locality l = id == null ? null : localities.get(id.toLowerCase(Locale.ROOT));
        if (l == null) throw ApiException.notFound("Unknown locality '" + id + "'.");
        return l;
    }

    public synchronized Locality addLocality(String name, String level, long population, double lat, double lon) {
        Locality l = new Locality(Locality.slug(name), name, level, population, lat, lon);
        if (localities.containsKey(l.getId())) throw ApiException.badRequest("A locality named '" + l.getName() + "' already exists.");
        localities.put(l.getId(), l);
        StringBuilder sb = new StringBuilder("id,name,level,population,latitude,longitude\n");
        for (Locality x : localities.values())
            sb.append(Csv.line(x.getId(), x.getName(), x.getLevel(), x.getPopulation(), x.getLatitude(), x.getLongitude())).append('\n');
        write(localitiesFile, sb);
        return l;
    }

    // ------------------------------------------------------------------ records

    public synchronized List<WeeklyRecord> history(String localityId) {
        List<WeeklyRecord> out = new ArrayList<>();
        for (WeeklyRecord r : records) if (r.getLocality().equals(localityId)) out.add(r);
        Collections.sort(out);
        return out;
    }

    public synchronized void delete(String localityId, int year, int week) {
        if (!records.removeIf(r -> r.getLocality().equals(localityId) && r.getYear() == year && r.getWeek() == week))
            throw ApiException.notFound("No record for that week.");
        persist();
    }

    /** Import a CSV with the columns locality, year, week, cases (and optional source). */
    public synchronized ImportResult importCsv(String text, boolean replace, boolean dryRun) {
        List<String[]> rows = Csv.parse(text);
        if (rows.isEmpty()) throw ApiException.badRequest("The file is empty.");
        List<String> header = new ArrayList<>();
        for (String h : rows.get(0)) header.add(h.toLowerCase(Locale.ROOT));
        int cl = header.indexOf("locality"), cy = header.indexOf("year"), cw = header.indexOf("week"), cc = header.indexOf("cases"), cs = header.indexOf("source");
        if (cl < 0 || cy < 0 || cw < 0 || cc < 0) throw ApiException.badRequest("The first row must name the columns: locality, year, week, cases.");
        List<Raw> raws = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            String[] r = rows.get(i);
            raws.add(new Raw(i + 1, cell(r, cl), cell(r, cy), cell(r, cw), cell(r, cc), cell(r, cs)));
        }
        return process(raws, replace, dryRun);
    }

    public synchronized ImportResult addOne(String locality, String year, String week, String cases, boolean replace) {
        return process(List.of(new Raw(1, locality, year, week, cases, "")), replace, false);
    }

    private static String cell(String[] row, int i) { return i >= 0 && i < row.length ? row[i].trim() : ""; }

    private ImportResult process(List<Raw> raws, boolean replace, boolean dryRun) {
        List<Issue> issues = new ArrayList<>();
        List<WeeklyRecord> accepted = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        Set<String> existing = new HashSet<>();
        for (WeeklyRecord r : records) existing.add(r.key());
        LocalDate today = LocalDate.now(MANILA);
        int rejected = 0, replaced = 0;

        for (Raw raw : raws) {
            try {
                if (raw.locality().isEmpty() || raw.year().isEmpty() || raw.week().isEmpty() || raw.cases().isEmpty())
                    throw new IllegalArgumentException("Missing value: locality, year, week and cases are all required.");
                Locality loc = localities.get(raw.locality().toLowerCase(Locale.ROOT));
                if (loc == null) throw new IllegalArgumentException("Unknown locality '" + raw.locality() + "'. Add it on the Records page first.");
                WeeklyRecord rec = new WeeklyRecord(loc.getId(), whole(raw.year(), "year"), whole(raw.week(), "week"), whole(raw.cases(), "cases"),
                        raw.source().isEmpty() ? "Barangay health worker" : raw.source());
                if (rec.getWeek() > MorbidityWeek.weeksIn(rec.getYear()))
                    throw new IllegalArgumentException(rec.getYear() + " has only " + MorbidityWeek.weeksIn(rec.getYear()) + " morbidity weeks.");
                if (MorbidityWeek.start(rec.getYear(), rec.getWeek()).isAfter(today)) throw new IllegalArgumentException("That week has not started yet.");
                if (rec.getCases() > loc.getPopulation()) throw new IllegalArgumentException("Cases cannot exceed the population of " + loc.getName() + ".");
                Integer firstLine = seen.putIfAbsent(rec.key(), raw.line());
                if (firstLine != null) throw new IllegalArgumentException("Duplicate week: the same locality and week also appear on line " + firstLine + ".");
                boolean exists = existing.contains(rec.key());
                if (exists && !replace) throw new IllegalArgumentException("Duplicate week: " + MorbidityWeek.label(rec.getYear(), rec.getWeek()) + " is already recorded. Tick 'Replace existing weeks' to overwrite it.");
                if (exists) replaced++;
                jumpWarning(rec, raw.line(), issues);
                accepted.add(rec);
            } catch (IllegalArgumentException e) {
                rejected++;
                issues.add(new Issue(raw.line(), "ERROR", e.getMessage()));
            }
        }
        if (!dryRun && !accepted.isEmpty()) {
            Set<String> keys = new HashSet<>();
            for (WeeklyRecord r : accepted) keys.add(r.key());
            records.removeIf(r -> keys.contains(r.key()));
            records.addAll(accepted);
            persist();
        }
        return new ImportResult(raws.size(), accepted.size(), replaced, rejected, dryRun, issues);
    }

    private static int whole(String s, String field) {
        try { return Integer.parseInt(s); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("'" + s + "' is not a valid whole number for " + field + "."); }
    }

    /** Flags (but does not reject) a count that is three times the previous week, which is often a typing slip. */
    private void jumpWarning(WeeklyRecord rec, int line, List<Issue> issues) {
        WeeklyRecord prev = null;
        for (WeeklyRecord r : records)
            if (r.getLocality().equals(rec.getLocality()) && r.compareTo(rec) < 0 && (prev == null || r.compareTo(prev) > 0)) prev = r;
        if (prev != null && prev.getCases() >= 5 && rec.getCases() >= prev.getCases() * 3)
            issues.add(new Issue(line, "WARNING", "Unusual jump: " + rec.getCases() + " cases after " + prev.getCases() + " the previous recorded week. Please double-check."));
    }

    /**
     * Lists weeks that are missing between recorded weeks. Missing weeks are left out of the analysis,
     * never counted as zero, so a week with no cases should be entered as 0.
     */
    public synchronized List<String> dataQuality(String localityId) {
        List<String> warnings = new ArrayList<>();
        WeeklyRecord prev = null;
        for (WeeklyRecord r : history(localityId)) {
            if (prev != null) {
                long gap = ChronoUnit.WEEKS.between(MorbidityWeek.start(prev.getYear(), prev.getWeek()), MorbidityWeek.start(r.getYear(), r.getWeek())) - 1;
                if (gap > 0) warnings.add(gap + " missing week(s) between " + MorbidityWeek.label(prev.getYear(), prev.getWeek()) + " and " + MorbidityWeek.label(r.getYear(), r.getWeek())
                        + ". These weeks are left out of the analysis. If a week had no cases, enter 0 for it.");
            }
            prev = r;
        }
        return warnings;
    }

    private void persist() {
        StringBuilder sb = new StringBuilder("locality,year,week,cases,source\n");
        List<WeeklyRecord> sorted = new ArrayList<>(records);
        sorted.sort(Comparator.comparing(WeeklyRecord::getLocality).thenComparing(Comparator.naturalOrder()));
        for (WeeklyRecord r : sorted) sb.append(Csv.line(r.getLocality(), r.getYear(), r.getWeek(), r.getCases(), r.getSource())).append('\n');
        write(recordsFile, sb);
    }

    public synchronized String exportCsv(String localityId) {
        StringBuilder sb = new StringBuilder("locality,year,week,cases,source\n");
        for (WeeklyRecord r : history(localityId)) sb.append(Csv.line(r.getLocality(), r.getYear(), r.getWeek(), r.getCases(), r.getSource())).append('\n');
        return sb.toString();
    }

    /** Writes a temporary file first and then swaps it in, so a crash mid-save cannot leave a half-written file. */
    private static void write(Path file, CharSequence text) {
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { throw new IllegalStateException("Could not write " + file, e); }
    }
}
