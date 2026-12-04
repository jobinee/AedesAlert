package ph.aedesalert.analytics;

/**
 * Direction of travel for a locality, worked out only from consecutive morbidity weeks.
 *
 * @param weekChangePct      change from the previous week, or null when the previous week is missing
 * @param consecutiveRises   weekly rises in a row, stopping at the first missing week
 * @param direction          RISING, FALLING or STABLE from the last 6 weeks, or UNKNOWN when any of them is missing
 * @param missingRecentWeeks weeks missing from the last 6 morbidity weeks (never counted as zero cases)
 */
public record Trend(Double weekChangePct, int consecutiveRises, String direction, double zScore, int missingRecentWeeks) {}
