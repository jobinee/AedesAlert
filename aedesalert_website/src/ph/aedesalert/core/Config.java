package ph.aedesalert.core;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Startup settings read from config.properties (every key has a default). */
public final class Config {
    private final Properties props = new Properties();

    public Config(Path file) throws IOException {
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { props.load(r); }
        }
    }

    public String get(String key, String fallback) { return props.getProperty(key, fallback).trim(); }

    public int getInt(String key, int fallback) {
        try { return Integer.parseInt(get(key, String.valueOf(fallback))); } catch (NumberFormatException e) { return fallback; }
    }
}
