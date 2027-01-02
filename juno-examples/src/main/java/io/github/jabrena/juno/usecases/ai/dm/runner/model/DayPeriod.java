package io.github.jabrena.juno.usecases.ai.dm.runner.model;

/**
 * The part of the day the scenery is painted for. Night is also what the game shows when the local time is unknown:
 * no secrets, no connection, or a failed lookup.
 *
 * @since 0.3.0
 */
public final class DayPeriod {
    public static final int MORNING = 0;
    public static final int AFTERNOON = 1;
    public static final int EVENING = 2;
    public static final int NIGHT = 3;
    private static final int MINUTES_PER_HOUR = 60;

    private DayPeriod() {
    }

    /** Morning from 06:00, afternoon from 12:00, evening from 18:00, night from 21:00 until morning. */
    public static int ofMinute(int minuteOfDay) {
        int hour = minuteOfDay / MINUTES_PER_HOUR;
        if (hour >= 6 && hour < 12) {
            return MORNING;
        }
        if (hour >= 12 && hour < 18) {
            return AFTERNOON;
        }
        if (hour >= 18 && hour < 21) {
            return EVENING;
        }
        return NIGHT;
    }

    public static String name(int period) {
        return switch (period) {
            case MORNING -> "Morning";
            case AFTERNOON -> "Afternoon";
            case EVENING -> "Evening";
            default -> "Night";
        };
    }
}
