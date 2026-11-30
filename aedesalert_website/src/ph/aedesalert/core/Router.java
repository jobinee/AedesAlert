package ph.aedesalert.core;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Maps "METHOD /path/{param}" to handlers, serves static files, and turns results into JSON. */
public final class Router implements HttpHandler {

    @FunctionalInterface
    public interface Handler { Object handle(Ctx ctx) throws Exception; }

    /** Return this from a handler to send something other than JSON (for example a CSV download). */
    public record Response(int status, String type, byte[] body, Map<String, String> headers) {
        public static Response csv(String filename, String text) {
            return new Response(200, "text/csv; charset=utf-8", text.getBytes(StandardCharsets.UTF_8),
                    Map.of("Content-Disposition", "attachment; filename=\"" + filename + "\""));
        }
    }

    private record Route(String method, Pattern pattern, List<String> names, Handler handler) {}

    /** Everything a handler needs to know about one request. */
    public static final class Ctx {
        private static final int MAX_BODY = 2_000_000;
        private final HttpExchange ex;
        private final Map<String, String> params;
        private Map<String, String> query;

        Ctx(HttpExchange ex, Map<String, String> params) { this.ex = ex; this.params = params; }

        public String param(String name) { return params.get(name); }

        public String query(String name, String fallback) {
            if (query == null) {
                query = new HashMap<>();
                String raw = ex.getRequestURI().getRawQuery();
                if (raw != null) for (String pair : raw.split("&")) {
                    String[] kv = pair.split("=", 2);
                    query.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                            kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
                }
            }
            return query.getOrDefault(name, fallback);
        }

        public String body() throws IOException {
            byte[] bytes = ex.getRequestBody().readNBytes(MAX_BODY + 1);
            if (bytes.length > MAX_BODY) throw new ApiException(413, "That upload is too large (limit 2 MB).");
            return new String(bytes, StandardCharsets.UTF_8);
        }

        public Map<String, Object> json() throws IOException {
            String text = body();
            if (text.isBlank()) return new LinkedHashMap<>();
            try {
                if (Json.parse(text) instanceof Map) return Json.asMap(Json.parse(text));
            } catch (IllegalArgumentException e) { /* fall through */ }
            throw ApiException.badRequest("The request body is not valid JSON.");
        }

        public String cookie(String name) {
            String header = ex.getRequestHeaders().getFirst("Cookie");
            if (header == null) return null;
            for (String part : header.split(";")) {
                String[] kv = part.trim().split("=", 2);
                if (kv.length == 2 && kv[0].equals(name)) return kv[1];
            }
            return null;
        }

        public void setHeader(String name, String value) { ex.getResponseHeaders().add(name, value); }

        public String clientAddress() { return ex.getRemoteAddress().getAddress().getHostAddress(); }
    }

    private static final Map<String, String> TYPES = Map.of(
            "html", "text/html; charset=utf-8", "css", "text/css; charset=utf-8",
            "js", "text/javascript; charset=utf-8", "svg", "image/svg+xml", "json", "application/json",
            "png", "image/png", "ico", "image/x-icon", "txt", "text/plain; charset=utf-8", "woff2", "font/woff2");

    private static final String CSP = "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
            + "script-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'";

    private final List<Route> routes = new ArrayList<>();
    private final Path webRoot;

    public Router(Path webRoot) { this.webRoot = webRoot.toAbsolutePath().normalize(); }

    public Router on(String method, String pattern, Handler handler) {
        List<String> names = new ArrayList<>();
        Matcher m = Pattern.compile("\\{(\\w+)}").matcher(pattern);
        while (m.find()) names.add(m.group(1));
        routes.add(new Route(method, Pattern.compile(pattern.replaceAll("\\{\\w+}", "([^/]+)")), names, handler));
        return this;
    }

    public Router get(String pattern, Handler h) { return on("GET", pattern, h); }
    public Router post(String pattern, Handler h) { return on("POST", pattern, h); }
    public Router put(String pattern, Handler h) { return on("PUT", pattern, h); }
    public Router delete(String pattern, Handler h) { return on("DELETE", pattern, h); }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            if (path.startsWith("/api/")) api(ex, path); else staticFile(ex, path);
        } catch (RuntimeException e) {
            System.err.println("Unexpected error: " + e);
            send(ex, 500, "application/json", Json.stringify(Json.obj("error", "Something went wrong on the server.")).getBytes(StandardCharsets.UTF_8), Map.of(), true);
        } finally {
            ex.close();
        }
    }

    private void api(HttpExchange ex, String path) throws IOException {
        String method = ex.getRequestMethod();
        boolean pathKnown = false;
        for (Route r : routes) {
            Matcher m = r.pattern.matcher(path);
            if (!m.matches()) continue;
            pathKnown = true;
            if (!r.method.equals(method)) continue;
            Map<String, String> params = new HashMap<>();
            for (int i = 0; i < r.names.size(); i++) params.put(r.names.get(i), URLDecoder.decode(m.group(i + 1), StandardCharsets.UTF_8));
            Object result;
            try {
                if (!method.equals("GET") && !sameOrigin(ex)) throw ApiException.forbidden("Cross-site requests are not allowed.");
                result = r.handler.handle(new Ctx(ex, params));
            } catch (ApiException e) {
                result = new Response(e.getStatus(), "application/json", Json.stringify(Json.obj("error", e.getMessage())).getBytes(StandardCharsets.UTF_8), Map.of());
            } catch (IllegalArgumentException e) {
                result = new Response(400, "application/json", Json.stringify(Json.obj("error", e.getMessage())).getBytes(StandardCharsets.UTF_8), Map.of());
            } catch (Exception e) {
                e.printStackTrace();
                result = new Response(500, "application/json", Json.stringify(Json.obj("error", "Something went wrong on the server.")).getBytes(StandardCharsets.UTF_8), Map.of());
            }
            if (result instanceof Response resp) send(ex, resp.status(), resp.type(), resp.body(), resp.headers(), true);
            else send(ex, 200, "application/json; charset=utf-8", Json.stringify(result).getBytes(StandardCharsets.UTF_8), Map.of(), true);
            return;
        }
        int status = pathKnown ? 405 : 404;
        send(ex, status, "application/json", Json.stringify(Json.obj("error", pathKnown ? "Method not allowed." : "Not found.")).getBytes(StandardCharsets.UTF_8), Map.of(), true);
    }

    /** Browsers send Origin on cross-site writes; reject it unless it matches the Host header. */
    private boolean sameOrigin(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null) return true;
        try { return Objects.equals(URI.create(origin).getAuthority(), ex.getRequestHeaders().getFirst("Host")); }
        catch (IllegalArgumentException e) { return false; }
    }

    private void staticFile(HttpExchange ex, String path) throws IOException {
        String method = ex.getRequestMethod();
        if (!method.equals("GET") && !method.equals("HEAD")) { send(ex, 405, "text/plain", "Method not allowed".getBytes(StandardCharsets.UTF_8), Map.of(), false); return; }
        try {
            Path file = webRoot.resolve((path.equals("/") ? "/index.html" : URLDecoder.decode(path, StandardCharsets.UTF_8)).substring(1)).normalize();
            if (file.startsWith(webRoot) && Files.isRegularFile(file)) {
                String name = file.getFileName().toString();
                send(ex, 200, TYPES.getOrDefault(name.substring(name.lastIndexOf('.') + 1), "application/octet-stream"), Files.readAllBytes(file), Map.of(), false);
                return;
            }
        } catch (InvalidPathException ignored) { /* treated as not found */ }
        send(ex, 404, "text/plain; charset=utf-8", "Page not found".getBytes(StandardCharsets.UTF_8), Map.of(), false);
    }

    private void send(HttpExchange ex, int status, String type, byte[] body, Map<String, String> headers, boolean api) throws IOException {
        var h = ex.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("X-Content-Type-Options", "nosniff");
        h.set("Referrer-Policy", "same-origin");
        h.set("Cache-Control", api ? "no-store" : "no-cache");
        if (!api) h.set("Content-Security-Policy", CSP);
        headers.forEach(h::set);
        boolean head = ex.getRequestMethod().equals("HEAD");
        ex.sendResponseHeaders(status, head || body.length == 0 ? -1 : body.length);
        if (!head && body.length > 0) ex.getResponseBody().write(body);
    }
}
