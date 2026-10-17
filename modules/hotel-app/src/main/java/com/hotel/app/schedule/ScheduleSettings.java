package com.hotel.app.schedule;

import java.time.Duration;
import java.time.ZoneId;

/**
 * @param timeZone      the hotel's time zone. The weekly clock names the day, and so the week, in
 *                      it: a hotel's week starts at its own midnight, not the server's.
 * @param sweepInterval how often the Availability Maintainer sweeps. A newly added room becomes
 *                      bookable within one interval.
 */
public record ScheduleSettings(ZoneId timeZone, Duration sweepInterval) {
}
