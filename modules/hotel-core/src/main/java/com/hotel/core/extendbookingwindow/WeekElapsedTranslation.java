package com.hotel.core.extendbookingwindow;

import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;

/**
 * The Translation: turns the clock's Week Elapsed into the hotel's Extend Booking Window.
 *
 * <p>The only rule here is the model's: {@code weekOf} is the Monday of the ISO week containing
 * {@code occurredAt}, so every tick within one week names the same week. Whatever delivers Week
 * Elapsed (today a scheduler in {@code hotel-app}, later perhaps a real external feed) calls
 * {@link #on(WeekElapsed)} and knows nothing else.
 */
public final class WeekElapsedTranslation {

    private final CommandGateway commandGateway;

    public WeekElapsedTranslation(CommandGateway commandGateway) {
        this.commandGateway = commandGateway;
    }

    public void on(WeekElapsed event) {
        commandGateway.sendAndWait(translate(event));
    }

    static ExtendBookingWindow translate(WeekElapsed event) {
        return new ExtendBookingWindow(
                event.occurredAt().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
    }
}
