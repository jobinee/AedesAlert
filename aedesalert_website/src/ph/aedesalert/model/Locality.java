package ph.aedesalert.model;

import java.util.Locale;

/**
 * An area that reports dengue cases (a barangay, municipality or province).
 * ENCAPSULATION: fields are private and final, and the constructor refuses invalid values.
 */
public final class Locality {
    private final String id;
    private final String name;
    private final String level;
    private final long population;
    private final double latitude;
    private final double longitude;

    public Locality(String id, String name, String level, long population, double latitude, double longitude) {
        if (id == null || !id.matches("[a-z0-9][a-z0-9-]{0,39}"))
            throw new IllegalArgumentException("Locality id must use lowercase letters, digits or hyphens.");
        if (name == null || name.isBlank() || name.length() > 60)
            throw new IllegalArgumentException("Locality name is required (60 characters at most).");
        if (population < 1 || population > 50_000_000)
            throw new IllegalArgumentException("Population must be a positive whole number.");
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180)
            throw new IllegalArgumentException("Latitude or longitude is out of range.");
        this.id = id;
        this.name = name.trim();
        this.level = level == null || level.isBlank() ? "Barangay" : level.trim();
        this.population = population;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /** Builds a locality from a CSV row: id, name, level, population, latitude, longitude. */
    public static Locality fromRow(String[] c) {
        return new Locality(c[0], c[1], c[2], Long.parseLong(c[3]), Double.parseDouble(c[4]), Double.parseDouble(c[5]));
    }

    public static String slug(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getLevel() { return level; }
    public long getPopulation() { return population; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
}
