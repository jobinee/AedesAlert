package ph.aedesalert.analytics;

/** Direction of travel for a locality: week-on-week change, consecutive weekly rises and overall direction. */
public record Trend(double weekChangePct, int consecutiveRises, String direction, double zScore) {}
