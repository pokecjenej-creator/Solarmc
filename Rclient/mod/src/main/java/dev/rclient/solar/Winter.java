package dev.rclient.solar;

import java.time.LocalDate;
import java.time.MonthDay;

/**
 * Christmas dates in the client (plain Java, no Minecraft classes). These only decide what the menus show: which
 * doors can actually be opened is always the server's call (Rclient/server/rclient/advent.ts).
 */
public final class Winter {
    private Winter() {}

    private static final MonthDay SEASON_START = MonthDay.of(12, 1);
    private static final MonthDay SEASON_END = MonthDay.of(1, 6);

    /**
     * 1 December to 6 January (any year): the winter menu look and the advent calendar buttons are shown. After
     * 6 January the "Winter look" switch turns itself off until the next December.
     */
    public static boolean season(LocalDate day) {
        MonthDay md = MonthDay.from(day);
        return !md.isBefore(SEASON_START) || !md.isAfter(SEASON_END);
    }

    public static boolean season() {
        return season(LocalDate.now());
    }
}
