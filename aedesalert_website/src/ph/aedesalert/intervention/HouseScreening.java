package ph.aedesalert.intervention;

/** INHERITANCE: window and door screens for the highest-risk households. */
public final class HouseScreening extends Intervention {

    public HouseScreening() {
        super("screening", "Window and door screening",
                "Insecticide-free or treated screens fitted to windows and doors of high-risk households. One-time installation.",
                "Bowman et al. meta-analysis (PLoS Negl Trop Dis 2016;10:e0004551): house screening odds ratio 0.22 for dengue (95% CI 0.05 to 0.93) from a small number of studies. "
                        + "The expected value is halved for that thin evidence base; the low value is the CI upper bound (7% fewer).",
                Evidence.LOW, 0.07, 0.39, 0.78, 0.15, 1500, 52);
    }

    /** Installation takes about two weeks to roll out. */
    @Override
    protected double timing(int week, Situation s) { return week == 1 ? 0.0 : week == 2 ? 0.5 : 1.0; }
}
