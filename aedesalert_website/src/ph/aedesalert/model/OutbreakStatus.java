package ph.aedesalert.model;

/** The three outbreak levels used across the system. */
public enum OutbreakStatus {
    NORMAL("Normal"), ALERT("Alert"), EPIDEMIC("Epidemic");

    private final String label;

    OutbreakStatus(String label) { this.label = label; }

    public String getLabel() { return label; }

    public boolean isHigherThan(OutbreakStatus other) { return ordinal() > other.ordinal(); }
}
