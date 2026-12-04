package ph.aedesalert.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

/**
 * DOH morbidity weeks run Sunday to Saturday; MW1 starts on the first Sunday of the year
 * (MW1 of 2026 was Jan 4-10).
 */
public final class MorbidityWeek {
    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

    private MorbidityWeek() {}

    public static LocalDate start(int year, int week) {
        return LocalDate.of(year, 1, 1).with(TemporalAdjusters.firstInMonth(DayOfWeek.SUNDAY)).plusWeeks(week - 1L);
    }

    /**
     * A running week number that goes up by exactly 1 from one morbidity week to the next, also across
     * the new year. Two records are consecutive only when their indexes differ by 1; a bigger difference
     * means weeks are missing in between.
     */
    public static long index(int year, int week) {
        return Math.floorDiv(start(year, week).toEpochDay(), 7);
    }

    /** How many morbidity weeks a year has (52 or 53). */
    public static int weeksIn(int year) {
        return (int) ChronoUnit.WEEKS.between(start(year, 1), start(year + 1, 1));
    }

    /**
     * How many morbidity weeks old a week is compared with {@code today}: 0 means it is the current or the
     * previous week (the newest week a health office can have finished reporting).
     */
    public static long weeksBehind(int year, int week, LocalDate today) {
        int[] now = of(today);
        return Math.max(0, index(now[0], now[1]) - index(year, week) - 1);
    }

    /** Returns {year, week} for a calendar date. */
    public static int[] of(LocalDate date) {
        int year = date.getYear();
        if (date.isBefore(start(year, 1))) year--;
        return new int[]{year, (int) (ChronoUnit.DAYS.between(start(year, 1), date) / 7) + 1};
    }

    /** Example: "MW 41 (Oct 11-17, 2026)". */
    public static String label(int year, int week) {
        LocalDate s = start(year, week), e = s.plusDays(6);
        String range = s.format(MONTH_DAY) + "-" + (s.getMonth() == e.getMonth() ? String.valueOf(e.getDayOfMonth()) : e.format(MONTH_DAY));
        return "MW " + week + " (" + range + ", " + e.getYear() + ")";
    }
}
