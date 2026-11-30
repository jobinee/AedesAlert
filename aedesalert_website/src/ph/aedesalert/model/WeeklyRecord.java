package ph.aedesalert.model;

/**
 * Confirmed dengue cases reported by one locality for one morbidity week.
 * ENCAPSULATION: immutable, and it cannot be created with an impossible week or a negative count.
 */
public final class WeeklyRecord implements Comparable<WeeklyRecord> {
    private final String locality;
    private final int year;
    private final int week;
    private final int cases;
    private final String source;

    public WeeklyRecord(String locality, int year, int week, int cases, String source) {
        if (locality == null || locality.isBlank()) throw new IllegalArgumentException("Locality is required.");
        if (year < 2000 || year > 2100) throw new IllegalArgumentException("Year " + year + " is not between 2000 and 2100.");
        if (week < 1 || week > 53) throw new IllegalArgumentException("Week " + week + " is not between 1 and 53.");
        if (cases < 0) throw new IllegalArgumentException("Cases cannot be negative.");
        this.locality = locality;
        this.year = year;
        this.week = week;
        this.cases = cases;
        this.source = source == null || source.isBlank() ? "Barangay health worker" : source.trim();
    }

    public String getLocality() { return locality; }
    public int getYear() { return year; }
    public int getWeek() { return week; }
    public int getCases() { return cases; }
    public String getSource() { return source; }

    public String key() { return locality + "|" + year + "|" + week; }

    @Override
    public int compareTo(WeeklyRecord o) { return year != o.year ? Integer.compare(year, o.year) : Integer.compare(week, o.week); }
}
