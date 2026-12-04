package ph.aedesalert.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import ph.aedesalert.core.Json;
import ph.aedesalert.model.Locality;
import ph.aedesalert.model.Settings;

/**
 * Weather API client (Open-Meteo, free, no key). ENCAPSULATION: callers just ask for a locality's
 * weather; HTTP, parsing, caching and the breeding-risk score are hidden here.
 */
public final class WeatherService {
    private static final Duration CACHE_TTL = Duration.ofMinutes(30);

    public record Day(String date, double rain, double tempMax, double tempMin) {}
    public record Weather(boolean available, boolean stale, String message, String fetchedAt,
                          Double temperature, Double humidity, Double rainNow, double rain7d, double avgTemp7d,
                          String risk, int riskScore, List<String> reasons, List<Day> daily) {}
    private record Cached(Weather weather, Instant at) {}

    private final String baseUrl;
    private final Settings settings;
    // HTTP/1.1 avoids HTTP/2 problems with antivirus "web shields" and some school or office networks.
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NORMAL).build();
    private final Map<String, Cached> cache = new HashMap<>();

    public WeatherService(String baseUrl, Settings settings) {
        this.baseUrl = baseUrl;
        this.settings = settings;
    }

    public Weather get(Locality loc) {
        Cached c;
        synchronized (cache) { c = cache.get(loc.getId()); }
        if (c != null && Duration.between(c.at(), Instant.now()).compareTo(CACHE_TTL) < 0) return c.weather();
        try {
            Weather fresh = fetch(loc);
            synchronized (cache) { cache.put(loc.getId(), new Cached(fresh, Instant.now())); }
            return fresh;
        } catch (IOException | RuntimeException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            String reason = reason(e);
            System.err.println("Weather for " + loc.getName() + " could not be loaded: " + reason);
            if (c != null) {
                Weather w = c.weather();
                return new Weather(true, true, "Showing the last reading; the weather service could not be reached.", w.fetchedAt(), w.temperature(), w.humidity(),
                        w.rainNow(), w.rain7d(), w.avgTemp7d(), w.risk(), w.riskScore(), w.reasons(), w.daily());
            }
            return new Weather(false, false, "Weather data is unavailable right now (" + reason + "). It will retry automatically.", null,
                    null, null, null, 0, 0, "UNKNOWN", 0, List.of(), List.of());
        }
    }

    private Weather fetch(Locality loc) throws IOException, InterruptedException {
        String url = baseUrl + "?latitude=" + loc.getLatitude() + "&longitude=" + loc.getLongitude()
                + "&current=temperature_2m,relative_humidity_2m,precipitation"
                + "&daily=precipitation_sum,temperature_2m_max,temperature_2m_min&past_days=7&forecast_days=3&timezone=Asia%2FManila";
        HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                        .header("User-Agent", "AedesAlert/1.0 (dengue early warning)").header("Accept", "application/json").GET().build(),
                HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200)
            throw new IOException("the weather service answered HTTP " + res.statusCode() + " " + shorten(res.body(), 120));

        Map<String, Object> root = Json.asMap(Json.parse(res.body()));
        Map<String, Object> cur = Json.asMap(root.get("current")), daily = Json.asMap(root.get("daily"));
        List<Object> dates = Json.asList(daily.get("time")), rain = Json.asList(daily.get("precipitation_sum")),
                tmax = Json.asList(daily.get("temperature_2m_max")), tmin = Json.asList(daily.get("temperature_2m_min"));

        List<Day> days = new ArrayList<>();
        for (int i = 0; i < dates.size(); i++) days.add(new Day(String.valueOf(dates.get(i)), at(rain, i), at(tmax, i), at(tmin, i)));
        int today = days.size() - 1;
        String todayText = LocalDate.now(ZoneId.of("Asia/Manila")).toString();
        for (int i = 0; i < days.size(); i++) if (days.get(i).date().equals(todayText)) today = i;
        double rain7 = 0, temp7 = 0;
        int counted = 0;
        for (int i = Math.max(0, today - 6); i <= today; i++) { rain7 += days.get(i).rain(); temp7 += (days.get(i).tempMax() + days.get(i).tempMin()) / 2; counted++; }
        temp7 = counted == 0 ? 0 : temp7 / counted;

        Double temperature = cur.get("temperature_2m") instanceof Number n ? n.doubleValue() : null;
        Double humidity = cur.get("relative_humidity_2m") instanceof Number n ? n.doubleValue() : null;
        Double rainNow = cur.get("precipitation") instanceof Number n ? n.doubleValue() : null;

        // Breeding-risk score: warm, humid and wet conditions favour Aedes breeding (WHO). Cut-offs are heuristics set in Settings.
        List<String> reasons = new ArrayList<>();
        int score = 0;
        if (rain7 >= settings.getRainHighMm()) { score += 2; reasons.add(String.format("Heavy rain: %.0f mm in the last 7 days.", rain7)); }
        else if (rain7 >= settings.getRainModerateMm()) { score += 1; reasons.add(String.format("Moderate rain: %.0f mm in the last 7 days.", rain7)); }
        if (temp7 >= 25 && temp7 <= 32) { score += 1; reasons.add(String.format("Warm weather (%.1f C average) suits mosquito development.", temp7)); }
        if (humidity != null && humidity >= 70) { score += 1; reasons.add(String.format("High humidity (%.0f%%) lengthens mosquito survival.", humidity)); }
        String risk = score >= 4 ? "HIGH" : score >= 2 ? "MODERATE" : "LOW";
        if (reasons.isEmpty()) reasons.add("Rain, temperature and humidity are not especially favourable to breeding.");

        return new Weather(true, false, "", Instant.now().toString(), temperature, humidity, rainNow, round(rain7), round(temp7), risk, score, reasons, days);
    }

    /** A short, readable reason, e.g. "ConnectException: Connection refused" or "HttpTimeoutException: request timed out". */
    private static String reason(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String text = root.getClass().getSimpleName() + (root.getMessage() == null || root.getMessage().isBlank() ? "" : ": " + root.getMessage());
        if (root != e && e.getMessage() != null && !e.getMessage().isBlank() && !text.contains(e.getMessage()))
            text = e.getClass().getSimpleName() + ": " + e.getMessage() + " (caused by " + text + ")";
        return shorten(text, 200);
    }

    private static String shorten(String text, int max) {
        String one = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return one.length() <= max ? one : one.substring(0, max) + "...";
    }

    private static double at(List<Object> list, int i) { return i < list.size() && list.get(i) instanceof Number n ? n.doubleValue() : 0; }

    private static double round(double v) { return Math.round(v * 10) / 10.0; }
}
