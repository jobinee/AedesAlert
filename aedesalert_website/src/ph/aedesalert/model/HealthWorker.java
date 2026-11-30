package ph.aedesalert.model;

/** A signed-in barangay health worker with full access to the management tools. */
public class HealthWorker extends User {
    private final String username;

    public HealthWorker(String username, String displayName) {
        super(displayName == null || displayName.isBlank() ? username : displayName);
        this.username = username;
    }

    public String getUsername() { return username; }

    @Override public String getRole() { return "BARANGAY_HEALTH_WORKER"; }

    @Override public boolean isAuthorized() { return true; }
}
