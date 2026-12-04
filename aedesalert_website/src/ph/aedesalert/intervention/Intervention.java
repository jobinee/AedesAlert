package ph.aedesalert.intervention;

/**
 * ABSTRACTION: a dengue prevention measure described by (1) how much it lowers cases when fully
 * applied, taken from a cited source, and (2) how its effect builds up over the weeks, which each
 * subclass decides by overriding {@link #timing}. The simulator only ever talks to this type.
 * ENCAPSULATION: the effect sizes and worker-days are private and read-only.
 * Peso costs are deliberately not modelled: there are no published local unit prices, and a
 * placeholder price multiplied over a whole province gives a misleading budget figure.
 */
public abstract class Intervention {

    /**
     * How strong the published evidence is. Used to explain the expected value, never hidden.
     * NOT_ESTIMATED means no study has measured an effect on cases, so none is counted.
     */
    public enum Evidence { MODERATE, LOW, NOT_ESTIMATED }

    /** Which end of the published range to use. */
    public enum Variant { LOW, EXPECTED, HIGH }

    private final String id, name, description, source;
    private final Evidence evidence;
    private final double low, expected, high;          // fraction of cases prevented at 100% coverage
    private final double workerDaysPerHousehold;       // planning assumption
    private final int roundEveryWeeks;                 // how often the activity must be repeated

    protected Intervention(String id, String name, String description, String source, Evidence evidence,
                           double low, double expected, double high,
                           double workerDaysPerHousehold, int roundEveryWeeks) {
        this.id = id; this.name = name; this.description = description; this.source = source; this.evidence = evidence;
        this.low = low; this.expected = expected; this.high = high;
        this.workerDaysPerHousehold = workerDaysPerHousehold;
        this.roundEveryWeeks = roundEveryWeeks;
    }

    /**
     * POLYMORPHISM: share (0 to 1) of the full effect that is working in the given week (1 = first week
     * after the activity starts). Each intervention has its own ramp-up and its own conditions.
     */
    protected abstract double timing(int week, Situation situation);

    /** A warning to show next to the result when the measure is a poor fit for the situation, otherwise null. */
    public String caution(Situation situation) { return null; }

    /** False when no effect on cases has been measured; the simulator then counts no cases prevented. */
    public final boolean isEstimated() { return evidence != Evidence.NOT_ESTIMATED; }

    /** Fraction of that week's cases prevented (always 0 for a measure whose effect is not estimated). */
    public final double weeklyEffect(int week, double coverage, Situation situation, Variant variant) {
        if (!isEstimated()) return 0;
        double full = switch (variant) { case LOW -> low; case EXPECTED -> expected; case HIGH -> high; };
        return full * timing(week, situation) * Math.max(0, Math.min(1, coverage));
    }

    public final int rounds(int horizonWeeks) { return (int) Math.ceil(horizonWeeks / (double) roundEveryWeeks); }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getSource() { return source; }
    public Evidence getEvidence() { return evidence; }
    public double getLow() { return low; }
    public double getExpected() { return expected; }
    public double getHigh() { return high; }
    public double getWorkerDaysPerHousehold() { return workerDaysPerHousehold; }
    public int getRoundEveryWeeks() { return roundEveryWeeks; }
}
