package ph.aedesalert.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import ph.aedesalert.core.Json;

/** Login through a web API. The default is the free DummyJSON auth API (POST /auth/login). */
public final class ApiAuthProvider implements AuthProvider {
    private final String loginUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public ApiAuthProvider(String loginUrl) { this.loginUrl = loginUrl; }

    @Override
    public Optional<String> authenticate(String username, String password) throws IOException, InterruptedException {
        String body = Json.stringify(Json.obj("username", username, "password", password, "expiresInMins", 30));
        HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(loginUrl)).timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 400 || res.statusCode() == 401) return Optional.empty();
        if (res.statusCode() != 200) throw new IOException("Login service answered HTTP " + res.statusCode());
        Map<String, Object> user = Json.asMap(Json.parse(res.body()));
        if (Json.str(user, "accessToken").isEmpty()) return Optional.empty();
        String name = (Json.str(user, "firstName") + " " + Json.str(user, "lastName")).trim();
        return Optional.of(name.isEmpty() ? username : name);
    }
}
