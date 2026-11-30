package ph.aedesalert.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Offline login for demos: users come from config as "username:password:Display Name" entries. */
public final class LocalAuthProvider implements AuthProvider {
    private final Map<String, String[]> users = new HashMap<>();

    public LocalAuthProvider(String entries) {
        for (String entry : entries.split(",")) {
            String[] p = entry.trim().split(":", 3);
            if (p.length >= 2) users.put(p[0], new String[]{p[1], p.length > 2 ? p[2] : p[0]});
        }
    }

    @Override
    public Optional<String> authenticate(String username, String password) {
        String[] u = users.get(username);
        boolean ok = u != null && MessageDigest.isEqual(u[0].getBytes(StandardCharsets.UTF_8), password.getBytes(StandardCharsets.UTF_8));
        return ok ? Optional.of(u[1]) : Optional.empty();
    }
}
