package ph.aedesalert.analytics;

import ph.aedesalert.model.OutbreakStatus;

/**
 * ABSTRACTION: the analyzer only knows that "something" can turn a history of ratios into a status.
 * A different rule (for example DOH's multi-year same-week baseline) can be dropped in by
 * writing another implementation.
 */
public interface OutbreakClassifier {

    /**
     * Result for one week; thresholds are null when there is not enough history yet.
     * {@code baselineUsed} is how many recorded weeks the thresholds were built from.
     */
    record Classification(OutbreakStatus status, Double alertThreshold, Double epidemicThreshold, double zScore, int baselineUsed) {}

    /**
     * Classifies the week at {@code index}.
     *
     * @param rates      cases per 100,000 for every recorded week, oldest first
     * @param cases      raw case counts for the same weeks
     * @param weeks      {@link ph.aedesalert.model.MorbidityWeek#index} of the same weeks, so gaps can be seen
     * @param population residents in the locality
     */
    Classification classify(double[] rates, int[] cases, long[] weeks, int index, long population);
}
