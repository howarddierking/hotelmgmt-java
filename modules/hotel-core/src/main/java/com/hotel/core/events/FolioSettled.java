package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A booking's folio has been paid: the hold captured, any remainder charged, the rest released.
 *
 * <p>Written by {@code settle_folio}. The charges here replace the booking's: an early checkout
 * charges fewer nights. Folded by {@code track_folio} and {@code view_sales_report}, and read
 * {@code by bookingId} by {@code settle_folio} and {@code send_folio}.
 *
 * <p>Tagging is not retroactive (INV-4), so the starred component is tagged from the first event written.
 */
@Event(namespace = FolioSettled.NAMESPACE, name = FolioSettled.NAME)
public record FolioSettled(

        @EventTag(key = HotelTags.BOOKING_ID)
        UUID bookingId,

        int nightsCharged,

        BigDecimal totalCharges,

        BigDecimal capturedAmount,

        BigDecimal chargedAmount,

        BigDecimal releasedAmount,

        Instant settledAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "FolioSettled";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
