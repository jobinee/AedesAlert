package ph.aedesalert.intervention;

import ph.aedesalert.model.OutbreakStatus;

/**
 * INHERITANCE: fogging/misting, which DOH allows only in hotspots. Its timing rule is the DOH criterion itself.
 * No trial has measured its effect on dengue cases, so it is NOT_ESTIMATED: the simulator counts no cases
 * prevented and shows only the worker-days it would take.
 */
public final class HotspotFogging extends Intervention {

    public HotspotFogging() {
        super("fogging", "Targeted fogging or spraying (hotspots only)",
                "Space spraying in the streets where cases are rising, repeated every 2 weeks while the hotspot lasts.",
                "DOH Enhanced 4S supports fogging only where cases have risen for two consecutive weeks. "
                        + "Bowman et al. (PLoS Negl Trop Dis 2016) found no randomised trial of fogging against dengue cases, and Esu et al. (Trop Med Int Health 2010) found no clear evidence it works alone. "
                        + "Because no effect on cases has been measured, AedesAlert does not estimate one.",
                Evidence.NOT_ESTIMATED, 0.0, 0.0, 0.0, 0.01, 2);
    }

    private boolean eligible(Situation s) { return s.consecutiveRises() >= 2 && s.status() != OutbreakStatus.NORMAL; }

    /** Active only when the DOH hotspot criterion is met (its effect on cases is still not estimated). */
    @Override
    protected double timing(int week, Situation s) { return eligible(s) ? 1.0 : 0.0; }

    @Override
    public String caution(Situation s) {
        return eligible(s)
                ? "Effect on cases not estimated: no trial has shown that fogging reduces dengue cases. Only the worker-days are counted."
                : "Not recommended here: DOH supports fogging only in hotspots where cases rose for two consecutive weeks and the area is above Normal. Only the worker-days are counted.";
    }
}