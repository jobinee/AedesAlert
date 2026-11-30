package ph.aedesalert.service;

import java.io.IOException;
import java.util.Optional;

/**
 * ABSTRACTION: "something that can check a username and password". AuthService does not care
 * whether the answer comes from a web API or a local list (polymorphism), so the login source can be swapped in config.
 */
public interface AuthProvider {
    /** Returns the person's display name when the credentials are valid, or empty when they are not. */
    Optional<String> authenticate(String username, String password) throws IOException, InterruptedException;
}
