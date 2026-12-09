package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The payment gateway declined part of a folio's settlement, and staff must follow up.
 *
 * <p>Written by {@code settle_folio}. {@code capturedAmount} is what was collected before the
 * failure, zero if the capture itself failed. Folded by {@code track_folio}, and read
 * {@code by bookingId} by {@code settle_folio}, which never retries it.
 *
 * <p>Tagging is not retroactive (INV-4), so the starred component is tagged from the first event written.
 */
@Event(namespace = FolioSettlementFailed.NAMESPACE, name = FolioSettlementFailed.NAME)
public record FolioSettlementFailed(

        @EventTag(key = HotelTags.BOOKING_ID)
        UUID bookingId,

        BigDecimal capturedAmount,

        String reason,

        Instant failedAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "FolioSettlementFailed";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
