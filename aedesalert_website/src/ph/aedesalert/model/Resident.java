package ph.aedesalert.model;

/** An anonymous member of the public: can read information and submit community reports. */
public class Resident extends User {
    public Resident() { super("Resident"); }

    @Override public String getRole() { return "RESIDENT"; }

    @Override public boolean isAuthorized() { return false; }
}
