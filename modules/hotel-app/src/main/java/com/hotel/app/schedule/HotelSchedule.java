package com.hotel.app.schedule;

import com.hotel.core.extendbookingwindow.WeekElapsed;
import com.hotel.core.extendbookingwindow.WeekElapsedTranslation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;

/**
 * The two things in this system that run on time rather than in response to a message.
 *
 * <ul>
 *   <li><strong>The weekly clock</strong> is the source of the external Week Elapsed. It ticks once
 *       at startup, so a new system has a booking window straight away, and then at the start of
 *       every Monday in the hotel's time zone. A tick for a week already extended is ignored by the
 *       domain, so a restart mid-week does no harm. Replacing this with a real external feed means
 *       calling {@link WeekElapsedTranslation#on} from that feed instead.</li>
 *   <li><strong>The automations' sweeps</strong> run every {@code sweepInterval}, from startup: the
 *       Availability Maintainer, the Check-out Automation, the Folio Settler and the Folio Mailer.
 *       Each reads its read models and issues commands for whatever is due; the commands decide
 *       from the events, so a sweep that acts on a stale read model does no harm.</li>
 * </ul>
 *
 * <p>All run on one thread, so two sweeps never race each other. A failure is logged and the schedule carries on: a scheduled task that
 * throws is otherwise cancelled silently, and the window would quietly stop extending.
 */
public final class HotelSchedule implements AutoCloseable {

    private static final Logger logger = LoggerFactory.getLogger(HotelSchedule.class);

    /** A failed tick is retried this soon, not next Monday: otherwise one failure costs a week. */
    private static final Duration TICK_RETRY = Duration.ofSeconds(30);

    private final ScheduleSettings settings;
    private final WeekElapsedTranslation weekElapsed;
    private final List<Sweep> sweeps;
    private final Clock clock;
    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(runnable -> new Thread(runnable, "hotel-schedule"));

    /**
     * One automation's sweep: its model name, for the log, and the sweep itself, returning how many
     * commands it issued.
     */
    public record Sweep(String automation, IntSupplier sweep) {
    }

    /** @param clock the hotel's clock, in {@code settings.timeZone()}; the same one the domain gets. */
    public HotelSchedule(ScheduleSettings settings, Clock clock,
                         WeekElapsedTranslation weekElapsed, List<Sweep> sweeps) {
        this.settings = settings;
        this.clock = clock;
        this.weekElapsed = weekElapsed;
        this.sweeps = List.copyOf(sweeps);
    }

    public void start() {
        executor.execute(this::tickWeekElapsed);
        executor.scheduleWithFixedDelay(this::sweepAll,
                0, settings.sweepInterval().toMillis(), TimeUnit.MILLISECONDS);
        logger.info("Weekly clock running in {}; {} automation sweeps every {}",
                    settings.timeZone(), sweeps.size(), settings.sweepInterval());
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

    /** Each sweep fails on its own: one automation in trouble doesn't stop the others. */
    private void sweepAll() {
        for (Sweep sweep : sweeps) {
            try {
                int issued = sweep.sweep().getAsInt();
                if (issued > 0) {
                    logger.info("{} issued {} command(s)", sweep.automation(), issued);
                }
            } catch (RuntimeException e) {
                logger.error("{} sweep failed", sweep.automation(), e);
            }
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
