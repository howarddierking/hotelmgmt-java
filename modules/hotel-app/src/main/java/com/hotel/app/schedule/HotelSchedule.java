package com.hotel.app.schedule;

import com.hotel.core.extendbookingwindow.WeekElapsed;
import com.hotel.core.extendbookingwindow.WeekElapsedTranslation;
import com.hotel.core.rollavailability.AvailabilityMaintainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The two things in this system that run on time rather than in response to a message.
 *
 * <ul>
 *   <li><strong>The weekly clock</strong> is the source of the external Week Elapsed. It ticks once
 *       at startup, so a new system has a booking window straight away, and then at the start of
 *       every Monday in the hotel's time zone. A tick for a week already extended is ignored by the
 *       domain, so a restart mid-week does no harm. Replacing this with a real external feed means
 *       calling {@link WeekElapsedTranslation#on} from that feed instead.</li>
 *   <li><strong>The Availability Maintainer's sweep</strong> runs every {@code sweepInterval}, from
 *       startup.</li>
 * </ul>
 *
 * <p>Both run on one thread. A failure is logged and the schedule carries on: a scheduled task that
 * throws is otherwise cancelled silently, and the window would quietly stop extending.
 */
public final class HotelSchedule implements AutoCloseable {

    private static final Logger logger = LoggerFactory.getLogger(HotelSchedule.class);

    /** A failed tick is retried this soon, not next Monday: otherwise one failure costs a week. */
    private static final Duration TICK_RETRY = Duration.ofSeconds(30);

    private final ScheduleSettings settings;
    private final WeekElapsedTranslation weekElapsed;
    private final AvailabilityMaintainer maintainer;
    private final Clock clock;
    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(runnable -> new Thread(runnable, "hotel-schedule"));

    /** @param clock the hotel's clock, in {@code settings.timeZone()}; the same one the domain gets. */
    public HotelSchedule(ScheduleSettings settings, Clock clock,
                         WeekElapsedTranslation weekElapsed, AvailabilityMaintainer maintainer) {
        this.settings = settings;
        this.clock = clock;
        this.weekElapsed = weekElapsed;
        this.maintainer = maintainer;
    }

    public void start() {
        executor.execute(this::tickWeekElapsed);
        executor.scheduleWithFixedDelay(this::sweep,
                0, settings.sweepInterval().toMillis(), TimeUnit.MILLISECONDS);
        logger.info("Weekly clock running in {}; availability sweep every {}",
                    settings.timeZone(), settings.sweepInterval());
    }

    private void tickWeekElapsed() {
        LocalDate today = LocalDate.now(clock);
        try {
            weekElapsed.on(new WeekElapsed(today));
        } catch (RuntimeException e) {
            logger.error("Week Elapsed for {} failed; retrying in {}", today, TICK_RETRY, e);
            executor.schedule(this::tickWeekElapsed, TICK_RETRY.toMillis(), TimeUnit.MILLISECONDS);
            return;
        }
        scheduleNextMonday();
    }

    /**
     * Recomputed each week rather than a fixed seven-day rate, so a daylight-saving change never
     * moves the tick off midnight.
     */
    private void scheduleNextMonday() {
        ZonedDateTime now = ZonedDateTime.now(clock);
        ZonedDateTime nextMonday = now.toLocalDate()
                                      .with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                                      .atStartOfDay(settings.timeZone());
        executor.schedule(this::tickWeekElapsed,
                Duration.between(now, nextMonday).toMillis(), TimeUnit.MILLISECONDS);
    }

    private void sweep() {
        try {
            int rolled = maintainer.sweep();
            if (rolled > 0) {
                logger.info("Availability Maintainer rolled {} room(s)", rolled);
            }
        } catch (RuntimeException e) {
            logger.error("Availability sweep failed", e);
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
