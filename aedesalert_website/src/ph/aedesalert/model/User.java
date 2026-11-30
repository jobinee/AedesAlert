package ph.aedesalert.model;

/**
 * ABSTRACTION + INHERITANCE: every visitor is a User. Subclasses decide what they may do,
 * and callers just ask the User (polymorphism) instead of checking which type it is.
 */
public abstract class User {
    private final String name;

    protected User(String name) { this.name = name; }

    public String getName() { return name; }

    /** Machine-readable role name. */
    public abstract String getRole();

    /** Whether this user may manage records, review reports, run scenarios and publish advisories. */
    public abstract boolean isAuthorized();
}
