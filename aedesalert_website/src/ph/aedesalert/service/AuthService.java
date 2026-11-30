package ph.aedesalert.service;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

import ph.aedesalert.core.ApiException;
import ph.aedesalert.model.HealthWorker;
import ph.aedesalert.model.Resident;
import ph.aedesalert.model.User;

/**
 * Signs health workers in. The login API proves who someone is (authentication); the allow-list
 * decides whether that person may use AedesAlert as a health worker (authorisation).
 */
public final class AuthService {
    public static final String COOKIE = "AEDES_SESSION";
    private static final int MAX_FAILURES = 5;
    private static final Duration FAILURE_WINDOW = Duration.ofMinutes(5);

    private record Session(HealthWorker user, Instant expires) {}

    private final AuthProvider provider;
    private final Set<String> allowed;
    private final Duration sessionLength;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> sessions = new HashMap<>();
    private final Map<String, Deque<Instant>> failures = new HashMap<>();

    public AuthService(AuthProvider provider, Set<String> allowedUsernames, Duration sessionLength) {
        this.provider = provider;
        this.allowed = allowedUsernames;
        this.sessionLength = sessionLength;
    }

    public Duration getSessionLength() { return sessionLength; }

    /** Returns a new session token, or throws ApiException with a message the person can act on. */
    public synchronized String login(String username, String password) {
        if (username.isBlank() || password.isEmpty()) throw ApiException.badRequest("Enter both your username and password.");
        Deque<Instant> recent = failures.computeIfAbsent(username, k -> new ArrayDeque<>());
        recent.removeIf(t -> t.isBefore(Instant.now().minus(FAILURE_WINDOW)));
        if (recent.size() >= MAX_FAILURES) throw ApiException.tooMany("Too many failed attempts. Wait a few minutes and try again.");

        Optional<String> name;
        try {
            name = provider.authenticate(username, password);
        } catch (IOException e) {
            throw new ApiException(502, "The login service could not be reached. Check your internet connection and try again.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(502, "The login request was interrupted. Try again.");
        }
        if (name.isEmpty()) {
            recent.add(Instant.now());
            throw ApiException.unauthorized("Username or password is incorrect.");
        }
        if (!allowed.isEmpty() && !allowed.contains(username))
            throw ApiException.forbidden("This account is not registered as a barangay health worker for AedesAlert.");

        recent.clear();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, new Session(new HealthWorker(username, name.get()), Instant.now().plus(sessionLength)));
        return token;
    }

    /** Polymorphism: always returns a User; callers never check which kind it is. */
    public synchronized User userFor(String token) {
        Session s = token == null ? null : sessions.get(token);
        if (s != null && s.expires().isBefore(Instant.now())) { sessions.remove(token); s = null; }
        return s == null ? new Resident() : s.user();
    }

    public synchronized void logout(String token) { if (token != null) sessions.remove(token); }
}
