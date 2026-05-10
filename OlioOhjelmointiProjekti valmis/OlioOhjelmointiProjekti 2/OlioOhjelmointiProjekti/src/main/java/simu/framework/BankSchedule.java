package simu.framework;

/**
 * Defines bank opening hours in simulated time.
 *
 * Simulated time starts at minute 0 = Monday 00:00.
 * One week = 7 × 24 × 60 = 10 080 simulated minutes.
 *
 * The bank is open Monday–Saturday, 09:00–17:00 (480 min/day).
 * It is closed on Sundays and outside 09:00–17:00 on weekdays.
 */
public class BankSchedule {

    public static final int OPEN_HOUR  = 9;   // 09:00
    public static final int CLOSE_HOUR = 17;  // 17:00
    public static final int MINUTES_PER_DAY  = 24 * 60;   // 1 440
    public static final int MINUTES_PER_WEEK = 7 * 24 * 60; // 10 080

    private static final int OPEN_MINUTE_IN_DAY  = OPEN_HOUR  * 60; // 540
    private static final int CLOSE_MINUTE_IN_DAY = CLOSE_HOUR * 60; // 1 020

    // Day indices within the week (0 = Monday … 6 = Sunday)
    private static final int SUNDAY_INDEX = 6;

    private static final String[] DAY_NAMES = {
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    /** Returns true if the bank is open at the given simulated minute. */
    public static boolean isOpen(double simMinute) {
        double minuteInWeek = simMinute % MINUTES_PER_WEEK;
        int dayIndex        = (int) (minuteInWeek / MINUTES_PER_DAY);
        int minuteInDay     = (int) (minuteInWeek % MINUTES_PER_DAY);

        if (dayIndex == SUNDAY_INDEX) {
            return false;
        }
        return minuteInDay >= OPEN_MINUTE_IN_DAY && minuteInDay < CLOSE_MINUTE_IN_DAY;
    }

    /**
     * Returns the next minute at which the bank opens, starting from {@code simMinute}.
     * Returns {@code simMinute} itself if the bank is already open.
     */
    public static double nextOpeningTime(double simMinute) {
        if (isOpen(simMinute)) return simMinute;

        double minuteInWeek = simMinute % MINUTES_PER_WEEK;
        double weekBase     = simMinute - minuteInWeek;

        for (int d = 0; d < 7; d++) {
            int dayIndex = (int) (minuteInWeek / MINUTES_PER_DAY);
            int candidate = ((dayIndex + d) % 7);
            if (candidate == SUNDAY_INDEX) continue;

            double dayStartInWeek = ((dayIndex + d) % 7) * MINUTES_PER_DAY;
            double openAt = weekBase + dayStartInWeek + OPEN_MINUTE_IN_DAY;

            // If the candidate open-time is in the future, use it
            if (openAt > simMinute) return openAt;

            // Same day but after closing — try next morning
            if (d == 0) continue;
        }

        // Wrap to next Monday 09:00
        double minuteInWeekNow = simMinute % MINUTES_PER_WEEK;
        return simMinute + (MINUTES_PER_WEEK - minuteInWeekNow) + OPEN_MINUTE_IN_DAY;
    }

    /** Returns the human-readable day name for the given simulated minute. */
    public static String dayName(double simMinute) {
        int dayIndex = (int) ((simMinute % MINUTES_PER_WEEK) / MINUTES_PER_DAY);
        return DAY_NAMES[dayIndex];
    }

    /**
     * Returns a formatted clock string like "Tue 14:23" for the given simulated minute.
     */
    public static String formatSimTime(double simMinute) {
        double minuteInWeek = simMinute % MINUTES_PER_WEEK;
        int dayIndex        = (int) (minuteInWeek / MINUTES_PER_DAY);
        int minuteInDay     = (int) (minuteInWeek % MINUTES_PER_DAY);
        int hour            = minuteInDay / 60;
        int min             = minuteInDay % 60;
        String day = DAY_NAMES[dayIndex].substring(0, 3);
        return String.format("%s %02d:%02d", day, hour, min);
    }
}
