package ph.aedesalert.intervention;

/** INHERITANCE: DOST ovicidal-larvicidal (OL) trap kits placed in homes and schools. */
public final class OvitrapProgram extends Intervention {

    public OvitrapProgram() {
        super("oltrap", "Ovicidal-larvicidal (OL) traps",
                "DOST-designed traps that catch eggs and kill larvae, placed in households and schools and replaced about every 8 weeks.",
                "DOST field reports (Philippine Daily Inquirer, 27 Jul 2012): cases fell 32% to 90% in select barangays, 85% in eight Calabarzon barangays, but only 6.4% in five Metro Manila cities. "
                        + "These are uncontrolled before-after reports, so the expected value is the lowest barangay result (32%) halved.",
                Evidence.LOW, 0.064, 0.16, 0.85, 0.02, 60, 8);
    }

    /** Traps need roughly two egg-laying cycles before they change the adult population. */
    @Override
    protected double timing(int week, Situation s) { return week == 1 ? 0.0 : week == 2 ? 0.5 : 1.0; }
}
