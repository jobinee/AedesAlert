package ph.aedesalert;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import ph.aedesalert.analytics.Analysis;
import ph.aedesalert.analytics.OutbreakAnalyzer;
import ph.aedesalert.analytics.StatisticalClassifier;
import ph.aedesalert.analytics.WeekPoint;
import ph.aedesalert.intervention.Forecast;
import ph.aedesalert.model.Locality;
import ph.aedesalert.model.MorbidityWeek;
import ph.aedesalert.model.Settings;
import ph.aedesalert.model.WeeklyRecord;
import ph.aedesalert.service.AlertRule;
import ph.aedesalert.service.RisingTrendRule;
import ph.aedesalert.service.StatusChangeRule;

/**
 * Checks that the analysis works by morbidity-week dates, so missing weeks are never treated as
 * consecutive weeks or as zero cases. Plain Java, no libraries. Run it with run-tests.sh / run-tests.bat.
 */
public final class MissingWeekTest {
    private static int passed, failed;

    public static void main(String[] args) throws Exception {
        Settings settings = new Settings(Path.of(System.getProperty("java.io.tmpdir"), "aedesalert-test-no-such-file.properties"));
        OutbreakAnalyzer analyzer = new OutbreakAnalyzer(new StatisticalClassifier(settings), settings);
        Locality area = new Locality("test-barangay", "Test Barangay", "Barangay", 100_000, 14.0, 121.0);

        // 1. The reviewer's example: MW 10, 11, 12, then MW 16. MW 12 to MW 16 is not a one-week rise.
        Analysis a = analyzer.analyze(area, records(2026, new int[][]{{10, 10}, {11, 12}, {12, 15}, {16, 30}}));
        WeekPoint mw16 = a.latest();
        check("MW 16 knows 3 weeks before it are missing", mw16.missingBefore() == 3);
        check("no week-on-week change across the gap", a.trend().weekChangePct() == null);
        check("rises in a row stop at the gap", a.trend().consecutiveRises() == 0);
        check("direction is UNKNOWN, not RISING", a.trend().direction().equals("UNKNOWN"));
        check("3 of the last 6 weeks are reported missing", a.trend().missingRecentWeeks() == 3);
        check("MW 16 is marked incomplete", !mw16.complete());

        // 2. The baseline is the 12 calendar weeks before, not the last 12 records.
        List<WeeklyRecord> long1 = new ArrayList<>();
        for (int w = 1; w <= 20; w++) long1.add(new WeeklyRecord(area.getId(), 2026, w, 10, ""));
        long1.add(new WeeklyRecord(area.getId(), 2026, 30, 40, ""));
        WeekPoint mw30 = analyzer.analyze(area, long1).latest();
        check("MW 30 baseline only finds MW 18 to 20 inside its window", mw30.baselineUsed() == 3);
        check("too few recorded weeks, so no thresholds are set", mw30.alertThreshold() == null);
        check("and the status stays Normal instead of being judged on old weeks", mw30.status().name().equals("NORMAL"));

        // 3. A continuous series uses the full window and is complete.
        List<WeeklyRecord> steady = new ArrayList<>();
        for (int w = 1; w <= 14; w++) steady.add(new WeeklyRecord(area.getId(), 2026, w, 10 + w % 3, ""));
        WeekPoint mw14 = analyzer.analyze(area, steady).latest();
        check("continuous weeks: 12 of 12 used", mw14.baselineUsed() == 12 && mw14.baselineWindow() == 12);
        check("continuous weeks: complete", mw14.complete());

        // 4. A week entered as 0 is data, not a gap.
        List<WeeklyRecord> zeros = new ArrayList<>();
        for (int w = 1; w <= 13; w++) zeros.add(new WeeklyRecord(area.getId(), 2026, w, w == 7 ? 0 : 8, ""));
        WeekPoint z13 = analyzer.analyze(area, zeros).latest();
        check("a 0-case week counts as recorded", z13.baselineUsed() == 12 && z13.complete());

        // 5. Rises are only counted across consecutive weeks, so the fogging alert cannot fire across a gap.
        Analysis gapRise = analyzer.analyze(area, records(2026, new int[][]{
                {1, 5}, {2, 5}, {3, 5}, {4, 5}, {5, 5}, {6, 5}, {7, 5}, {8, 6}, {9, 7}, {11, 60}}));
        check("rise MW 9 to MW 11 is not counted", gapRise.trend().consecutiveRises() == 0);
        check("no rising-trend alert across the gap", new RisingTrendRule().check(new AlertRule.Context(area, gapRise, null)).isEmpty());

        // 6. A status change after a gap says the weeks in between are missing.
        Analysis jump = analyzer.analyze(area, records(2026, new int[][]{
                {1, 10}, {2, 11}, {3, 10}, {4, 12}, {5, 11}, {6, 10}, {7, 11}, {8, 10}, {12, 80}}));
        var change = new StatusChangeRule().check(new AlertRule.Context(area, jump, null));
        check("status change after a gap is still alerted", change.isPresent());
        check("and its message mentions the missing weeks", change.isPresent() && change.get().message().contains("3 week(s) in between have no record"));

        // 7. The forecast does not measure growth across a gap.
        double[] flat = Forecast.project(a.series(), 4);
        check("forecast after a gap is carried forward flat", Math.abs(flat[0] - flat[3]) < 1e-9);

        // 8. Morbidity weeks line up across the new year.
        check("2025 MW 52 is followed by 2026 MW 1", MorbidityWeek.index(2026, 1) - MorbidityWeek.index(2025, 52) == 1);
        check("2023 has 53 morbidity weeks", MorbidityWeek.weeksIn(2023) == 53);
        check("2026 has 52 morbidity weeks", MorbidityWeek.weeksIn(2026) == 52);

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static List<WeeklyRecord> records(int year, int[][] weekAndCases) {
        List<WeeklyRecord> out = new ArrayList<>();
        for (int[] wc : weekAndCases) out.add(new WeeklyRecord("test-barangay", year, wc[0], wc[1], ""));
        return out;
    }

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + what);
        if (ok) passed++; else failed++;
    }
}
