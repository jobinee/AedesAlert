package ph.aedesalert.intervention;

import ph.aedesalert.model.OutbreakStatus;

/** What the simulator knows about a locality today: projected weekly cases without any new action, and its status. */
public record Situation(double[] baseline, OutbreakStatus status, int consecutiveRises, long households) {}
