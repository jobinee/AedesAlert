package ph.aedesalert.analytics;

import ph.aedesalert.model.OutbreakStatus;

/** One analysed week: the ratio, the thresholds that applied, and the resulting status. */
public record WeekPoint(int year, int week, String label, int cases, double per100k, long oneIn,
                        OutbreakStatus status, Double alertThreshold, Double epidemicThreshold) {}
