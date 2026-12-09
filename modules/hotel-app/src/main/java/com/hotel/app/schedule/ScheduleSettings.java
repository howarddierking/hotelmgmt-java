package com.hotel.app.schedule;

import java.time.Duration;
import java.time.ZoneId;

/**
 * @param timeZone      the hotel's time zone. The weekly clock names the day, and so the week, in
 *                      it: a hotel's week starts at its own midnight, not the server's.
 * @param sweepInterval how often each automation sweeps: the Availability Maintainer, the Check-out
 *                      Automation, the Folio Settler and the Folio Mailer. A newly added room becomes
 *                      bookable, and a departed guest is checked out, within one interval of being due.
 */
public record ScheduleSettings(ZoneId timeZone, Duration sweepInterval) {
}
