package ph.aedesalert.intervention;

import ph.aedesalert.model.OutbreakStatus;

/** INHERITANCE: fogging/misting, which DOH allows only in hotspots. Its timing rule is the DOH criterion itself. */
public final class HotspotFogging extends Intervention {

    public HotspotFogging() {
        super("fogging", "Targeted fogging or spraying (hotspots only)",
                "Space spraying in the streets where cases are rising, repeated every 2 weeks while the hotspot lasts.",
                "DOH Enhanced 4S supports fogging only where cases have risen for two consecutive weeks. "
                        + "Bowman et al. (PLoS Negl Trop Dis 2016) found no randomised trial of fogging against dengue cases, and Esu et al. (Trop Med Int Health 2010) found no clear evidence it works alone. "
                        + "The 5% effect is a planning placeholder, not a measured value.",
                Evidence.ASSUMPTION, 0.0, 0.05, 0.15, 0.01, 60, 2);
    }

    private boolean eligible(Situation s) { return s.consecutiveRises() >= 2 && s.status() != OutbreakStatus.NORMAL; }

    /** Counts only when the DOH hotspot criterion is met. */
    @Override
    protected double timing(int week, Situation s) { return eligible(s) ? 1.0 : 0.0; }

    @Override
    public String caution(Situation s) {
        return eligible(s) ? null
                : "No benefit counted: DOH supports fogging only in hotspots where cases rose for two consecutive weeks and the area is above Normal.";
    }
}
