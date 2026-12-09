package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A guest holds a room for a stay of {@code [checkIn, checkOut)}.
 *
 * <p>The interval is half-open, and that is the whole of the hotel's occupancy arithmetic: a
 * booking of the 10th to the 12th occupies the nights of the 10th and the 11th, and the room is
 * free again on the 12th for someone else to arrive.
 *
 * <p>The booking is priced and its card secured: {@code totalCost} is {@code nightlyRate} × the
 * nights, and the payment gateway holds {@code holdAmount} (75% of the cost) on the card under
 * {@code authorizationId}, which settlement captures at checkout. {@code cardToken} is the
 * gateway's token for the card. The card details themselves never reach the hotel.
 *
 * <p>Written by {@code book_room}. Folded by {@code view_room_availability},
 * {@code view_cleaning_schedule}, {@code view_booking_lookup} and {@code track_folio}.
 *
 * <p>Both starred components are tagged, and the model says why each is needed: {@code book_room}
 * selects prior bookings {@code by roomNumber}, while {@code check_in}, {@code check_out} and
 * {@code settle_folio} select this same event {@code by bookingId}. Tagging is not retroactive
 * (INV-4), so a component a future decision selects on has to be tagged the day the event is first
 * written.
 */
@Event(namespace = RoomBooked.NAMESPACE, name = RoomBooked.NAME)
public record RoomBooked(

        @EventTag(key = HotelTags.BOOKING_ID)
        UUID bookingId,

        @EventTag(key = HotelTags.ROOM_NUMBER)
        int roomNumber,

        String email,

        LocalDate checkIn,

        LocalDate checkOut,

        String cardToken,

        BigDecimal nightlyRate,

        BigDecimal totalCost,

        BigDecimal holdAmount,

        String authorizationId,

        Instant bookedAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "RoomBooked";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
