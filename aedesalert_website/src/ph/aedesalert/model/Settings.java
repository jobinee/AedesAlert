package ph.aedesalert.model;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Properties;

import ph.aedesalert.core.Json;

/**
 * Thresholds that health workers can configure. ENCAPSULATION: fields are private and only
 * change through {@link #update(Map)}, which validates the whole set before applying it.
 */
public final class Settings {
    private final Path file;
    private volatile double alertSd = 2.0, epidemicSd = 3.0, rainModerateMm = 20, rainHighMm = 50, householdSize = 4.0;
    private volatile int baselineWeeks = 12, minBaselineWeeks = 6, minCases = 5;

    public Settings(Path file) throws IOException {
        this.file = file;
        if (Files.exists(file)) {
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { p.load(r); }
            Map<String, Object> m = new java.util.HashMap<>();
            p.forEach((k, v) -> m.put(k.toString(), v.toString()));
            update(m, false);
        }
    }

    public double getAlertSd() { return alertSd; }
    public double getEpidemicSd() { return epidemicSd; }
    public int getBaselineWeeks() { return baselineWeeks; }
    public int getMinBaselineWeeks() { return minBaselineWeeks; }
    public int getMinCases() { return minCases; }
    public double getRainModerateMm() { return rainModerateMm; }
    public double getRainHighMm() { return rainHighMm; }
    public double getHouseholdSize() { return householdSize; }

    public synchronized void update(Map<String, Object> m) { update(m, true); }

    private void update(Map<String, Object> m, boolean save) {
        double aSd = Json.num(m, "alertSd", alertSd), eSd = Json.num(m, "epidemicSd", epidemicSd);
        int base = (int) Json.num(m, "baselineWeeks", baselineWeeks), minBase = (int) Json.num(m, "minBaselineWeeks", minBaselineWeeks);
        int minC = (int) Json.num(m, "minCases", minCases);
        double rainM = Json.num(m, "rainModerateMm", rainModerateMm), rainH = Json.num(m, "rainHighMm", rainHighMm);
        double hh = Json.num(m, "householdSize", householdSize);

        if (aSd < 0.5 || aSd > 5) throw new IllegalArgumentException("Alert level must be between 0.5 and 5 standard deviations.");
        if (eSd <= aSd || eSd > 8) throw new IllegalArgumentException("Epidemic level must be higher than the alert level (8 at most).");
        if (base < 4 || base > 52) throw new IllegalArgumentException("Baseline window must be 4 to 52 weeks.");
        if (minBase < 3 || minBase > base) throw new IllegalArgumentException("Minimum baseline weeks must be 3 or more and no larger than the baseline window.");
        if (minC < 0 || minC > 100) throw new IllegalArgumentException("Minimum weekly cases must be 0 to 100.");
        if (rainM <= 0 || rainH <= rainM || rainH > 500) throw new IllegalArgumentException("Rainfall levels must satisfy 0 < moderate < high <= 500 mm.");
        if (hh < 1 || hh > 10) throw new IllegalArgumentException("Household size must be between 1 and 10.");

        alertSd = aSd; epidemicSd = eSd; baselineWeeks = base; minBaselineWeeks = minBase; minCases = minC;
        rainModerateMm = rainM; rainHighMm = rainH; householdSize = hh;
        if (save) save();
    }

    private void save() {
        Properties p = new Properties();
        p.setProperty("alertSd", String.valueOf(alertSd));
        p.setProperty("epidemicSd", String.valueOf(epidemicSd));
        p.setProperty("baselineWeeks", String.valueOf(baselineWeeks));
        p.setProperty("minBaselineWeeks", String.valueOf(minBaselineWeeks));
        p.setProperty("minCases", String.valueOf(minCases));
        p.setProperty("rainModerateMm", String.valueOf(rainModerateMm));
        p.setProperty("rainHighMm", String.valueOf(rainHighMm));
        p.setProperty("householdSize", String.valueOf(householdSize));
        // Write a temporary file first and then swap it in, so a crash mid-save cannot corrupt the settings.
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) { p.store(w, "AedesAlert thresholds"); }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { throw new IllegalStateException("Could not save settings", e); }
    }
}
