package ph.aedesalert.intervention;

/** INHERITANCE: DOH "Search and destroy" / 4 o'clock habit, delivered as house-to-house community mobilisation. */
public final class CleanUpDrive extends Intervention {

    public CleanUpDrive() {
        super("cleanup", "Clean-up drive (search and destroy, 4 o'clock habit)",
                "Barangay-wide removal and covering of water containers, tires and canals, with house-to-house community mobilisation, repeated every 4 weeks.",
                "Camino Verde cluster randomised trial (Andersson et al., BMJ 2015;351:h3267): community mobilisation lowered recent dengue infection in children by 29.5% (95% CI 3.8% to 55.3%). "
                        + "DOH Enhanced 4S, first S: Search and destroy breeding sites.",
                Evidence.MODERATE, 0.038, 0.295, 0.553, 0.02, 15, 4);
    }

    /** Needs a couple of weeks before fewer larvae become fewer biting adults. */
    @Override
    protected double timing(int week, Situation s) { return week == 1 ? 0.25 : week == 2 ? 0.6 : 1.0; }
}
