package ph.aedesalert.analytics;

/**
 * The ratio of dengue cases to population. Outbreak status is always judged on this ratio
 * (never on raw counts), so a barangay of 5,000 people and a province of 3 million are comparable.
 */
public record IncidenceRatio(int cases, long population) {

    /** Cases per 100,000 residents (the usual way to report incidence). */
    public double per100k() { return population <= 0 ? 0 : cases * 100_000.0 / population; }

    /** "1 in N": one case for every N residents (0 when there are no cases). */
    public long oneIn() { return cases <= 0 ? 0 : Math.round((double) population / cases); }
}
