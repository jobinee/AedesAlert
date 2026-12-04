package ph.aedesalert;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.sun.net.httpserver.HttpServer;

import ph.aedesalert.analytics.OutbreakAnalyzer;
import ph.aedesalert.analytics.StatisticalClassifier;
import ph.aedesalert.core.Config;
import ph.aedesalert.core.JsonStore;
import ph.aedesalert.core.Router;
import ph.aedesalert.intervention.*;
import ph.aedesalert.model.*;
import ph.aedesalert.service.*;
import ph.aedesalert.web.Api;

/** Wires the modules together and starts the web server. Finds the project folder by itself, so it can be started from anywhere (e.g. the VS Code Run button). */
public final class App {
    public static void main(String[] args) throws Exception {
        Path home = findProjectHome();
        System.out.println("Project folder: " + home);
        Config config = new Config(args.length > 0 ? Path.of(args[0]) : home.resolve("config.properties"));
        Path data = home.resolve(config.get("data.dir", "data"));
        Files.createDirectories(data);

        Settings settings = new Settings(data.resolve("settings.properties"));
        RecordService records = new RecordService(data.resolve("dengue_records.csv"), data.resolve("localities.csv"));
        WeatherService weather = new WeatherService(config.get("weather.api.url", "https://api.open-meteo.com/v1/forecast"), settings);
        OutbreakAnalyzer analyzer = new OutbreakAnalyzer(new StatisticalClassifier(settings), settings);

        AuthProvider provider = config.get("auth.provider", "api").equals("local")
                ? new LocalAuthProvider(config.get("auth.local.users", "bhw:bhw123:Demo Health Worker"))
                : new ApiAuthProvider(config.get("auth.api.url", "https://dummyjson.com/auth/login"));
        Set<String> allowed = new LinkedHashSet<>(Arrays.stream(config.get("auth.allowed", "").split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        AuthService auth = new AuthService(provider, allowed, Duration.ofMinutes(config.getInt("session.minutes", 120)));

        List<AlertRule> rules = List.of(new StatusChangeRule(), new RisingTrendRule(), new WeatherRiskRule());
        AlertService alerts = new AlertService(new JsonStore<>(data.resolve("alerts.json"), Alert::fromMap, Alert::id), records, analyzer, weather, rules);
        CommunityService community = new CommunityService(
                new JsonStore<>(data.resolve("community_reports.json"), CommunityReport::fromMap, CommunityReport::getId),
                new JsonStore<>(data.resolve("advisories.json"), Advisory::fromMap, Advisory::id));
        ScenarioSimulator simulator = new ScenarioSimulator(List.of(new CleanUpDrive(), new Larviciding(), new HotspotFogging(), new OvitrapProgram(), new HouseScreening()));
        JsonStore<SavedScenario> scenarios = new JsonStore<>(data.resolve("scenarios.json"), SavedScenario::fromMap, SavedScenario::id);

        Router router = new Router(home.resolve(config.get("web.dir", "web")));
        new Api(auth, records, analyzer, weather, alerts, community, simulator, settings, scenarios).register(router);

        // Re-check every area on a timer so weather and status alerts appear without anyone pressing a button.
        var timer = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "alert-check"); t.setDaemon(true); return t; });
        timer.scheduleWithFixedDelay(alerts::evaluateAll, 10, 30 * 60, TimeUnit.SECONDS);

        // Hosting services (Render, Railway, Docker) say which port to use in the PORT environment variable and
        // need the server to accept outside connections (0.0.0.0). On your own computer, config.properties is used.
        String envPort = System.getenv("PORT");
        int port = envPort != null && envPort.matches("\\d+") ? Integer.parseInt(envPort) : config.getInt("server.port", 8080);
        String host = System.getenv().getOrDefault("HOST", envPort != null ? "0.0.0.0" : config.get("server.host", "127.0.0.1"));
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/", router);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("AedesAlert is running at http://localhost:" + port + " (listening on " + host + ", login source: " + config.get("auth.provider", "api") + ")");
    }

    /**
     * The project folder is the one that holds web/index.html. IDEs often start the program from the
     * workspace root instead of the project folder, so look in the current folder, its parents, and a
     * few levels below it before giving up.
     */
    private static Path findProjectHome() throws java.io.IOException {
        Path cwd = Path.of("").toAbsolutePath();
        for (Path dir = cwd; dir != null; dir = dir.getParent()) {
            if (isProjectHome(dir)) return dir;
        }
        try (var found = Files.find(cwd, 3, (p, a) -> p.endsWith(Path.of("web", "index.html")))) {
            var hit = found.findFirst();
            if (hit.isPresent()) return hit.get().getParent().getParent();
        }
        return cwd;
    }

    private static boolean isProjectHome(Path dir) {
        return Files.isRegularFile(dir.resolve("web").resolve("index.html"));
    }
}