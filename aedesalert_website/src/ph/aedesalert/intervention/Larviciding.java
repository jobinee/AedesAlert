package ph.aedesalert.intervention;

/** INHERITANCE: treating water containers that cannot be emptied (Bti or other approved larvicide). */
public final class Larviciding extends Intervention {

    public Larviciding() {
        super("larvicide", "Larviciding of water containers",
                "Approved larvicide (for example Bti) added to storage containers that cannot be emptied or covered, re-applied every 8 weeks.",
                "A Bti field programme in Cambodia (PLoS Negl Trop Dis 2016, 2 cycles in the monsoon, full coverage) saw 48% fewer cases than the year before. "
                        + "That was a before-after design, so the expected value is halved (24%). The low value halves it again (12%), because Boyce et al. found the evidence on dengue cases very limited; it is a cautious judgment, not a measured result. Boyce et al. 2013 (Trop Med Int Health 18:564-577) found Bti cuts immature Aedes but evidence on dengue cases is very limited.",
                Evidence.LOW, 0.12, 0.24, 0.48, 0.04, 8);
    }

    @Override
    protected double timing(int week, Situation s) { return week == 1 ? 0.5 : 1.0; }
}
