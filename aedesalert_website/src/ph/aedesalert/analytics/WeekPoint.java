package ph.aedesalert.analytics;

import ph.aedesalert.model.OutbreakStatus;

/**
 * One analysed week: the ratio, the thresholds that applied, and the resulting status.
 *
 * @param missingBefore  morbidity weeks with no record between the previous recorded week and this one
 * @param baselineUsed   recorded weeks inside the comparison window that the thresholds were built from
 * @param baselineWindow length of the comparison window in morbidity weeks (a setting, 12 by default)
 * @param complete       true when no week is missing from the comparison window. Weeks before the
 *                       area's first record are not counted as missing.
 */
public record WeekPoint(int year, int week, String label, int cases, double per100k, long oneIn,
                        OutbreakStatus status, Double alertThreshold, Double epidemicThreshold,
                        int missingBefore, int baselineUsed, int baselineWindow, boolean complete) {}
